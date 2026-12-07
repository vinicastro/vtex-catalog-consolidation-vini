package catalog_consolidation.adapter.database

import catalog_consolidation.ImportHttpFixture
import catalog_consolidation.domain.product.OfferProductResolution
import catalog_consolidation.domain.product.Product
import catalog_consolidation.port.out.WriteResult
import io.micrometer.core.instrument.MeterRegistry
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.datasource.AbstractDataSource
import org.springframework.test.context.TestPropertySource
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy
import java.sql.Connection
import java.sql.SQLException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import javax.sql.DataSource
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

@TestPropertySource(
    properties = [
        "catalog.busy-timeout-ms=600", "catalog.import.max-admitted=2",
        "catalog.import.writer-wait-ms=80",
    ],
)
class ImportResilienceIT
    @Autowired
    constructor(
        private val source: DataSource,
        private val metrics: MeterRegistry,
    ) : ImportHttpFixture(source) {
        @Test
        fun rejectsAdmissionWhileAnotherBodyIsBeingRead() {
            val occupied = java.util.concurrent.CountDownLatch(1)
            val release = java.util.concurrent.CountDownLatch(1)
            val controller =
                catalog_consolidation.adapter.http.ImportController(
                    catalog_consolidation.adapter.configuration
                        .CatalogConfiguration()
                        .importJsonReader(json, 1_048_576, 32),
                    catalog_consolidation.service.consolidation.ImportCatalogService(SqliteCatalog(source)),
                    catalog_consolidation.adapter.metrics.ImportMetrics(
                        io.micrometer.core.instrument.simple
                            .SimpleMeterRegistry(),
                    ),
                    1,
                )
            val slowRequest =
                object : org.springframework.mock.web.MockHttpServletRequest() {
                    override fun getInputStream(): jakarta.servlet.ServletInputStream {
                        occupied.countDown()
                        check(release.await(5, TimeUnit.SECONDS))
                        return super.getInputStream()
                    }
                }.apply { setContent("[]".toByteArray()) }
            val first = CompletableFuture.supplyAsync { controller.importBatch(slowRequest) }
            try {
                assertTrue(occupied.await(5, TimeUnit.SECONDS))
                val failure =
                    assertFailsWith<catalog_consolidation.adapter.http.ImportHttpFailure> {
                        controller.importBatch(
                            org.springframework.mock.web
                                .MockHttpServletRequest(),
                        )
                    }
                assertEquals(503, failure.status.value())
            } finally {
                release.countDown()
            }
            assertEquals(200, first.get(5, TimeUnit.SECONDS).statusCode.value())
        }

        @Test
        fun distinguishesOpeningFailureFromBusyDuringJdbcCommit() {
            val productResolution = OfferProductResolution.NewProduct(Product("Camera Lumen Vereda", "Lumen", null))
            val unavailable =
                object : AbstractDataSource() {
                    override fun getConnection(): Connection = throw SQLException("fixture")

                    override fun getConnection(
                        username: String?,
                        password: String?,
                    ) = connection
                }
            assertEquals(WriteResult.NotStarted, SqliteCatalog(unavailable).confirm(productResolution, "A"))

            var commits = 0
            var resets = 0
            val failingCommit =
                object : AbstractDataSource() {
                    override fun getConnection(): Connection {
                        val actual = source.connection
                        return Proxy.newProxyInstance(
                            Connection::class.java.classLoader,
                            arrayOf(Connection::class.java),
                        ) { _, method, args ->
                            if (method.name == "commit") {
                                commits++
                                throw SQLException("fixture", null, 5)
                            }
                            if (method.name == "setAutoCommit" && args?.firstOrNull() == true) resets++
                            try {
                                method.invoke(actual, *(args ?: emptyArray()))
                            } catch (failure: InvocationTargetException) {
                                throw failure.targetException
                            }
                        } as Connection
                    }

                    override fun getConnection(
                        username: String?,
                        password: String?,
                    ) = connection
                }
            assertEquals(WriteResult.Unconfirmed, SqliteCatalog(failingCommit).confirm(productResolution, "A"))
            assertEquals(1, commits)
            assertEquals(0, resets)
            assertEquals(0, database.queryForObject("SELECT count(*) FROM Product WHERE Name = ?", Int::class.java, "Camera Lumen Vereda"))
        }

        @Test
        fun secondOfferCanCreateProductAfterFirstLinkRollsBack() {
            database.execute(
                """CREATE TRIGGER reject_first BEFORE INSERT ON SellerProduct
                WHEN NEW.SellerKey = 'primeira' BEGIN SELECT RAISE(ABORT,'fixture'); END""",
            )
            try {
                val name = "Camera Aurora Nebulosa"
                val response = post(json.writeValueAsString(listOf(offer(name, "Primeira", "1"), offer(name, "Segunda", "2"))))
                val records = json.readTree(response.body())["results"].toList()
                assertEquals(listOf("PROCESSING_ERROR", "NEW"), records.map { it["status"].asString() })
                assertEquals("PERSISTENCE_FAILURE", records.first()["reason"]["code"].asString())
                assertEquals(
                    listOf("Segunda"),
                    database.queryForList(
                        "SELECT SellerName FROM SellerProduct JOIN Product ON ProductId = Product.Id WHERE Name = ?",
                        String::class.java,
                        name,
                    ),
                )
            } finally {
                database.execute("DROP TRIGGER reject_first")
            }
        }

        @Test
        fun returns503WhenSnapshotCannotBeRead() {
            val body = json.writeValueAsString(listOf(offer("Monitor Boreal Lua", "Z", "x")))
            assertEquals(200, get("/actuator/health").statusCode())
            database.execute("ALTER TABLE SellerProduct RENAME TO LinkOffline")
            try {
                assertEquals(503, get("/actuator/health").statusCode())
            } finally {
                database.execute("ALTER TABLE LinkOffline RENAME TO SellerProduct")
            }
            assertEquals(200, get("/actuator/health").statusCode())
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
            val port =
                object : catalog_consolidation.port.out.CatalogPort by delegate {
                    override fun confirm(
                        productResolution: catalog_consolidation.domain.product.OfferProductResolution,
                        sellerName: String,
                    ): catalog_consolidation.port.out.WriteResult {
                        val saved = delegate.confirm(productResolution, sellerName)
                        if (!first) return saved
                        first = false
                        assertIs<catalog_consolidation.port.out.WriteResult.Committed>(saved)
                        return catalog_consolidation.port.out.WriteResult.Unconfirmed
                    }
                }
            val service = catalog_consolidation.service.consolidation.ImportCatalogService(port)
            val product = catalog_consolidation.domain.product.Product("Monitor Boreal LUA97", "Boreal", null)
            val offers =
                listOf("Quinta", "Sexta").mapIndexed { index, name ->
                    catalog_consolidation.domain.consolidation.ImportRecord
                        .Offer(index, null, name, product)
                }
            val batch = catalog_consolidation.domain.consolidation.ImportBatch(java.util.UUID.randomUUID(), offers)
            val failedRecords = service.importBatch(batch).records
            assertEquals(listOf("PROCESSING_ERROR", "PROCESSING_ERROR"), failedRecords.map { it.status.name })
            assertEquals(listOf("COMMIT_UNCONFIRMED", "PROCESSING_INTERRUPTED"), failedRecords.map { it.reason?.name })
            assertEquals(
                listOf("quinta"),
                database.queryForList("SELECT SellerKey FROM SellerProduct WHERE SellerKey IN ('quinta','sexta')", String::class.java),
            )
            assertEquals(
                listOf("MATCH", "MATCH"),
                service
                    .importBatch(batch.copy(importId = java.util.UUID.randomUUID()))
                    .records
                    .map { it.status.name },
            )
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
                    System.nanoTime() < deadline
                ) {
                    Thread.sleep(5)
                }
                assertEquals(1.0, metrics.get("catalog.import.retries").counter().count())
                lock.rollback()
                assertEquals("NEW", json.readTree(first.get(5, TimeUnit.SECONDS).body())["results"][0]["status"].asString())
            }
            assertTrue(database.queryForList("PRAGMA foreign_key_check").isEmpty())
        }
    }
