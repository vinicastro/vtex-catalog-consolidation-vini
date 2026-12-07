package catalog_consolidation.domain.matching

import catalog_consolidation.domain.consolidation.ImportOutcomeReason

internal object AmbiguityHandler : ProductMatchHandler {
    override fun resolve(context: ProductMatchContext): ProductMatchResolution? {
        val ambiguity =
            when {
                !context.hasDescriptionForEvaluation -> {
                    IdentityDecision.Uncertain(ImportOutcomeReason.GENERIC_DESCRIPTION)
                }

                context.uncertainRelatedOffers.isNotEmpty() -> {
                    unresolvedVariant(context.offerEvidence, context.uncertainRelatedOffers)
                }

                context.hasInconsistentEquivalentOffers -> {
                    IdentityDecision.Uncertain(ImportOutcomeReason.AMBIGUOUS_VARIANT)
                }

                context.evaluatedCatalogCandidates.hasAmbiguity -> {
                    unresolvedVariant(context.offerEvidence, context.catalogProductEvidence.map { it.evidence })
                }

                else -> {
                    return null
                }
            }
        return ProductMatchResolution(ambiguity)
    }
}

private fun unresolvedVariant(
    offerEvidence: ProductIdentityEvidence,
    alternatives: Collection<ProductIdentityEvidence>,
): IdentityDecision.Uncertain =
    IdentityDecision.Uncertain(ImportOutcomeReason.AMBIGUOUS_VARIANT, missingVariantAttribute(offerEvidence, alternatives))

private fun missingVariantAttribute(
    offerEvidence: ProductIdentityEvidence,
    alternatives: Collection<ProductIdentityEvidence>,
): String? {
    if (offerEvidence.measuresByUnit.isNotEmpty()) return null

    val compatibleAlternatives = alternatives.filter { offerEvidence.compare(it) == ProductIdentityRelation.POSSIBLE }
    return when {
        compatibleAlternatives.any {
            it.name.withoutMeasurementUnits() == offerEvidence.name && it.measuresByUnit.isNotEmpty()
        } -> "unidade"

        compatibleAlternatives.any {
            it.familyTokens == offerEvidence.familyTokens && it.measuresByUnit.keys.any { unit -> unit in setOf("gb", "tb") }
        } -> "capacidade"

        else -> null
    }
}
