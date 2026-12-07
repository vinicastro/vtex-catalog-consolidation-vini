package catalog_consolidation.adapter.database

import catalog_consolidation.domain.product.CatalogProduct
import catalog_consolidation.domain.product.OfferProductResolution
import catalog_consolidation.domain.product.Product
import catalog_consolidation.domain.seller.toSellerKey
import catalog_consolidation.port.out.CatalogPort
import catalog_consolidation.port.out.CatalogUnavailable
import catalog_consolidation.port.out.WriteResult
import org.springframework.dao.DataAccessException
import org.springframework.jdbc.core.JdbcTemplate
import java.io.IOException
import java.sql.Connection
import java.sql.SQLException
import javax.sql.DataSource

class SqliteCatalog(
    private val dataSource: DataSource,
) : CatalogPort {
    private val jdbc = JdbcTemplate(dataSource)

    override fun snapshot(): List<CatalogProduct> =
        try {
            jdbc.query("SELECT Id, Name, Brand, Category FROM Product") { row, _ ->
                CatalogProduct(row.getLong("Id"), Product(row.getString("Name"), row.getString("Brand"), row.getString("Category")))
            }
        } catch (failure: DataAccessException) {
            throw CatalogUnavailable(failure)
        } catch (failure: IOException) {
            throw CatalogUnavailable(failure)
        }

    override fun confirm(
        productResolution: OfferProductResolution,
        sellerName: String,
    ): WriteResult {
        val connection =
            try {
                dataSource.connection
            } catch (_: SQLException) {
                return WriteResult.NotStarted
            } catch (_: IOException) {
                return WriteResult.NotStarted
            }
        try {
            try {
                connection.autoCommit = false
            } catch (_: SQLException) {
                return WriteResult.NotStarted
            }
            val written =
                try {
                    writeProductAndLink(connection, productResolution, sellerName)
                } catch (failure: SQLException) {
                    if (runCatching { connection.rollback() }.isFailure) return WriteResult.Unconfirmed
                    return if ((failure.errorCode and 0xff) == 5) WriteResult.TransientRollback else WriteResult.RolledBack
                }
            return try {
                connection.commit()
                written
            } catch (_: SQLException) {
                runCatching { connection.rollback() }
                WriteResult.Unconfirmed
            }
        } finally {
            // A conexão é dedicada. Restaurar autoCommit no Xerial pode executar outro COMMIT.
            runCatching { connection.close() }
        }
    }

    private fun writeProductAndLink(
        connection: Connection,
        productResolution: OfferProductResolution,
        sellerName: String,
    ): WriteResult.Committed {
        val productId =
            when (productResolution) {
                is OfferProductResolution.ExistingProduct -> productResolution.productId
                is OfferProductResolution.NewProduct -> insertProduct(connection, productResolution.representativeProduct)
            }
        val inserted =
            connection
                .prepareStatement(
                    """INSERT INTO SellerProduct(ProductId, SellerName, SellerKey) VALUES (?, ?, ?)
                ON CONFLICT(ProductId, SellerKey) DO NOTHING""",
                ).use { statement ->
                    statement.setLong(1, productId)
                    statement.setString(2, sellerName)
                    statement.setString(3, sellerName.toSellerKey())
                    statement.executeUpdate()
                }
        return WriteResult.Committed(productId, productResolution is OfferProductResolution.NewProduct, inserted == 1)
    }

    private fun insertProduct(
        connection: Connection,
        product: Product,
    ): Long =
        connection.prepareStatement("INSERT INTO Product(Name, Brand, Category) VALUES (?, ?, ?) RETURNING Id").use { statement ->
            statement.setString(1, product.name)
            statement.setString(2, product.brand)
            statement.setString(3, product.category)
            statement.executeQuery().use { rows ->
                if (!rows.next()) throw SQLException("O SQLite não retornou o ID do produto.")
                rows.getLong(1)
            }
        }
}
