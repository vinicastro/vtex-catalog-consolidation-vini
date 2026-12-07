package catalog_consolidation.domain.matching

import catalog_consolidation.domain.consolidation.ImportOutcomeReason
import catalog_consolidation.domain.product.OfferProductResolution
import catalog_consolidation.domain.product.Product
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ProductMatchHandlersTest {
    @Test
    fun exactHandlerConfirmsUniqueMeasuredProductWithoutModelCode() {
        val catalogProduct = product("Monitor portátil Aurora 15.6 inches")
        val incomingProduct = product(" MONITOR PORTATIL Aurora  15.6″ ")
        val context = matchContext(incomingProduct, catalogProducts = listOf(catalogProduct))

        assertEquals(existingProductMatch(MatchStage.EXACT), ExactMatchHandler.resolve(context))
    }

    @Test
    fun exactHandlerDefersWhenBrandConflictsOrAnotherCandidateIsPlausible() {
        val incomingProduct = product("Monitor Aurora LX40 15.6 inches")
        val conflictingBrand = incomingProduct.copy(brand = "Boreal")
        val incompleteVariant = product("Monitor Aurora LX40")

        assertNull(ExactMatchHandler.resolve(matchContext(incomingProduct, listOf(conflictingBrand))))
        assertNull(ExactMatchHandler.resolve(matchContext(incomingProduct, listOf(incomingProduct, incompleteVariant))))
    }

    @Test
    fun evidenceHandlerConfirmsTheOnlyEquivalentCandidateAfterExactDeclines() {
        val catalogProduct = product("Monitor Aurora LX40")
        val incomingProduct = product("Monitor LX40 Aurora")
        val context = matchContext(incomingProduct, catalogProducts = listOf(catalogProduct))

        assertNull(ExactMatchHandler.resolve(context))
        assertEquals(existingProductMatch(MatchStage.EVIDENCE), EvidenceMatchHandler.resolve(context))
    }

    @Test
    fun evidenceHandlerDefersWhenAnEquivalentCandidateHasACompetitor() {
        val catalogProduct = product("Monitor Aurora LX40")
        val incomingProduct = product("Monitor LX40 Aurora")
        val possibleVariant = product("Monitor Aurora LX40 Pro")
        val context = matchContext(incomingProduct, catalogProducts = listOf(catalogProduct, possibleVariant))

        assertNull(EvidenceMatchHandler.resolve(context))
        assertEquals(uncertain(ImportOutcomeReason.AMBIGUOUS_VARIANT), AmbiguityHandler.resolve(context))
    }

    @Test
    fun ambiguityHandlerIdentifiesTheMissingUnitWithoutExposingCandidateValues() {
        val incomingProduct = product("Tablet Aurora NX40 12.9")
        val measuredVariant = product("Tablet Aurora NX40 12.9 inches")
        val context = matchContext(incomingProduct, catalogProducts = listOf(measuredVariant))

        assertEquals(uncertain(ImportOutcomeReason.AMBIGUOUS_VARIANT, "unidade"), AmbiguityHandler.resolve(context))
    }

    @Test
    fun ambiguityHandlerPreventsConfirmationWhenTheLotContainsAnUnresolvedVariant() {
        val incomingProduct = product("Celular Aurora AX80")
        val explicitVariant = product("Celular Aurora AX80 128 GB")
        val context =
            matchContext(
                incomingProduct,
                catalogProducts = listOf(incomingProduct),
                relatedOffers = listOf(explicitVariant),
            )

        assertNull(ExactMatchHandler.resolve(context))
        assertNull(EvidenceMatchHandler.resolve(context))
        assertEquals(uncertain(ImportOutcomeReason.AMBIGUOUS_VARIANT, "capacidade"), AmbiguityHandler.resolve(context))
    }

    @Test
    fun newProductHandlerRequiresPositiveCreationEvidence() {
        val specificProduct = product("Câmera Aurora Horizonte")
        val insufficientProduct = Product("Tênis Vento Livre", null, null)

        assertEquals(
            ProductMatchResolution(IdentityDecision.Confirmed(OfferProductResolution.NewProduct(specificProduct))),
            NewProductHandler.resolve(matchContext(specificProduct)),
        )
        val insufficientContext = matchContext(insufficientProduct)
        assertNull(AmbiguityHandler.resolve(insufficientContext))
        assertEquals(uncertain(ImportOutcomeReason.GENERIC_DESCRIPTION), NewProductHandler.resolve(insufficientContext))
    }

    @Test
    fun chainUsesDeclaredOrderWhenItNeedsAllFourHandlers() {
        val newProduct = product("Câmera Aurora Horizonte")
        val executedHandlers = mutableListOf<ProductMatchHandler>()

        val resolution = resolveWithHandlers(matchContext(newProduct), trackExecution(executedHandlers))

        assertEquals(listOf(ExactMatchHandler, EvidenceMatchHandler, AmbiguityHandler, NewProductHandler), executedHandlers)
        assertEquals(ProductMatchResolution(IdentityDecision.Confirmed(OfferProductResolution.NewProduct(newProduct))), resolution)
    }

    @Test
    fun chainStopsImmediatelyAfterAConfirmedMatch() {
        val catalogProduct = product("Monitor Aurora LX40")
        val executedHandlers = mutableListOf<ProductMatchHandler>()

        val resolution =
            resolveWithHandlers(
                matchContext(catalogProduct, catalogProducts = listOf(catalogProduct)),
                trackExecution(executedHandlers),
            )

        assertEquals(listOf<ProductMatchHandler>(ExactMatchHandler), executedHandlers)
        assertEquals(existingProductMatch(MatchStage.EXACT), resolution)
    }

    @Test
    fun chainStopsAtInconclusiveInsteadOfTryingToCreateAProduct() {
        val incomingProduct = product("Fone de ouvido sem fio")
        val executedHandlers = mutableListOf<ProductMatchHandler>()

        val resolution = resolveWithHandlers(matchContext(incomingProduct), trackExecution(executedHandlers))

        assertEquals(listOf(ExactMatchHandler, EvidenceMatchHandler, AmbiguityHandler), executedHandlers)
        assertEquals(uncertain(ImportOutcomeReason.GENERIC_DESCRIPTION), resolution)
    }

    private fun trackExecution(executedHandlers: MutableList<ProductMatchHandler>): List<ProductMatchHandler> =
        productMatchHandlers.map { handler ->
            ProductMatchHandler { context ->
                executedHandlers.add(handler)
                handler.resolve(context)
            }
        }

    private fun matchContext(
        incomingProduct: Product,
        catalogProducts: List<Product> = emptyList(),
        relatedOffers: List<Product> = emptyList(),
    ): ProductMatchContext {
        val facts = ApprovedIdentityFacts()
        val offerEvidence = extractIdentityEvidence(incomingProduct, facts)
        val catalogEvidence =
            catalogProducts.mapIndexed { position, product ->
                CatalogProductEvidence(7L + position, extractIdentityEvidence(product, facts))
            }
        return ProductMatchContext(
            offerEvidence = offerEvidence,
            incomingOfferEvidence = listOf(offerEvidence) + relatedOffers.map { extractIdentityEvidence(it, facts) },
            catalogProductEvidence = catalogEvidence,
            sameDescriptionCandidates = catalogEvidence.filter { it.evidence.name == offerEvidence.name },
        )
    }

    private fun existingProductMatch(stage: MatchStage) =
        ProductMatchResolution(IdentityDecision.Confirmed(OfferProductResolution.ExistingProduct(7)), stage)

    private fun uncertain(
        reason: ImportOutcomeReason,
        missingAttribute: String? = null,
    ) = ProductMatchResolution(IdentityDecision.Uncertain(reason, missingAttribute))

    private fun product(name: String) = Product(name, "Aurora", null)
}
