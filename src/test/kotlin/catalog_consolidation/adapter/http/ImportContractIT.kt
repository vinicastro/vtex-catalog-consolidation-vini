package catalog_consolidation.adapter.http

import catalog_consolidation.ImportHttpFixture
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.util.UUID
import javax.sql.DataSource
import kotlin.test.assertEquals
import kotlin.test.assertFalse

@org.springframework.test.context.TestPropertySource(properties = ["catalog.import.max-bytes=1024", "catalog.import.max-depth=8"])
class ImportContractIT
    @Autowired
    constructor(
        source: DataSource,
    ) : ImportHttpFixture(source) {
        @Test
        fun summaryViewReturnsOnlySafeIssuesAndConfirmedEffects() {
            val body =
                listOf(
                    offer("Camera Aurora Horizonte", "Loja Resumo", "ok"),
                    offer("Fone de ouvido sem fio", "Loja Resumo", "corrigir"),
                    offer("Fone de ouvido sem fio", "Loja Resumo", "SENTINELA\u0000"),
                )
            val first = post(json.writeValueAsString(body), path = "/imports?view=summary")
            assertEquals(200, first.statusCode())
            val response = json.readTree(first.body())
            assertEquals(setOf("importId", "summary", "issues"), response.propertyNames().toSet())
            val issues = response["issues"].toList()
            assertEquals(listOf(1, 2), issues.map { it["recordIndex"].asInt() })
            assertEquals("corrigir", issues.first()["sourceId"].asString())
            assertEquals("Fone de ouvido sem fio", issues.first()["productName"].asString())
            assertFalse(first.body().contains("SENTINELA"))
            assertEquals("Fone de ouvido sem fio", issues.last()["productName"].asString())
            assertFalse(issues.last().has("sourceId"))
            assertEquals(1, response["summary"]["productsCreated"].asInt())
            assertEquals(1, response["summary"]["sellerLinksCreated"].asInt())
            val replay = json.readTree(post(json.writeValueAsString(body)).body())
            assertEquals(0, replay["summary"]["productsCreated"].asInt())
            assertEquals(0, replay["summary"]["sellerLinksCreated"].asInt())
            assertEquals(1, replay["summary"]["sellerLinksReused"].asInt())
        }

        @Test
        fun correlatesRecordsWithoutRelyingOnSourceIds() {
            val body =
                listOf(
                    offer("Camera Aurora Solar", "A", "x") - "Id",
                    offer("Camera Aurora Prisma", "B", "same"),
                    offer("Camera Aurora Lunar", "C", "same"),
                    offer("Camera Aurora Arco", "D", "same") + ("SellerName" to false),
                )
            val response = post(json.writeValueAsString(body))
            assertEquals(200, response.statusCode())
            val result = json.readTree(response.body())
            assertEquals(listOf(0, 1, 2, 3), result["results"].toList().map { it["recordIndex"].asInt() })
            assertEquals(listOf("NEW", "NEW", "NEW", "INVALID"), result["results"].toList().map { it["status"].asString() })
            assertEquals("same", result["results"][3]["sourceId"].asString())
            assertFalse(result["results"][1].has("sourceId"))
        }

        @Test
        fun refusesOversizeDeepWrongMediaAndLaterLookup() {
            val oversized = post(" ".repeat(1025))
            assertEquals(413, oversized.statusCode())
            assertEquals("PAYLOAD_TOO_LARGE", json.readTree(oversized.body())["reason"]["code"].asString())
            assertEquals(400, post("[".repeat(10) + "]".repeat(10)).statusCode())
            assertEquals(415, post("[]", "text/plain").statusCode())
            val response = post("[]")
            assertEquals(200, response.statusCode())
            val id = json.readTree(response.body())["importId"].asString()
            assertEquals(404, get("/imports/$id").statusCode())
            assertEquals(404, get("/actuator/metrics").statusCode())
        }

        @Test
        fun validatesTypesAndCommercialBrandBeforeIdentityEvaluation() {
            val product = offer("Celular Aurora AR90 128 GB", "Loja", "one")
            val invalidBrand = "™—"
            val body =
                listOf(
                    null,
                    product - "Name",
                    product + ("Id" to 10),
                    product + ("Brand" to invalidBrand),
                    product + ("Name" to "Descrição genérica"),
                    product + ("Brand" to "L’Aurora"),
                )
            val response = post(json.writeValueAsString(body))
            val records = json.readTree(response.body())["results"].toList()
            assertEquals(200, response.statusCode())
            assertEquals(
                listOf("INVALID", "INVALID", "INVALID", "INVALID", "INCONCLUSIVO", "NEW"),
                records.map { it["status"].asString() },
            )
            assertEquals(
                listOf("INVALID_TYPE", "REQUIRED_FIELD", "INVALID_TYPE", "INVALID_BRAND", "GENERIC_DESCRIPTION"),
                records.dropLast(1).map { it["reason"]["code"].asString() },
            )
            assertFalse(response.body().contains(invalidBrand))
        }

        @Test
        fun returnsOnlyPublicFieldsInInputOrder() {
            val name = "Celular Aurora AR70 128 GB"
            val body = json.writeValueAsString(listOf(offer(name, "A", "1"), offer(name, "B", "2")))
            val response = post(body)
            assertEquals(200, response.statusCode())
            assertEquals("no-store", response.headers().firstValue("Cache-Control").orElse(""))
            val result = json.readTree(response.body())
            assertEquals(setOf("importId", "results", "summary"), result.propertyNames().toSet())
            UUID.fromString(result["importId"].asString())
            assertEquals(1, result["summary"]["productsCreated"].asInt())
            assertEquals(2, result["summary"]["sellerLinksCreated"].asInt())
            val records = result["results"].toList()
            assertEquals(listOf(0, 1), records.map { it["recordIndex"].asInt() })
            assertEquals(listOf("NEW", "MATCH"), records.map { it["status"].asString() })
            records.forEach { assertEquals(setOf("recordIndex", "status"), it.propertyNames().toSet()) }
        }

        @Test
        fun rejectsMalformedBatchBeforeAnyWrite() {
            val first = json.writeValueAsString(offer("Celular Aurora AR71 128 GB", "A", "1"))
            for (body in listOf("[$first,", "[$first] {}", "{}")) {
                val response = post(body)
                assertEquals(400, response.statusCode())
                val error = json.readTree(response.body())
                UUID.fromString(error["importId"].asString())
                assertEquals("MALFORMED_BATCH", error["reason"]["code"].asString())
                assertFalse(response.body().contains("AR71"))
            }
            assertEquals(0, database.queryForObject("SELECT count(*) FROM Product WHERE Name LIKE '%AR71%'", Int::class.java))
        }
    }
