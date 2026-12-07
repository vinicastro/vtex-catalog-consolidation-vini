package catalog_consolidation.adapter.metrics

import catalog_consolidation.ImportHttpFixture
import io.micrometer.core.instrument.MeterRegistry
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
class ImportObservabilityIT
    @Autowired
    constructor(
        source: DataSource,
        private val registry: MeterRegistry,
    ) : ImportHttpFixture(source) {
        @Test
        fun countsOnlyCommittedEffectsAndCorrelatesOperationalFailure(output: CapturedOutput) {
            val body = json.writeValueAsString(listOf(offer("Monitor Aurora LX82", "Loja Confidencial", "x")))
            assertEquals(200, post(body).statusCode())
            assertEquals(200, post(body).statusCode())
            database.execute(
                """CREATE TRIGGER reject_link BEFORE INSERT ON SellerProduct
            BEGIN SELECT RAISE(ABORT,'fixture'); END""",
            )
            try {
                val failed = post(json.writeValueAsString(listOf(offer("Monitor Boreal LX93", "B", "x"))))
                assertEquals(200, failed.statusCode())
                val response = json.readTree(failed.body())
                assertEquals("PROCESSING_ERROR", response["results"][0]["status"].asString())
                val summary = response["summary"]
                assertEquals(1, summary["processingErrors"].asInt())
                assertEquals(0, summary["productsCreated"].asInt())
                assertEquals(0, summary["sellerLinksCreated"].asInt())
                assertEquals(0, summary["sellerLinksReused"].asInt())
                val recordLogs =
                    output.all
                        .lineSequence()
                        .filter { it.startsWith("{") }
                        .map { json.readTree(it) }
                        .filter { it["message"]?.asString() == "import.record" }
                        .toList()
                assertTrue(recordLogs.any { it["status"].asString() == "NEW" && it["level"].asString() == "INFO" })
                assertTrue(
                    recordLogs.any {
                        it["importId"].asString() == response["importId"].asString() &&
                            it["status"].asString() == "PROCESSING_ERROR" && it["level"].asString() == "ERROR"
                    },
                )
                assertTrue(recordLogs.none { it["status"].asString() == "MATCH" })
                assertTrue(output.all.contains(response["importId"].asString()))
                assertTrue(
                    output.all.lineSequence().any {
                        it.contains("import.started") && it.contains(response["importId"].asString())
                    },
                )
                assertTrue(output.all.contains("import.completed"))
                assertTrue(output.all.contains("durationMs"))
                assertTrue(output.all.contains("classifications"))
                assertTrue(Regex(""""recordIndex"\s*:\s*0""").containsMatchIn(output.all))
                assertFalse(output.all.contains("Loja Confidencial"))
            } finally {
                database.execute("DROP TRIGGER reject_link")
            }
            assertEquals(1.0, registry.get("catalog.import.products.created").counter().count())
            assertEquals(
                1.0,
                registry
                    .get("catalog.import.links")
                    .tag("effect", "reused")
                    .counter()
                    .count(),
            )
            assertEquals(
                1.0,
                registry
                    .get("catalog.import.links")
                    .tag("effect", "created")
                    .counter()
                    .count(),
            )
            assertEquals(
                1.0,
                registry
                    .get("catalog.import.records")
                    .tag("status", "PROCESSING_ERROR")
                    .counter()
                    .count(),
            )
            assertEquals(3.0, registry.get("catalog.import.records.received").counter().count())
            assertEquals(
                3L,
                registry
                    .get("catalog.import.requests")
                    .tag("status", "200")
                    .timer()
                    .count(),
            )
            assertTrue(registry.meters.none { it.id.getTag("importId") != null || it.id.getTag("recordIndex") != null })
        }
    }
