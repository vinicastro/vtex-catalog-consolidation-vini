package catalog_consolidation

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.core.io.ClassPathResource
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import java.nio.file.Path
import java.sql.DriverManager
import javax.sql.DataSource
import kotlin.test.assertEquals

@SpringBootTest
class CatalogConfigurationIT
    @Autowired
    constructor(
        private val dataSource: DataSource,
    ) {
        companion object {
            @TempDir
            @JvmStatic
            lateinit var directory: Path

            @JvmStatic
            @DynamicPropertySource
            fun database(properties: DynamicPropertyRegistry) {
                val path = directory.resolve("catálogo #1.db")
                DriverManager.getConnection("jdbc:sqlite:$path").use {
                    ResourceDatabasePopulator(ClassPathResource("catalog/legacy.sql")).populate(it)
                }
                properties.add("catalog.db-path") { path.toString() }
                properties.add("catalog.busy-timeout-ms") { 137 }
            }
        }

        @Test
        fun contextLoadsWithMigratedCatalogAndConfiguresEachConnection() {
            repeat(2) {
                dataSource.connection.use { c ->
                    c.createStatement().use { statement ->
                        for ((pragma, expected) in mapOf("user_version" to 1, "foreign_keys" to 1, "busy_timeout" to 137)) {
                            statement.executeQuery("PRAGMA $pragma").use { rows ->
                                check(rows.next())
                                assertEquals(expected, rows.getInt(1), pragma)
                            }
                        }
                    }
                }
            }
        }
    }
