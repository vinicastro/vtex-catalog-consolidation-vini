package catalog_consolidation.domain.matching

import catalog_consolidation.domain.consolidation.ImportReason
import catalog_consolidation.domain.consolidation.ImportRecord.Offer
import catalog_consolidation.domain.product.CatalogProduct
import catalog_consolidation.domain.product.Destination
import catalog_consolidation.domain.product.Product

sealed interface IdentityDecision {
    data class Confirmed(
        val destination: Destination,
    ) : IdentityDecision

    data class Uncertain(
        val reason: ImportReason,
        val missingAttribute: String? = null,
    ) : IdentityDecision
}

internal enum class MatchStage { EXACT, EVIDENCE }

private fun chooseRepresentative(group: List<ProductIdentityEvidence>): Product =
    group.map { it.product }.minWith(
        compareByDescending<Product> { listOfNotNull(it.brand, it.category).size }
            .thenBy { it.name }
            .thenBy { it.brand }
            .thenBy { it.category },
    )

private fun groupIsConsistent(group: List<ProductIdentityEvidence>) =
    group.all { left -> group.all { right -> left.compare(right) == Relation.SAME } }

private fun ProductIdentityEvidence.peerLeavesIdentityUncertain(peer: ProductIdentityEvidence): Boolean {
    val compatibleBrand = brand == null || peer.brand == null || brand == peer.brand
    val explicitVariantOverGenericBase =
        family == peer.family && qualifiers.isNotEmpty() &&
            peer.qualifiers.isEmpty() && !peer.approvedBase
    val explicitMeasureOverMissingMeasure =
        measures.isNotEmpty() && peer.measures.isEmpty() &&
            (family == peer.family || name.withoutMeasurementUnits() == peer.name) && qualifiers == peer.qualifiers
    val incompletePeer = compatibleBrand && (explicitVariantOverGenericBase || explicitMeasureOverMissingMeasure)
    return !incompletePeer && compare(peer) == Relation.POSSIBLE
}

fun decideIdentities(
    offers: List<Offer>,
    catalog: List<CatalogProduct>,
    facts: ApprovedIdentityFacts = ApprovedIdentityFacts(),
): Map<Int, IdentityDecision> = resolveIdentities(offers, catalog, facts)

internal fun resolveIdentities(
    offers: List<Offer>,
    catalog: List<CatalogProduct>,
    facts: ApprovedIdentityFacts = ApprovedIdentityFacts(),
    onMatch: (Int, MatchStage) -> Unit = { _, _ -> },
): Map<Int, IdentityDecision> {
    val catalogProductEvidence = catalog.map { CatalogProductEvidence(it.id, extractIdentityEvidence(it.product, facts)) }
    val exactIndex = catalogProductEvidence.groupBy { it.evidence.name }
    val incomingEvidence = offers.associate { it.recordIndex to extractIdentityEvidence(it.product, facts) }
    val stages = mutableMapOf<Int, MatchStage>()
    val decisions =
        incomingEvidence.mapValues { (index, offerEvidence) ->
            decideIdentity(
                offerEvidence,
                incomingEvidence.values,
                exactIndex[offerEvidence.name].orEmpty(),
                catalogProductEvidence,
            ) { stage ->
                stages[index] =
                    stage
            }
        }
    return decisions.mapValues { (index, decision) ->
        if (decision !is IdentityDecision.Confirmed) return@mapValues decision
        val evidence = incomingEvidence.getValue(index)
        val diverges =
            incomingEvidence.any { (peerIndex, peer) ->
                evidence.compare(peer) == Relation.SAME && decisions[peerIndex] != decision
            }
        if (diverges) return@mapValues uncertainVariant()
        stages[index]?.let { onMatch(index, it) }
        decision
    }
}

private fun decideIdentity(
    offerEvidence: ProductIdentityEvidence,
    incomingEvidence: Collection<ProductIdentityEvidence>,
    exact: List<CatalogProductEvidence>,
    catalog: List<CatalogProductEvidence>,
    onMatch: (MatchStage) -> Unit,
): IdentityDecision {
    if (!offerEvidence.specific) return IdentityDecision.Uncertain(ImportReason.GENERIC_DESCRIPTION)
    val uncertainPeers = incomingEvidence.filter(offerEvidence::peerLeavesIdentityUncertain)
    if (uncertainPeers.isNotEmpty()) return uncertainVariant(offerEvidence, uncertainPeers)
    val equivalentOffers = incomingEvidence.filter { offerEvidence.compare(it) == Relation.SAME }
    if (!groupIsConsistent(equivalentOffers)) return uncertainVariant()

    val exactCandidate = exact.singleOrNull()?.takeIf { offerEvidence.confirmsExact(it.evidence) }
    if (exactCandidate != null &&
        catalog.none { (id, alternative) ->
            id != exactCandidate.productId && offerEvidence.couldChallengeExact(alternative)
        }
    ) {
        return confirmedMatch(exactCandidate.productId, MatchStage.EXACT, onMatch)
    }

    val candidates = recoverCandidates(offerEvidence, catalog)
    val confirmed = candidates.filter { it.relation == Relation.SAME }
    val catalogAmbiguity = candidates.any { it.relation == Relation.POSSIBLE } || confirmed.size > 1
    if (catalogAmbiguity) return uncertainVariant(offerEvidence, catalog.map { it.evidence })
    if (confirmed.isNotEmpty()) return confirmedMatch(confirmed.single().productId, MatchStage.EVIDENCE, onMatch)
    if (equivalentOffers.none { it.supportsCreation }) return IdentityDecision.Uncertain(ImportReason.GENERIC_DESCRIPTION)
    return IdentityDecision.Confirmed(Destination.New(chooseRepresentative(equivalentOffers)))
}

private fun uncertainVariant(
    incoming: ProductIdentityEvidence? = null,
    alternatives: Collection<ProductIdentityEvidence> = emptyList(),
): IdentityDecision.Uncertain {
    val missingAttribute =
        incoming?.let { evidence ->
            if (evidence.measures.isNotEmpty()) return@let null
            val compatible = alternatives.filter { evidence.compare(it) == Relation.POSSIBLE }
            when {
                compatible.any { it.name.withoutMeasurementUnits() == evidence.name && it.measures.isNotEmpty() } -> "unidade"

                compatible.any {
                    it.family == evidence.family &&
                        it.measures.keys.any { unit ->
                            unit in setOf("gb", "tb")
                        }
                } -> "capacidade"

                else -> null
            }
        }
    return IdentityDecision.Uncertain(ImportReason.AMBIGUOUS_VARIANT, missingAttribute)
}

private fun confirmedMatch(
    id: Long,
    stage: MatchStage,
    onMatch: (MatchStage) -> Unit,
): IdentityDecision {
    onMatch(stage)
    return IdentityDecision.Confirmed(Destination.Existing(id))
}
