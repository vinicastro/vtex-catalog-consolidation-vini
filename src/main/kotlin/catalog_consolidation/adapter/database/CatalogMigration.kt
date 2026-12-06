package catalog_consolidation.adapter.database

import catalog_consolidation.domain.seller.toSellerKey
import java.sql.Connection
import java.sql.ResultSet

internal object CatalogMigration {
    private const val PRODUCT = """CREATE TABLE Product (
        Id INTEGER PRIMARY KEY AUTOINCREMENT, Name TEXT NOT NULL, Brand TEXT, Category TEXT)"""
    private const val LINK_COLUMNS = """Id INTEGER PRIMARY KEY AUTOINCREMENT, SellerName TEXT NOT NULL,
        ProductId INTEGER CONSTRAINT FK_Product_Id REFERENCES Product (Id) NOT NULL"""
    private const val LEGACY_LINK = "CREATE TABLE SellerProduct ($LINK_COLUMNS, SellerProductId INTEGER NOT NULL)"
    private const val CURRENT_LINK = "CREATE TABLE SellerProduct ($LINK_COLUMNS, SellerProductId INTEGER, SellerKey TEXT NOT NULL)"
    private const val UNIQUE_LINK = "CREATE UNIQUE INDEX ux_product_seller ON SellerProduct(ProductId, SellerKey)"
    private const val LEGACY_COLUMNS = "Id, SellerName, ProductId, SellerProductId"

    // A conexão é exclusiva da inicialização. DDL, dados, sequência e versão confirmam juntos.
    fun migrate(connection: Connection) {
        check(connection.autoCommit)
        check(connection.number("PRAGMA foreign_keys") == 1L) { "A conexão exige chaves estrangeiras ativas." }
        connection.autoCommit = false
        try {
            val version = connection.number("PRAGMA user_version")
            check(version == 0L || version == 1L) { "Versão de catálogo desconhecida: $version." }
            verifySchema(connection, migrated = version == 1L)
            verifyIntegrity(connection)
            if (version == 0L) {
                rebuildLinks(connection)
                verifySchema(connection, migrated = true)
                verifyIntegrity(connection)
                connection.execute("PRAGMA user_version = 1")
            }
            connection.commit()
        } catch (failure: Throwable) {
            try {
                connection.rollback()
            } catch (rollbackFailure: Throwable) {
                failure.addSuppressed(rollbackFailure)
            }
            throw failure
        }
        connection.autoCommit = true
    }

    private fun verifySchema(
        connection: Connection,
        migrated: Boolean,
    ) {
        // A lista fechada protege também CHECKs, collations, triggers, views e FKs de terceiros.
        val expected =
            mutableMapOf(
                "Product" to PRODUCT,
                "SellerProduct" to if (migrated) CURRENT_LINK else LEGACY_LINK,
                "sqlite_sequence" to "CREATE TABLE sqlite_sequence(name,seq)",
            )
        if (migrated) expected["ux_product_seller"] = UNIQUE_LINK
        connection.query("SELECT name, sql FROM main.sqlite_schema") { rows ->
            while (rows.next()) {
                val ddl = expected.remove(rows.getString("name"))
                check(ddl != null && normalizeDdl(ddl) == normalizeDdl(rows.getString("sql").orEmpty())) {
                    "Esquema divergente ou objeto desconhecido no catálogo."
                }
            }
        }
        check(expected.isEmpty()) { "Faltam estruturas obrigatórias no catálogo." }
    }

    private fun normalizeDdl(sql: String) =
        sql
            .trim()
            .lowercase()
            .replace(Regex("\\s+"), " ")
            .replace(Regex("\\s*([(),])\\s*"), "$1")

    private fun verifyIntegrity(connection: Connection) {
        check(connection.query("PRAGMA foreign_key_check") { !it.next() }) { "O catálogo contém vínculo órfão." }
        check(connection.query("PRAGMA integrity_check") { it.next() && it.getString(1) == "ok" && !it.next() }) {
            "A integridade do catálogo não pôde ser confirmada."
        }
    }

    private fun rebuildLinks(connection: Connection) {
        val old = "SellerProduct_legacy"
        connection.execute("ALTER TABLE SellerProduct RENAME TO $old")
        connection.execute(CURRENT_LINK)
        connection.execute(UNIQUE_LINK)
        copyLegacyLinks(connection, old)
        verifyLegacyLinks(connection, old)
        preserveSequence(connection, old)
        connection.execute("DROP TABLE $old")
    }

    private fun copyLegacyLinks(
        connection: Connection,
        old: String,
    ) {
        val insert = """INSERT INTO SellerProduct ($LEGACY_COLUMNS, SellerKey)
            SELECT $LEGACY_COLUMNS, ? FROM $old WHERE Id = ?"""
        connection.prepareStatement(insert).use { write ->
            connection.query("SELECT Id, SellerName, typeof(SellerName), typeof(SellerProductId) FROM $old ORDER BY Id") { rows ->
                while (rows.next()) {
                    check(rows.getString(3) == "text" && rows.getString(4) == "integer") { "Tipo legado incompatível." }
                    write.setString(1, rows.getString(2).toSellerKey())
                    write.setLong(2, rows.getLong(1))
                    check(write.executeUpdate() == 1) { "Falha ao copiar vínculo legado." }
                }
            }
        }
    }

    private fun verifyLegacyLinks(
        connection: Connection,
        old: String,
    ) {
        check(connection.number("SELECT count(*) FROM $old") == connection.number("SELECT count(*) FROM SellerProduct"))
        for ((source, target) in listOf(old to "SellerProduct", "SellerProduct" to old)) {
            val difference = "SELECT $LEGACY_COLUMNS FROM $source EXCEPT SELECT $LEGACY_COLUMNS FROM $target"
            check(connection.query(difference) { !it.next() }) { "Divergência nos valores legados." }
        }
    }

    private fun preserveSequence(
        connection: Connection,
        old: String,
    ) {
        // A sequência pode exceder MAX(Id), inclusive quando o último vínculo foi excluído.
        connection.execute(
            """UPDATE sqlite_sequence SET seq = (SELECT seq FROM sqlite_sequence WHERE name = '$old')
            WHERE name = 'SellerProduct' AND EXISTS (SELECT 1 FROM sqlite_sequence WHERE name = '$old')""",
        )
        connection.execute(
            """INSERT INTO sqlite_sequence(name, seq) SELECT 'SellerProduct', seq FROM sqlite_sequence
            WHERE name = '$old' AND NOT EXISTS (SELECT 1 FROM sqlite_sequence WHERE name = 'SellerProduct')""",
        )
        check(
            connection.query(
                """SELECT seq FROM sqlite_sequence WHERE name = '$old'
            EXCEPT SELECT seq FROM sqlite_sequence WHERE name = 'SellerProduct'""",
            ) { !it.next() },
        )
    }

    private fun Connection.number(sql: String) =
        query(sql) { rows ->
            check(rows.next())
            rows.getLong(1)
        }

    private fun Connection.execute(sql: String) = createStatement().use { it.execute(sql) }

    private fun <T> Connection.query(
        sql: String,
        read: (ResultSet) -> T,
    ): T = createStatement().use { it.executeQuery(sql).use(read) }
}
