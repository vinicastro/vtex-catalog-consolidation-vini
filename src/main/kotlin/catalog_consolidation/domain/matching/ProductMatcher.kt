package catalog_consolidation.domain.matching

import catalog_consolidation.domain.consolidation.ImportOutcomeReason
import catalog_consolidation.domain.consolidation.ImportRecord.Offer
import catalog_consolidation.domain.product.CatalogProduct
import catalog_consolidation.domain.product.OfferProductResolution

sealed interface IdentityDecision {
    data class Confirmed(
        val productResolution: OfferProductResolution,
    ) : IdentityDecision

    data class Uncertain(
        val reason: ImportOutcomeReason,
        val missingAttribute: String? = null,
    ) : IdentityDecision
}

fun decideIdentities(
    offers: List<Offer>,
    catalog: List<CatalogProduct>,
    facts: ApprovedIdentityFacts = ApprovedIdentityFacts(),
): Map<Int, IdentityDecision> = resolveIdentities(offers, catalog, facts)

internal val productMatchHandlers =
    listOf(
        ExactMatchHandler,
        EvidenceMatchHandler,
        AmbiguityHandler,
        NewProductHandler,
    )

internal fun resolveIdentities(
    offers: List<Offer>,
    catalog: List<CatalogProduct>,
    facts: ApprovedIdentityFacts = ApprovedIdentityFacts(),
    onMatch: (Int, MatchStage) -> Unit = { _, _ -> },
): Map<Int, IdentityDecision> {
    val catalogProductEvidence = catalog.map { CatalogProductEvidence(it.id, extractIdentityEvidence(it.product, facts)) }
    val catalogByNormalizedDescription = catalogProductEvidence.groupBy { it.evidence.name }
    val evidenceByRecordIndex = offers.associate { it.recordIndex to extractIdentityEvidence(it.product, facts) }

    val preliminaryResolutions =
        evidenceByRecordIndex.mapValues { (_, offerEvidence) ->
            val context =
                ProductMatchContext(
                    offerEvidence = offerEvidence,
                    incomingOfferEvidence = evidenceByRecordIndex.values,
                    catalogProductEvidence = catalogProductEvidence,
                    sameDescriptionCandidates = catalogByNormalizedDescription[offerEvidence.name].orEmpty(),
                )
            resolveWithHandlers(context, productMatchHandlers)
        }

    return validateEquivalentOfferDecisions(evidenceByRecordIndex, preliminaryResolutions, onMatch)
}

private fun validateEquivalentOfferDecisions(
    evidenceByRecordIndex: Map<Int, ProductIdentityEvidence>,
    preliminaryResolutions: Map<Int, ProductMatchResolution>,
    onMatch: (Int, MatchStage) -> Unit,
): Map<Int, IdentityDecision> =
    preliminaryResolutions.mapValues { (recordIndex, resolution) ->
        val decision = resolution.decision
        if (decision !is IdentityDecision.Confirmed) return@mapValues decision

        val offerEvidence = evidenceByRecordIndex.getValue(recordIndex)
        val hasDivergentEquivalentOffer =
            evidenceByRecordIndex.any { (otherRecordIndex, otherOfferEvidence) ->
                offerEvidence.compare(otherOfferEvidence) == ProductIdentityRelation.SAME &&
                    preliminaryResolutions.getValue(otherRecordIndex).decision != decision
            }
        if (hasDivergentEquivalentOffer) return@mapValues IdentityDecision.Uncertain(ImportOutcomeReason.AMBIGUOUS_VARIANT)

        resolution.matchStage?.let { onMatch(recordIndex, it) }
        decision
    }
