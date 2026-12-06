package catalog_consolidation

import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import javax.sql.DataSource
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class ImportVerticalIT
    @Autowired
    constructor(
        source: DataSource,
    ) : ImportHttpFixture(source) {
        private val base = "Celular Aurora AX80 128 GB"
        private val variant = "Celular Aurora AX80 256 GB"

        @BeforeEach
        fun seedCatalog() {
            database.update("DELETE FROM SellerProduct")
            database.update("DELETE FROM Product")
            database.update("INSERT INTO Product(Id,Name,Brand) VALUES (1,?,'Aurora')", base)
            database.update("INSERT INTO SellerProduct(ProductId,SellerName,SellerKey) VALUES (1,'A','a')")
        }

        private fun send(vararg offers: Map<String, String>) =
            post(json.writeValueAsString(offers)).let { response ->
                assertEquals(200, response.statusCode())
                json.readTree(response.body())
            }

        private fun products() = database.queryForList("SELECT Id,Name,Brand,Category FROM Product ORDER BY Id")

        private fun links() = database.queryForList("SELECT ProductId,SellerName,SellerKey,SellerProductId FROM SellerProduct ORDER BY Id")

        @Test
        fun matchesExistingVariantCreatesDistinctCapacityAndReimports() {
            val original = products().single()
            val otherSpelling = offer("  CELULAR  AURORA AX80 128 GB", "B", "first")
            val newOffer = offer(variant, " A ", "second")
            val result = send(otherSpelling, newOffer)
            assertEquals(listOf("MATCH", "NEW"), result["results"].toList().map { it["status"].asString() })
            val after = products()
            assertEquals(original, after.first())
            assertEquals(listOf(base, variant), after.map { it["Name"] })
            val savedLinks = links()
            assertEquals(listOf(original["Id"], original["Id"], after.last()["Id"]), savedLinks.map { it["ProductId"] })
            assertEquals(listOf("A", "B", " A "), savedLinks.map { it["SellerName"] })
            val repeated = send(otherSpelling, newOffer)
            assertEquals(listOf("MATCH", "MATCH"), repeated["results"].toList().map { it["status"].asString() })
            val changedIdOnly = send(newOffer + ("Id" to "third"))
            assertEquals("MATCH", changedIdOnly["results"].single()["status"].asString())
            assertEquals(after, products())
            assertEquals(savedLinks, links())
            val changed = send(offer(variant, "a", "different"), offer(variant, "C", "different"))
            assertNotEquals(result["importId"], changed["importId"])
            assertEquals(listOf("MATCH", "MATCH"), changed["results"].toList().map { it["status"].asString() })
            assertEquals(after, products())
            val finalLinks = links()
            assertEquals(savedLinks, finalLinks.dropLast(1))
            assertEquals(after.last()["Id"], finalLinks.last()["ProductId"])
            assertEquals("C", finalLinks.last()["SellerName"])
        }

        @Test
        fun rollsBackProductWhenLinkFails() {
            val before = products()
            val associations = links()
            database.execute(
                """CREATE TRIGGER fail_link BEFORE INSERT ON SellerProduct
            BEGIN SELECT RAISE(ABORT,'fixture'); END""",
            )
            try {
                val item = send(offer(variant, "B", "new"))["results"].single()
                assertEquals("PROCESSING_ERROR", item["status"].asString())
                assertEquals("PERSISTENCE_FAILURE", item["reason"]["code"].asString())
                assertEquals(0, item["recordIndex"].asInt())
                assertEquals(before, products())
                assertEquals(associations, links())
            } finally {
                database.execute("DROP TRIGGER fail_link")
            }
        }
    }
