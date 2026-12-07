package catalog_consolidation.domain.matching

import catalog_consolidation.domain.product.OfferProductResolution

internal object EvidenceMatchHandler : ProductMatchHandler {
    override fun resolve(context: ProductMatchContext): ProductMatchResolution? {
        if (!context.canConfirmExistingProduct) return null

        val evaluatedCandidates = context.evaluatedCatalogCandidates
        if (evaluatedCandidates.hasAmbiguity) return null
        val confirmedCandidate = evaluatedCandidates.equivalentCandidate ?: return null

        return ProductMatchResolution(
            decision = IdentityDecision.Confirmed(OfferProductResolution.ExistingProduct(confirmedCandidate.productId)),
            matchStage = MatchStage.EVIDENCE,
        )
    }
}
