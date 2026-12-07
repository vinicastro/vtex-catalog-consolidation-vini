package catalog_consolidation.domain.matching

import catalog_consolidation.domain.consolidation.ImportOutcomeReason
import catalog_consolidation.domain.product.OfferProductResolution
import catalog_consolidation.domain.product.Product

internal object NewProductHandler : ProductMatchHandler {
    // Recebe os casos que passaram pelas verificações de identidade existente e de ambiguidade.
    override fun resolve(context: ProductMatchContext): ProductMatchResolution {
        if (!context.offerEvidence.hasSpecificDescription || context.equivalentOffers.none { it.hasCreationEvidence }) {
            return ProductMatchResolution(IdentityDecision.Uncertain(ImportOutcomeReason.GENERIC_DESCRIPTION))
        }

        val representativeProduct = chooseRepresentativeProduct(context.equivalentOffers)
        return ProductMatchResolution(IdentityDecision.Confirmed(OfferProductResolution.NewProduct(representativeProduct)))
    }
}

private fun chooseRepresentativeProduct(equivalentOffers: List<ProductIdentityEvidence>): Product =
    equivalentOffers.map { it.product }.minWith(
        compareByDescending<Product> { listOfNotNull(it.brand, it.category).size }
            .thenBy { it.name }
            .thenBy { it.brand }
            .thenBy { it.category },
    )
