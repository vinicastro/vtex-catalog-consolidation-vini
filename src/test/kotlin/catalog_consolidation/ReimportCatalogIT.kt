package catalog_consolidation

import catalog_consolidation.domain.consolidation.ImportBatch
import catalog_consolidation.domain.consolidation.ImportRecord.Offer
import catalog_consolidation.domain.matching.ApprovedIdentityFacts
import catalog_consolidation.domain.product.Product
import catalog_consolidation.port.out.CatalogPort
import catalog_consolidation.service.consolidation.ImportCatalogService
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.Primary
import java.util.UUID
import javax.sql.DataSource
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@Import(ReimportCatalogIT.ApprovedFactsConfiguration::class)
class ReimportCatalogIT
    @Autowired
    constructor(
        source: DataSource,
        private val catalog: CatalogPort,
    ) : ImportHttpFixture(source) {
        @TestConfiguration(proxyBeanMethods = false)
        class ApprovedFactsConfiguration {
            @Bean
            @Primary
            fun fixtureImportCatalog(catalog: CatalogPort) =
                ImportCatalogService(
                    catalog,
                    ApprovedIdentityFacts(setOf(Product("Modelo X", "Aurora", "Celulares"))),
                )
        }

        @BeforeEach
        fun reset() {
            database.update("DELETE FROM SellerProduct")
            database.update("DELETE FROM Product")
        }

        private fun send(vararg entries: Map<String, Any?>): List<String> {
            val response = post(json.writeValueAsString(entries.toList()))
            assertEquals(200, response.statusCode())
            return json.readTree(response.body())["results"].toList().map { it["status"].asString() }
        }

        private fun state() =
            listOf(
                database.queryForList("SELECT Name,Brand,Category FROM Product ORDER BY Name"),
                database.queryForList(
                    """SELECT p.Name,s.SellerName,s.SellerKey FROM SellerProduct s
            JOIN Product p ON p.Id=s.ProductId ORDER BY p.Name,s.SellerKey""",
                ),
            )

        @Test
        fun exactIdentityPreservesCanonicalAttributesDespiteCategoryDivergence() {
            val item = offer("Camera Aurora Horizonte", "A", "one")
            assertEquals(listOf("NEW"), send(item))
            val before = state()[0]
            assertEquals(listOf("MATCH"), send((item - "Brand") + ("Category" to "Outro") + ("SellerName" to "B")))
            assertEquals(before, state()[0])
            assertEquals(2, state()[1].size)
        }

        @Test
        fun evidenceMatchReusesTheCanonicalProductAndExactMatchRespectsNewAmbiguity() {
            val original = offer("Monitor Aurora LX40 27 inches", "A", "one")
            val reordered = offer("Monitor LX40 Aurora 27 inches", "B", "two")
            assertEquals(listOf("NEW"), send(original))
            assertEquals(listOf("MATCH"), send(reordered))
            assertEquals(1, state()[0].size)
            assertEquals(2, state()[1].size)
            database.update(
                "INSERT INTO Product(Name, Brand, Category) VALUES (?, ?, ?)",
                reordered["Name"],
                reordered["Brand"],
                reordered["Category"],
            )
            val before = state()
            assertEquals(listOf("INCONCLUSIVO"), send(original + ("SellerName" to "C")))
            assertEquals(before, state())
        }

        @Test
        fun verifiesBatchPermutationsThroughHttpAndSqlite() {
            for (family in listOf("X", "Y")) {
                val entries = listOf(offer("Modelo $family", "A", "1"), offer("Modelo $family Pro", "B", "2"))
                val states =
                    listOf(entries, entries.reversed()).map { order ->
                        reset()
                        val response = post(json.writeValueAsString(order))
                        assertEquals(200, response.statusCode())
                        val statuses = json.readTree(response.body())["results"].toList().map { it["status"].asString() }
                        val expected = order.map { if (it["Name"] == "Modelo Y") "INCONCLUSIVO" else "NEW" }
                        assertEquals(expected, statuses)
                        assertEquals(if (family == "X") 2 else 1, state()[0].size)
                        assertEquals(if (family == "X") 2 else 1, state()[1].size)
                        state()
                    }
                assertEquals(states[0], states[1])
            }
        }

        @Test
        fun duplicateOffersAndReimportsPreserveFirstSpellingAndCanonicalValues() {
            val item = offer("Camera Aurora AX90", "MegaStore", "same")
            assertEquals(listOf("NEW", "MATCH", "MATCH"), send(item, item, item + ("SellerName" to "B")))
            assertEquals(
                listOf("MATCH", "MATCH", "MATCH"),
                send(
                    item + ("SellerName" to " MEGASTORE "),
                    item + ("SellerName" to "Mega Store"),
                    item + ("SellerName" to "MegaStroe"),
                ),
            )
            assertEquals(4, state()[1].size)
            database.update("UPDATE Product SET Name='  CAMERA Aurora AX90 ', Brand='AURORA', Category=NULL")
            val before = state()
            assertEquals(listOf("MATCH"), send(item + ("Id" to "changed")))
            assertEquals(before, state())
            assertTrue(state()[1].any { it["SellerName"] == "MegaStore" })
        }

        @Test
        fun rejectsInvalidTypesPartiallyAndKeepsDistinctProductsDespiteRepeatedId() {
            assertEquals(
                listOf("NEW", "NEW", "INVALID"),
                send(
                    offer("Camera Aurora AX90", "A", "same"),
                    offer("Camera Aurora BX20", "B", "same"),
                    offer("Camera Aurora CX10", "C", "same") + ("Name" to 20),
                ),
            )
            assertEquals(2, state()[0].size)
            assertEquals(2, state()[1].size)
        }

        @Test
        fun uncertainAndCorrectedOffersUseCurrentCatalog() {
            val specific = offer("Celular Aurora AX80 128 GB", "A", "one")
            assertEquals(listOf("NEW"), send(specific))
            val before = state()
            assertEquals(
                listOf("INCONCLUSIVO", "INCONCLUSIVO"),
                send(specific + ("Name" to "Celular Aurora AX80"), specific + ("Name" to "acessório eletrônico")),
            )
            assertEquals(before, state())
            assertEquals(listOf("NEW"), send(specific + ("Name" to "Celular Aurora AX80 256 GB")))
            val variants = state()
            assertEquals(listOf("INCONCLUSIVO"), send(specific + ("Name" to "Celular Aurora AX80")))
            assertEquals(variants, state())
            assertEquals(listOf("MATCH"), send(specific + ("SellerName" to "B")))
            assertEquals(2, state()[0].size)
            assertEquals(3, state()[1].size)
        }

        @Test
        fun permutationsProduceSameStateWithOptionalApprovedBaseFacts() {
            for (approved in listOf(false, true)) {
                val base = Product("Modelo X", "Aurora", null)
                val pro = Product("Modelo X Pro", "Aurora", null)
                val service =
                    ImportCatalogService(
                        catalog,
                        ApprovedIdentityFacts(if (approved) setOf(base) else emptySet()),
                    )
                val entries = listOf(Offer(0, null, "A", base), Offer(1, null, "B", pro))
                val outcomes =
                    listOf(entries, entries.reversed()).map { order ->
                        reset()
                        val result = service.importBatch(ImportBatch(UUID.randomUUID(), order))
                        assertEquals(if (approved) 2 else 1, state()[0].size)
                        val statuses = result.records.associate { it.recordIndex to it.status.name }
                        assertEquals(if (approved) "NEW" else "INCONCLUSIVO", statuses[0])
                        assertEquals("NEW", statuses[1])
                        state()
                    }
                assertEquals(outcomes[0], outcomes[1])
            }
        }
    }
