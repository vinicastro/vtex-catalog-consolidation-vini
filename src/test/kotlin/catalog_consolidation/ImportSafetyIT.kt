package catalog_consolidation

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import javax.sql.DataSource
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@ExtendWith(OutputCaptureExtension::class)
class ImportSafetyIT
    @Autowired
    constructor(
        source: DataSource,
    ) : ImportHttpFixture(source) {
        @Test
        fun rejectsSuspiciousFieldsWithoutEchoAndKeepsCommercialPunctuation(output: CapturedOutput) {
            val fields = listOf("Id", "Name", "Brand", "Category", "SellerName")
            val marker = "SENTINELA;\u0000"
            val invalid = fields.map { field -> offer("Monitor Aurora Lua 27\"", "José-Luís", "x") + (field to marker) }
            val valid =
                listOf("Levi's", "L'Oréal", "Johnson & Johnson").mapIndexed { index, brand ->
                    offer("Monitor Aurora Lua 27\"", "José-Luís", "v$index") + ("Brand" to brand)
                }
            val rejected = post(json.writeValueAsString(invalid))
            assertEquals(200, rejected.statusCode())
            val items = json.readTree(rejected.body())["results"].toList()
            assertEquals(fields, items.map { it["reason"]["field"].asString() })
            assertTrue(items.all { it["reason"]["code"].asString() == "SUSPICIOUS_CONTENT" })
            assertFalse(rejected.body().contains("SENTINELA"))
            assertFalse(output.all.contains("SENTINELA"))
            for ((index, entry) in valid.withIndex()) {
                val distinct =
                    entry +
                        (
                            "Name" to
                                listOf(
                                    "Monitor Levi's Lua 27\"",
                                    "Câmera L’Oréal Ágata".replace('’', '\''),
                                    "Tênis Johnson & Johnson Solar",
                                )[index]
                        )
                val result = post(json.writeValueAsString(listOf(invalid.first(), distinct)))
                assertEquals(listOf("INVALID", "NEW"), json.readTree(result.body())["results"].toList().map { it["status"].asString() })
            }
            assertEquals("ok", database.queryForObject("PRAGMA integrity_check", String::class.java))
            assertTrue(database.queryForList("PRAGMA foreign_key_check").isEmpty())
        }
    }
