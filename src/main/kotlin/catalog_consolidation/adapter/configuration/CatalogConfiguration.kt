package catalog_consolidation.adapter.configuration

import catalog_consolidation.adapter.database.CatalogMigration
import catalog_consolidation.adapter.database.SqliteCatalog
import catalog_consolidation.adapter.http.ImportJsonReader
import catalog_consolidation.domain.matching.ApprovedIdentityFacts
import catalog_consolidation.port.out.CatalogPort
import catalog_consolidation.port.out.ImportTelemetry
import catalog_consolidation.service.consolidation.ImportCatalogService
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.health.contributor.Health
import org.springframework.boot.health.contributor.HealthIndicator
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.jdbc.datasource.AbstractDataSource
import org.sqlite.SQLiteConfig
import org.sqlite.SQLiteOpenMode
import tools.jackson.databind.ObjectMapper
import java.nio.file.Files
import java.nio.file.Path
import java.sql.Connection
import java.sql.SQLFeatureNotSupportedException
import javax.sql.DataSource

@Configuration(proxyBeanMethods = false)
class CatalogConfiguration {
    @Bean
    fun catalogPort(dataSource: DataSource) = SqliteCatalog(dataSource)

    @Bean
    fun catalogHealthIndicator(dataSource: DataSource): HealthIndicator =
        HealthIndicator {
            try {
                dataSource.connection.use { connection ->
                    connection.createStatement().use { statement ->
                        statement.executeQuery("SELECT 1 FROM pragma_user_version WHERE user_version = 1").use { rows ->
                            check(rows.next())
                        }
                        statement
                            .executeQuery(
                                "SELECT Product.Id, SellerProduct.SellerKey FROM Product JOIN SellerProduct ON Product.Id = SellerProduct.ProductId LIMIT 0",
                            ).close()
                    }
                }
                Health.up().build()
            } catch (_: Exception) {
                Health.down().build()
            }
        }

    @Bean
    fun approvedIdentityFacts() = ApprovedIdentityFacts()

    @Bean
    fun importCatalog(
        catalog: CatalogPort,
        telemetry: ImportTelemetry,
        identityFacts: ApprovedIdentityFacts,
        @Value("\${catalog.import.writer-wait-ms:1500}") writerWaitMs: Long,
        @Value("\${catalog.import.retry-count:1}") retryCount: Int,
        @Value("\${catalog.import.retry-window-ms:3500}") retryWindowMs: Long,
        @Value("\${catalog.import.processing-ms:15000}") processingMs: Long,
    ) = ImportCatalogService(
        catalog,
        identityFacts = identityFacts,
        telemetry = telemetry,
        writerWaitMs = writerWaitMs,
        retryCount = retryCount,
        retryWindowMs = retryWindowMs,
        processingMs = processingMs,
    )

    @Bean
    fun importJsonReader(
        mapper: ObjectMapper,
        @Value("\${catalog.import.max-bytes:1048576}") maxBytes: Int,
        @Value("\${catalog.import.max-depth:32}") maxDepth: Int,
    ): ImportJsonReader {
        require(maxDepth > 0)
        val parserFactory =
            mapper
                .tokenStreamFactory()
                .rebuild()
                .streamReadConstraints(
                    tools.jackson.core.StreamReadConstraints
                        .builder()
                        .maxNestingDepth(maxDepth)
                        .build(),
                ).build()
        return ImportJsonReader(mapper, maxBytes, parserFactory)
    }

    @Bean
    fun catalogDataSource(
        @Value("\${catalog.db-path}") databasePath: String,
        @Value("\${catalog.busy-timeout-ms}") busyTimeoutMs: Int,
    ): DataSource {
        require(databasePath.isNotBlank()) { "Configure CATALOG_DB_PATH com uma cópia de trabalho existente." }
        require(busyTimeoutMs >= 0) { "O tempo de espera do SQLite deve ser não negativo." }
        val path = Path.of(databasePath)
        require(Files.isRegularFile(path)) { "O banco de trabalho deve ser um arquivo existente." }
        val source = CatalogDataSource(path, busyTimeoutMs)
        source.connection.use(CatalogMigration::migrate)
        return source
    }
}

private class CatalogDataSource(
    private val path: Path,
    busyTimeoutMs: Int,
) : AbstractDataSource() {
    private val reference = Path.of("data", "reference", "catalog.db")
    private val config =
        SQLiteConfig().apply {
            resetOpenMode(SQLiteOpenMode.CREATE)
            enforceForeignKeys(true)
            setBusyTimeout(busyTimeoutMs)
        }

    override fun getConnection(): Connection {
        if (!Files.isRegularFile(path)) throw java.sql.SQLException("O banco de trabalho deve ser um arquivo existente.")
        val existing = path.toRealPath()
        require(!existing.endsWith(reference) && !(Files.exists(reference) && Files.isSameFile(existing, reference))) {
            "Escolha uma cópia de trabalho fora da base de referência."
        }
        val connection = config.createConnection("jdbc:sqlite:${existing.toUri().toASCIIString()}?mode=rw")
        try {
            connection.createStatement().use { statement ->
                statement.executeQuery("PRAGMA foreign_keys").use { result ->
                    check(result.next() && result.getInt(1) == 1) { "A conexão SQLite exige chaves estrangeiras ativas." }
                }
            }
            return connection
        } catch (failure: Throwable) {
            runCatching { connection.close() }.onFailure(failure::addSuppressed)
            throw failure
        }
    }

    override fun getConnection(
        username: String?,
        password: String?,
    ): Connection {
        if (username == null && password == null) return connection
        throw SQLFeatureNotSupportedException("Credenciais JDBC não se aplicam ao catálogo SQLite local.")
    }
}
