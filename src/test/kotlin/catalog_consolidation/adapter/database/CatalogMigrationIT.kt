package catalog_consolidation.adapter.database

import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.core.io.ClassPathResource
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith

class CatalogMigrationIT {
    @TempDir
    lateinit var directory: Path

    private fun connect(): Connection =
        DriverManager.getConnection("jdbc:sqlite:${directory.resolve("catalog.db")}").also {
            it.createStatement().use { statement -> statement.execute("PRAGMA foreign_keys = ON") }
        }

    @BeforeEach
    fun prepareLegacyCatalog() {
        connect().use { ResourceDatabasePopulator(ClassPathResource("catalog/legacy.sql")).populate(it) }
    }

    private fun migrate() = connect().use { CatalogMigration.migrate(it) }

    private fun rows(sql: String) =
        connect().use { connection ->
            connection.createStatement().use { statement ->
                statement.executeQuery(sql).use { result ->
                    buildList {
                        while (result.next()) add((1..result.metaData.columnCount).map { result.getString(it) })
                    }
                }
            }
        }

    private fun execute(sql: String) = connect().use { it.createStatement().use { st -> st.execute(sql) } }

    private fun legacyData() =
        listOf(
            rows("SELECT * FROM Product ORDER BY Id"),
            rows("SELECT Id, SellerName, ProductId, SellerProductId FROM SellerProduct ORDER BY Id"),
            rows("SELECT name, seq FROM sqlite_sequence ORDER BY name"),
        )

    private fun snapshot() =
        legacyData() +
            listOf(
                rows("SELECT type, name, sql FROM sqlite_schema ORDER BY name"),
                rows("PRAGMA user_version"),
            )

    @Test
    fun preservesLegacyAndValidatesRestart() {
        val before = legacyData()
        migrate()
        assertEquals(before, legacyData())
        val migrated = snapshot()
        migrate()
        assertEquals(migrated, snapshot())
        assertEquals(listOf(listOf("1")), rows("PRAGMA user_version"))
        assertEquals(listOf(listOf("loja á  b"), listOf("loja á  b")), rows("SELECT SellerKey FROM SellerProduct ORDER BY Id"))
        assertEquals(listOf(listOf("ok")), rows("PRAGMA integrity_check"))
        assertEquals(emptyList(), rows("PRAGMA foreign_key_check"))
        assertFailsWith<SQLException> { execute("DELETE FROM Product WHERE Id = 2") }
        assertFailsWith<SQLException> { execute("INSERT INTO SellerProduct(SellerName,ProductId,SellerKey) VALUES ('X',900,'x')") }
        assertFailsWith<SQLException> {
            execute(
                "INSERT INTO SellerProduct(SellerName,ProductId,SellerKey) VALUES ('LOJA Á  B',2,'loja á  b')",
            )
        }
        assertFailsWith<SQLException> { execute("INSERT INTO SellerProduct(SellerName,ProductId) VALUES ('X',2)") }
        execute("INSERT INTO Product(Name) VALUES ('Produto novo')")
        execute("INSERT INTO SellerProduct(SellerName,ProductId,SellerKey) VALUES ('X',41,'x')")
        assertEquals(listOf(listOf("51", null)), rows("SELECT Id, SellerProductId FROM SellerProduct WHERE ProductId=41"))
    }

    @Test
    fun preservesHighWaterMarkEvenWhenAllLinksWereDeleted() {
        execute("DELETE FROM SellerProduct")
        val before = legacyData()
        migrate()
        assertEquals(before, legacyData())
    }

    @Test
    fun acceptsLegacyCatalogWithNoHistoricalLinkSequence() {
        execute("DELETE FROM SellerProduct")
        execute("DELETE FROM sqlite_sequence WHERE name='SellerProduct'")
        val before = legacyData()
        migrate()
        assertEquals(before, legacyData())
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "INSERT INTO SellerProduct VALUES (10, 'loja á  b', 2, 123)",
            "INSERT INTO SellerProduct VALUES (10, '   ', 2, 123)",
            "INSERT INTO SellerProduct VALUES (10, 'Loja', 2, 'incompatível')",
            "ALTER TABLE Product ADD COLUMN Extra TEXT",
            "CREATE UNIQUE INDEX external_index ON SellerProduct(SellerName)",
            "CREATE VIEW external_view AS SELECT * FROM SellerProduct",
            "CREATE TRIGGER external_trigger AFTER INSERT ON SellerProduct BEGIN SELECT 1; END",
            "CREATE TABLE external_table (parent REFERENCES SellerProduct(Id))",
            "PRAGMA user_version = 9",
            "PRAGMA user_version = 1",
        ],
    )
    fun abortsWithoutChangingLegacy(sql: String) {
        execute(sql)
        assertRejectedWithoutChanges()
    }

    @Test
    fun rejectsOrphanFromLegacyWriter() {
        connect().use { c ->
            c.createStatement().use {
                it.execute("PRAGMA foreign_keys = OFF")
                it.execute("INSERT INTO SellerProduct VALUES (11, 'Loja', 600, 123)")
            }
        }
        assertRejectedWithoutChanges()
    }

    @Test
    fun rejectsDriftAfterSuccessfulMigration() {
        migrate()
        execute("ALTER TABLE SellerProduct ADD COLUMN unexpected TEXT")
        assertRejectedWithoutChanges()
    }

    private fun assertRejectedWithoutChanges() {
        val before = snapshot()
        assertFails { migrate() }
        assertEquals(before, snapshot())
    }
}
