package catalog_consolidation.domain.matching

import catalog_consolidation.domain.product.OfferProductResolution

internal object ExactMatchHandler : ProductMatchHandler {
    override fun resolve(context: ProductMatchContext): ProductMatchResolution? {
        val singleDescriptionCandidate = context.sameDescriptionCandidates.singleOrNull() ?: return null
        val offerEvidence = context.offerEvidence
        if (!offerEvidence.confirmsExact(singleDescriptionCandidate.evidence) || !context.canConfirmExistingProduct) return null

        val hasCompetingCandidate =
            context.catalogProductEvidence.any { catalogCandidate ->
                catalogCandidate.productId != singleDescriptionCandidate.productId &&
                    offerEvidence.couldChallengeExact(catalogCandidate.evidence)
            }
        if (hasCompetingCandidate) return null

        return ProductMatchResolution(
            decision = IdentityDecision.Confirmed(OfferProductResolution.ExistingProduct(singleDescriptionCandidate.productId)),
            matchStage = MatchStage.EXACT,
        )
    }
}
