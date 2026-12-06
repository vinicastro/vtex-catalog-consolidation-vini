package catalog_consolidation.adapter.database

import catalog_consolidation.ImportHttpFixture
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.context.TestPropertySource
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import javax.sql.DataSource
import io.micrometer.core.instrument.MeterRegistry
import kotlin.test.*

@TestPropertySource(properties = ["catalog.busy-timeout-ms=600", "catalog.import.max-admitted=2",
    "catalog.import.writer-wait-ms=80"])
class ImportResilienceIT @Autowired constructor(private val source: DataSource, private val metrics: MeterRegistry) : ImportHttpFixture(source) {
    @Test
    fun rejectsAdmissionWhileAnotherBodyIsBeingRead() {
        val occupied = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        val controller = catalog_consolidation.adapter.http.ImportController(
            catalog_consolidation.adapter.http.ImportJsonReader(json),
            catalog_consolidation.service.consolidation.ImportCatalogService(SqliteCatalog(source)),
            catalog_consolidation.adapter.metrics.ImportMetrics(io.micrometer.core.instrument.simple.SimpleMeterRegistry()), 1
        )
        val slowRequest = object : org.springframework.mock.web.MockHttpServletRequest() {
            override fun getInputStream(): jakarta.servlet.ServletInputStream {
                occupied.countDown()
                check(release.await(5, TimeUnit.SECONDS))
                return super.getInputStream()
            }
        }.apply { setContent("[]".toByteArray()) }
        val first = CompletableFuture.supplyAsync { controller.importBatch(slowRequest) }
        try {
            assertTrue(occupied.await(5, TimeUnit.SECONDS))
            val failure = assertFailsWith<catalog_consolidation.adapter.http.ImportHttpFailure> {
                controller.importBatch(org.springframework.mock.web.MockHttpServletRequest())
            }
            assertEquals(503, failure.status.value())
        } finally {
            release.countDown()
        }
        assertEquals(200, first.get(5, TimeUnit.SECONDS).statusCode.value())
    }

    @Test
    fun returns503WhenSnapshotCannotBeRead() {
        val body = json.writeValueAsString(listOf(offer("Monitor Boreal Lua", "Z", "x")))
        database.execute("ALTER TABLE Product RENAME TO ProductOffline")
        try {
            val response = post(body)
            assertEquals(503, response.statusCode())
            assertEquals("CATALOG_UNAVAILABLE", json.readTree(response.body())["reason"]["code"].asString())
        } finally {
            database.execute("ALTER TABLE ProductOffline RENAME TO Product")
        }
        assertTrue(database.queryForList("PRAGMA foreign_key_check").isEmpty())
    }

    @Test
    fun uncertainCommitStopsCurrentBatchAndNextBatchRebuildsSnapshot() {
        val delegate = SqliteCatalog(source)
        var first = true
        val port = object : catalog_consolidation.port.out.CatalogPort by delegate {
            override fun confirm(destination: catalog_consolidation.domain.product.Destination, sellerName: String):
                catalog_consolidation.port.out.WriteResult {
                val saved = delegate.confirm(destination, sellerName)
                if (!first) return saved
                first = false
                assertIs<catalog_consolidation.port.out.WriteResult.Committed>(saved)
                return catalog_consolidation.port.out.WriteResult.Unconfirmed
            }
        }
        val service = catalog_consolidation.service.consolidation.ImportCatalogService(port)
        val product = catalog_consolidation.domain.product.Product("Monitor Boreal LUA97", "Boreal", null)
        val offers = listOf("Quinta", "Sexta").mapIndexed { index, name ->
            catalog_consolidation.domain.consolidation.ImportRecord.Offer(index, null, name, product)
        }
        val batch = catalog_consolidation.domain.consolidation.ImportBatch(java.util.UUID.randomUUID(), offers)
        assertEquals(listOf("PROCESSING_ERROR", "PROCESSING_ERROR"), service.importBatch(batch).records.map { it.status.name })
        assertEquals(listOf("quinta"), database.queryForList("SELECT SellerKey FROM SellerProduct WHERE SellerKey IN ('quinta','sexta')", String::class.java))
        assertEquals(listOf("MATCH", "MATCH"), service.importBatch(batch.copy(importId = java.util.UUID.randomUUID()))
            .records.map { it.status.name })
        val restarted = catalog_consolidation.service.consolidation.ImportCatalogService(SqliteCatalog(source))
        assertEquals(listOf("MATCH", "MATCH"), restarted.importBatch(batch).records.map { it.status.name })
        assertEquals(1, database.queryForObject("SELECT count(*) FROM Product WHERE Name='Monitor Boreal LUA97'", Int::class.java))
    }

    @Test
    fun concurrentEquivalentImportsCreateOnlyOneProduct() {
        val body = json.writeValueAsString(listOf(offer("Monitor Boreal LUA88", "A", "x")))
        val responses = (1..2).map { CompletableFuture.supplyAsync { post(body) } }.map { it.get(5, TimeUnit.SECONDS) }
        assertTrue(responses.all { it.statusCode() in listOf(200, 503) })
        assertEquals(200, post(body).statusCode())
        assertEquals(1, database.queryForObject("SELECT count(*) FROM Product WHERE Name='Monitor Boreal LUA88'", Int::class.java))
        assertEquals(1, database.queryForObject("SELECT count(*) FROM SellerProduct WHERE SellerKey='a'", Int::class.java))
    }

    @Test
    fun writerWaitExpiresAndBusyWriteCanRetryAfterRelease() {
        val body = json.writeValueAsString(listOf(offer("Monitor Boreal AX89", "B", "x")))
        source.connection.use { lock ->
            lock.autoCommit = false
            lock.createStatement().use { it.executeUpdate("UPDATE Product SET Name=Name") }
            val first = CompletableFuture.supplyAsync { post(body) }
            Thread.sleep(200)
            val second = post(body)
            assertEquals(503, second.statusCode())
            assertEquals("IMPORT_SATURATED", json.readTree(second.body())["reason"]["code"].asString())
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3)
            while (metrics.find("catalog.import.retries").counter()?.count() != 1.0 &&
                System.nanoTime() < deadline) Thread.sleep(5)
            assertEquals(1.0, metrics.get("catalog.import.retries").counter().count())
            lock.rollback()
            assertEquals("NEW", json.readTree(first.get(5, TimeUnit.SECONDS).body())["results"][0]["status"].asString())
        }
        assertTrue(database.queryForList("PRAGMA foreign_key_check").isEmpty())
    }
}
