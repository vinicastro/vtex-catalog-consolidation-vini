package catalog_consolidation.domain.matching

import catalog_consolidation.domain.consolidation.ImportReason
import catalog_consolidation.domain.consolidation.ImportRecord.Offer
import catalog_consolidation.domain.product.CatalogProduct
import catalog_consolidation.domain.product.Destination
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
        assertEquals(IdentityDecision.Uncertain(ImportReason.GENERIC_DESCRIPTION), decide(product("Acessório eletrônico")))
        assertIs<IdentityDecision.Uncertain>(decide(product("Celular 128GB")))
        assertIs<IdentityDecision.Uncertain>(decide(product("Celular 128 GB")))
        assertIs<IdentityDecision.Uncertain>(decide(product("Celular 5G")))
        assertIs<IdentityDecision.Uncertain>(decide(product("Celular Aurora AX80 com capa")))
    }

    @Test
    fun comparesExplicitModelsAndCapacitiesBeforeConfirming() {
        val specific = product("Celular Aurora AX80 128 GB")
        assertEquals(
            IdentityDecision.Confirmed(Destination.Existing(0)),
            decide(specific, listOf(specific.copy(name = " CÉLULAR  Aurora AX80 128 GB "))),
        )
        assertEquals(IdentityDecision.Confirmed(Destination.New(specific)), decide(specific, listOf(product("Celular Aurora AX80 256 GB"))))
        assertIs<IdentityDecision.Uncertain>(decide(specific, listOf(product("Celular Aurora AX80"))))
        assertIs<IdentityDecision.Uncertain>(decide(specific, listOf(specific, specific)))
        assertIs<IdentityDecision.Uncertain>(decide(specific, listOf(specific.copy(brand = "Outra"))))
        assertIs<IdentityDecision.Uncertain>(decide(specific, listOf(product("Celular Aurora AX-80 128 GB"))))
        assertIs<IdentityDecision.Uncertain>(decide(specific, listOf(product("AX 80", brand = null))))
        assertIs<IdentityDecision.Uncertain>(decide(specific, listOf(product("Celular Aurora AX80 128.0 GB"))))
    }

    @Test
    fun considersEvidenceOfLaterOfferBeforeWriting() {
        val incomplete = product("Celular Aurora AX80")
        assertIs<IdentityDecision.Uncertain>(decide(incomplete, peer = product("Celular Aurora AX80 128 GB")))
    }
}
