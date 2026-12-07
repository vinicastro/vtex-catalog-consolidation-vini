package catalog_consolidation.domain.matching

import catalog_consolidation.domain.consolidation.ImportOutcomeReason
import catalog_consolidation.domain.consolidation.ImportRecord.Offer
import catalog_consolidation.domain.product.CatalogProduct
import catalog_consolidation.domain.product.OfferProductResolution
import catalog_consolidation.domain.product.Product
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class ProductMatcherTest {
    private fun product(
        name: String,
        brand: String? = "Aurora",
    ) = Product(name, brand, null)

    private fun decide(
        product: Product,
        catalog: List<Product> = emptyList(),
        peer: Product? = null,
    ): IdentityDecision {
        val offers = listOfNotNull(product, peer).mapIndexed { index, value -> Offer(index, null, "A", value) }
        return decideIdentities(offers, catalog.mapIndexed { index, value -> CatalogProduct(index.toLong(), value) }).getValue(0)
    }

    @Test
    fun requiresPositiveEvidenceEvenInEmptyCatalog() {
        assertEquals(IdentityDecision.Uncertain(ImportOutcomeReason.GENERIC_DESCRIPTION), decide(product("Acessório eletrônico")))
        assertIs<IdentityDecision.Uncertain>(decide(product("Celular 128GB")))
        assertIs<IdentityDecision.Uncertain>(decide(product("Celular 128 GB")))
        assertIs<IdentityDecision.Uncertain>(decide(product("Celular 5G")))
        assertIs<IdentityDecision.Uncertain>(decide(product("Celular Aurora AX80 com capa")))
    }

    @Test
    fun comparesExplicitModelsAndCapacitiesBeforeConfirming() {
        val hasSpecificDescription = product("Celular Aurora AX80 128 GB")
        assertEquals(
            IdentityDecision.Confirmed(OfferProductResolution.ExistingProduct(0)),
            decide(hasSpecificDescription, listOf(hasSpecificDescription.copy(name = " CÉLULAR  Aurora AX80 128 GB "))),
        )
        assertEquals(
            IdentityDecision.Confirmed(OfferProductResolution.NewProduct(hasSpecificDescription)),
            decide(hasSpecificDescription, listOf(product("Celular Aurora AX80 256 GB"))),
        )
        assertIs<IdentityDecision.Uncertain>(decide(hasSpecificDescription, listOf(product("Celular Aurora AX80"))))
        assertIs<IdentityDecision.Uncertain>(decide(hasSpecificDescription, listOf(hasSpecificDescription, hasSpecificDescription)))
        assertIs<IdentityDecision.Uncertain>(decide(hasSpecificDescription, listOf(hasSpecificDescription.copy(brand = "Outra"))))
        assertIs<IdentityDecision.Uncertain>(decide(hasSpecificDescription, listOf(product("Celular Aurora AX-80 128 GB"))))
        assertIs<IdentityDecision.Uncertain>(decide(hasSpecificDescription, listOf(product("AX 80", brand = null))))
        assertIs<IdentityDecision.Uncertain>(decide(hasSpecificDescription, listOf(product("Celular Aurora AX80 128.0 GB"))))
    }

    @Test
    fun considersEvidenceOfLaterOfferBeforeWriting() {
        val incomplete = product("Celular Aurora AX80")
        assertIs<IdentityDecision.Uncertain>(decide(incomplete, peer = product("Celular Aurora AX80 128 GB")))
    }
}
