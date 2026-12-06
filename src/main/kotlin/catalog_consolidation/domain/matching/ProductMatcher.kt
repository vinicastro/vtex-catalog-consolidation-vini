package catalog_consolidation.domain.matching

import catalog_consolidation.domain.consolidation.ImportRecord.Offer
import catalog_consolidation.domain.consolidation.ImportReason
import catalog_consolidation.domain.product.CatalogProduct
import catalog_consolidation.domain.product.Destination
import catalog_consolidation.domain.product.Product

sealed interface IdentityDecision {
    data class Confirmed(val destination: Destination) : IdentityDecision
    data class Uncertain(val reason: ImportReason) : IdentityDecision
}

internal enum class MatchStage { EXACT, EVIDENCE }

private fun chooseRepresentative(group: List<ProductIdentityEvidence>): Product =
    group.map { it.product }.minWith(
        compareByDescending<Product> { listOfNotNull(it.brand, it.category).size }
            .thenBy { it.name }.thenBy { it.brand }.thenBy { it.category }
    )

private fun groupIsConsistent(group: List<ProductIdentityEvidence>) =
    group.all { left -> group.all { right -> left.compare(right) == Relation.SAME } }

private fun ProductIdentityEvidence.peerLeavesIdentityUncertain(peer: ProductIdentityEvidence): Boolean {
    val compatibleBrand = brand == null || peer.brand == null || brand == peer.brand
    val explicitVariantOverGenericBase = family == peer.family && qualifiers.isNotEmpty() &&
        peer.qualifiers.isEmpty() && !peer.approvedBase
    val explicitMeasureOverMissingMeasure = measures.isNotEmpty() && peer.measures.isEmpty() &&
        (family == peer.family || name.withoutMeasurementUnits() == peer.name) && qualifiers == peer.qualifiers
    val incompletePeer = compatibleBrand && (explicitVariantOverGenericBase || explicitMeasureOverMissingMeasure)
    return !incompletePeer && compare(peer) == Relation.POSSIBLE
}

fun decideIdentities(
    offers: List<Offer>,
    catalog: List<CatalogProduct>,
    facts: ApprovedIdentityFacts = ApprovedIdentityFacts()
): Map<Int, IdentityDecision> = resolveIdentities(offers, catalog, facts)

internal fun resolveIdentities(
    offers: List<Offer>,
    catalog: List<CatalogProduct>,
    facts: ApprovedIdentityFacts = ApprovedIdentityFacts(),
    onMatch: (Int, MatchStage) -> Unit = { _, _ -> }
): Map<Int, IdentityDecision> {
    val stored = catalog.map { it.id to extractIdentityEvidence(it.product, facts) }
    val exactIndex = stored.groupBy { it.second.name }
    val batch = offers.associate { it.recordIndex to extractIdentityEvidence(it.product, facts) }
    val stages = mutableMapOf<Int, MatchStage>()
    val decisions = batch.mapValues { (index, current) ->
        decideIdentity(current, batch.values, exactIndex[current.name].orEmpty(), stored) { stage -> stages[index] = stage }
    }
    return decisions.mapValues { (index, decision) ->
        if (decision !is IdentityDecision.Confirmed) return@mapValues decision
        val evidence = batch.getValue(index)
        val diverges = batch.any { (peerIndex, peer) ->
            evidence.compare(peer) == Relation.SAME && decisions[peerIndex] != decision
        }
        if (diverges) return@mapValues uncertainVariant()
        stages[index]?.let { onMatch(index, it) }
        decision
    }
}

private fun decideIdentity(
    current: ProductIdentityEvidence,
    batch: Collection<ProductIdentityEvidence>,
    exact: List<Pair<Long, ProductIdentityEvidence>>,
    catalog: List<Pair<Long, ProductIdentityEvidence>>,
    onMatch: (MatchStage) -> Unit
): IdentityDecision {
    if (!current.specific) return IdentityDecision.Uncertain(ImportReason.GENERIC_DESCRIPTION)
    if (batch.any(current::peerLeavesIdentityUncertain)) return uncertainVariant()
    val group = batch.filter { current.compare(it) == Relation.SAME }
    if (!groupIsConsistent(group)) return uncertainVariant()

    val exactCandidate = exact.singleOrNull()?.takeIf { current.confirmsExact(it.second) }
    if (exactCandidate != null && catalog.none { (id, alternative) ->
            id != exactCandidate.first && current.couldChallengeExact(alternative)
        }) return confirmedMatch(exactCandidate.first, MatchStage.EXACT, onMatch)

    val candidates = recoverCandidates(current, catalog)
    val confirmed = candidates.filter { it.second == Relation.SAME }
    val catalogAmbiguity = candidates.any { it.second == Relation.POSSIBLE } || confirmed.size > 1
    if (catalogAmbiguity) return uncertainVariant()
    if (confirmed.isNotEmpty()) return confirmedMatch(confirmed.single().first, MatchStage.EVIDENCE, onMatch)
    return IdentityDecision.Confirmed(Destination.New(chooseRepresentative(group)))
}

private fun uncertainVariant() = IdentityDecision.Uncertain(ImportReason.AMBIGUOUS_VARIANT)

private fun confirmedMatch(id: Long, stage: MatchStage, onMatch: (MatchStage) -> Unit): IdentityDecision {
    onMatch(stage)
    return IdentityDecision.Confirmed(Destination.Existing(id))
}
