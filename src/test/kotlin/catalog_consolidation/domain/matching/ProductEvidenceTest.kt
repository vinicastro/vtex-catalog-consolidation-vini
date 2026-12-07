package catalog_consolidation.domain.matching

import catalog_consolidation.domain.consolidation.ImportRecord.Offer
import catalog_consolidation.domain.product.CatalogProduct
import catalog_consolidation.domain.product.OfferProductResolution
import catalog_consolidation.domain.product.Product
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import kotlin.test.assertEquals
import kotlin.test.assertIs

class ProductEvidenceTest {
    @Test
    fun exactMeasuredProductMatchesOnlyAnUncontestedExistingIdentity() {
        val incoming = Product("  MÔNITOR Lumen 15.6 polegadas  ", "Lumen", "Telas")
        val canonical = Product("Monitor Lumen 15.6\"", "LUMEN", "Telas")
        val offer = Offer(0, null, "Loja", incoming)
        val existing = CatalogProduct(104, canonical)
        assertEquals(
            IdentityDecision.Confirmed(OfferProductResolution.ExistingProduct(104)),
            decideIdentities(listOf(offer), listOf(existing))[0],
        )
        assertIs<IdentityDecision.Uncertain>(decideIdentities(listOf(offer), emptyList())[0])
        assertIs<IdentityDecision.Uncertain>(decideIdentities(listOf(offer), listOf(existing, existing.copy(id = 105)))[0])
        assertIs<IdentityDecision.Uncertain>(
            decideIdentities(listOf(offer), listOf(existing.copy(product = canonical.copy(brand = "Outra"))))[0],
        )
        assertIs<IdentityDecision.Uncertain>(
            decideIdentities(listOf(offer), listOf(existing, existing.copy(id = 105, product = canonical.copy(name = "Monitor Lumen"))))[0],
        )
    }

    @Test
    fun genericMultiwordNameDoesNotCreateProduct() {
        val generic = Product("Fone de ouvido sem fio", null, null)
        assertEquals(
            IdentityDecision.Uncertain(catalog_consolidation.domain.consolidation.ImportOutcomeReason.GENERIC_DESCRIPTION),
            decideIdentities(listOf(Offer(0, null, "A", generic)), emptyList())[0],
        )
    }

    @Test
    fun incompleteMeasuresAndTransposedCodesRemainPlausible() {
        for ((canonical, incoming) in listOf(
            "Celular Lumen AX80 128 GB 8 GB" to "Celular Lumen AX80 128 GB",
            "Celular Lumen AX80 Pro Plus" to "Celular Lumen AX80 Pro",
            "Camera Lumen AX80" to "Camera Lumen XA80",
        )) {
            val offer = Offer(0, null, "A", Product(incoming, "Lumen", null))
            val catalog = listOf(CatalogProduct(3, Product(canonical, "Lumen", null)))
            assertIs<IdentityDecision.Uncertain>(decideIdentities(listOf(offer), catalog)[0])
        }
    }

    @Test
    fun explainsMissingCapacityWithoutDisclosingTheAlternative() {
        val offer = Offer(0, null, "A", Product("Celular Lumen AX80", "Lumen", null))
        val catalog = listOf(CatalogProduct(3, Product("Celular Lumen AX80 128 GB", "Lumen", null)))
        val decision = assertIs<IdentityDecision.Uncertain>(decideIdentities(listOf(offer), catalog)[0])
        assertEquals("capacidade", decision.missingAttribute)
    }

    @Test
    fun nameLeadsWhenCategoryDiffersButExplicitBrandConflictBlocks() {
        val canonical = Product("Câmera Boreal Lua", "Boreal", "Fotografia")
        val catalog = listOf(CatalogProduct(3, canonical))
        for (brand in listOf(null, "Boreal")) {
            val offer = Offer(0, null, "A", canonical.copy(brand = brand, category = "Eletrônicos"))
            assertEquals(IdentityDecision.Confirmed(OfferProductResolution.ExistingProduct(3)), decideIdentities(listOf(offer), catalog)[0])
        }
        val conflicting = Offer(0, null, "A", canonical.copy(brand = "Outra"))
        assertIs<IdentityDecision.Uncertain>(decideIdentities(listOf(conflicting), catalog)[0])
    }

    @Test
    fun lexicalTypoRecoversCandidatesWithoutConfirmingEvenWithoutModelCodes() {
        for ((original, typo) in listOf(
            "Câmera Boreal Horizonte" to "Câmera Boreal Horizotne",
            "Monitor Boreal LX40 Solar" to "Monitor Boreal LX40 Soar",
        )) {
            val candidate = CatalogProduct(3, product(original))
            assertIs<IdentityDecision.Uncertain>(decideIdentities(listOf(Offer(0, null, "A", product(typo))), listOf(candidate))[0])
        }
    }

    @Test
    fun sharedDimensionsDoNotMakeDifferentProductTypesAmbiguous() {
        val carpet = Product("Tapete Aurora 8x10 Listrado", "Aurora", "Casa")
        val frame = Product("Moldura Aurora 8x10 Madeira", "Aurora", "Casa")
        val decisions =
            decideIdentities(
                listOf(Offer(0, null, "A", carpet)),
                listOf(CatalogProduct(7, carpet), CatalogProduct(8, frame)),
            )
        assertEquals(IdentityDecision.Confirmed(OfferProductResolution.ExistingProduct(7)), decisions[0])
    }

    @Test
    fun reportsExactAndEvidenceStagesAndGuardsExactAgainstAlternatives() {
        val original = product("Monitor Lumen LX40").copy(brand = "Lumen")
        val reordered = original.copy(name = "Monitor LX40 Lumen")
        val offers = listOf(original, reordered).mapIndexed { i, p -> Offer(i, null, "A", p) }
        val stages = mutableMapOf<Int, MatchStage>()
        val stored = CatalogProduct(7, original)
        val decisions = resolveIdentities(offers, listOf(stored)) { index, stage -> stages[index] = stage }
        assertEquals(mapOf(0 to MatchStage.EXACT, 1 to MatchStage.EVIDENCE), stages)
        assertEquals(setOf(IdentityDecision.Confirmed(OfferProductResolution.ExistingProduct(7))), decisions.values.toSet())
        stages.clear()
        val ambiguous =
            resolveIdentities(offers, listOf(stored, CatalogProduct(8, reordered))) { index, stage ->
                stages[index] = stage
            }
        ambiguous.values.forEach { assertIs<IdentityDecision.Uncertain>(it) }
        assertEquals(emptyMap(), stages)
    }

    @Test
    fun incompleteBatchPeerDoesNotBlockAnExplicitSizeButRemainsUncertain() {
        val explicit = product("Tablet Nebula Pro 12.9 inches")
        val incomplete = product("Tablet Nebula Pro 12.9")
        val offers = listOf(explicit, incomplete).mapIndexed { i, p -> Offer(i, null, "A", p) }
        val decisions = decideIdentities(offers, listOf(CatalogProduct(7, explicit)))
        assertEquals(IdentityDecision.Confirmed(OfferProductResolution.ExistingProduct(7)), decisions[0])
        assertIs<IdentityDecision.Uncertain>(decisions[1])
    }

    private fun product(name: String) = Product(name, "Marca Desconhecida", null)

    private fun decide(
        name: String,
        existing: String,
    ): IdentityDecision =
        decideIdentities(
            listOf(Offer(0, null, "A", product(name))),
            listOf(CatalogProduct(7, product(existing))),
        ).getValue(0)

    @ParameterizedTest
    @ValueSource(strings = ["12.9\"", "12.9”", "12.9″", "12.9''", "12.9 polegadas", "12.9 inch", "12.9 inches"])
    fun recognizesExplicitInches(unit: String) {
        assertEquals(
            IdentityDecision.Confirmed(OfferProductResolution.ExistingProduct(7)),
            decide("Tablet Nebula Pro $unit", "Tablet Nebula Pro 12.9 inches"),
        )
    }

    @ParameterizedTest
    @ValueSource(strings = ["Camera Lumen 900", "Notebook Boreal Air", "Monitor Lumen LX40", "Tênis Vento Livre"])
    fun recognizesNumericAndCompoundDesignations(name: String) {
        assertIs<IdentityDecision.Confirmed>(decide("  ${name.uppercase()} ", name))
    }

    @Test
    fun preservesUnitDifferencesAndSupportsMissingBrands() {
        assertIs<IdentityDecision.Uncertain>(decide("Tablet Nebula Pro 12.9 feet", "Tablet Nebula Pro 12.9 inches"))
        assertEquals(
            IdentityDecision.Confirmed(OfferProductResolution.NewProduct(product("Tablet Nebula Pro 129 inches"))),
            decide("Tablet Nebula Pro 129 inches", "Tablet Nebula Pro 12.9 inches"),
        )
        val camera = Product("Câmera Lumen 900", null, null)
        val result =
            decideIdentities(
                listOf(Offer(0, null, "A", camera)),
                listOf(CatalogProduct(9, camera.copy(name = "Camera Lumen 900"))),
            )
        assertEquals(IdentityDecision.Confirmed(OfferProductResolution.ExistingProduct(9)), result[0])
        assertEquals(
            IdentityDecision.Confirmed(OfferProductResolution.ExistingProduct(7)),
            decide("Processador Boreal 900", "Processor Boreal 900"),
        )
    }

    @Test
    fun keepsAccessoriesAndConflictingGroupsSeparate() {
        val phone = product("Smartphone Lumen Z90")
        val cover = product("Capa Smartphone Lumen Z90")
        val offers = listOf(phone, cover).mapIndexed { i, p -> Offer(i, null, "A", p) }
        val separate = decideIdentities(offers, emptyList())
        assertEquals(IdentityDecision.Confirmed(OfferProductResolution.NewProduct(phone)), separate[0])
        assertEquals(IdentityDecision.Confirmed(OfferProductResolution.NewProduct(cover)), separate[1])
        val group =
            listOf(phone.copy(brand = "A"), phone.copy(brand = null), phone.copy(brand = "B"))
                .mapIndexed { i, p -> Offer(i, null, "A", p) }
        for (order in listOf(group, group.reversed())) {
            decideIdentities(order, emptyList()).values.forEach { assertIs<IdentityDecision.Uncertain>(it) }
        }
    }

    @Test
    fun treatsMissingUnitAsUnknown() {
        assertIs<IdentityDecision.Uncertain>(decide("Tablet Nebula Pro 12.9", "Tablet Nebula Pro 12.9 inches"))
    }

    @Test
    fun acceptsOptionalApprovedBaseEvidence() {
        val base = product("Modelo X")
        val pro = product("Modelo X Pro")
        val offers = listOf(base, pro).mapIndexed { i, p -> Offer(i, null, "A", p) }
        val unknown = decideIdentities(offers, emptyList())
        assertIs<IdentityDecision.Uncertain>(unknown.getValue(0))
        assertEquals(IdentityDecision.Confirmed(OfferProductResolution.NewProduct(pro)), unknown.getValue(1))
        val facts = ApprovedIdentityFacts(setOf(base))
        for (order in listOf(offers, offers.reversed())) {
            val confirmed = decideIdentities(order, emptyList(), facts)
            assertEquals(IdentityDecision.Confirmed(OfferProductResolution.NewProduct(base)), confirmed.getValue(0))
            assertEquals(IdentityDecision.Confirmed(OfferProductResolution.NewProduct(pro)), confirmed.getValue(1))
        }
    }
}
