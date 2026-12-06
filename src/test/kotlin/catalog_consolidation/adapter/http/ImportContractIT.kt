package catalog_consolidation.adapter.http

import catalog_consolidation.ImportHttpFixture
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.util.UUID
import javax.sql.DataSource
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class ImportContractIT @Autowired constructor(source: DataSource) : ImportHttpFixture(source) {
    @Test
    fun validatesTypesAndCommercialBrandBeforeIdentityEvaluation() {
        val product = offer("Celular Aurora AR90 128 GB", "Loja", "one")
        val invalidBrand = "Marca; trecho incompatível"
        val body = listOf(null, product - "Name", product + ("Id" to 10), product + ("Brand" to invalidBrand),
            product + ("Name" to "Descrição genérica"), product + ("Brand" to "L’Aurora"))
        val response = post(json.writeValueAsString(body))
        val records = json.readTree(response.body())["results"].toList()
        assertEquals(200, response.statusCode())
        assertEquals(listOf("INVALID", "INVALID", "INVALID", "INVALID", "INCONCLUSIVO", "NEW"),
            records.map { it["status"].asString() })
        assertEquals(listOf("INVALID_TYPE", "REQUIRED_FIELD", "INVALID_TYPE", "INVALID_BRAND", "GENERIC_DESCRIPTION"),
            records.dropLast(1).map { it["reason"]["code"].asString() })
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
        assertEquals(setOf("importId", "results"), result.propertyNames().toSet())
        UUID.fromString(result["importId"].asString())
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
