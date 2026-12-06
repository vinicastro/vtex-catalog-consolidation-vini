package catalog_consolidation.adapter.database

import catalog_consolidation.domain.product.CatalogProduct
import catalog_consolidation.domain.product.Destination
import catalog_consolidation.domain.product.Product
import catalog_consolidation.domain.seller.toSellerKey
import catalog_consolidation.port.out.CatalogPort
import catalog_consolidation.port.out.CatalogUnavailable
import catalog_consolidation.port.out.WriteResult
import org.springframework.dao.DataAccessException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DataSourceTransactionManager
import org.springframework.transaction.TransactionException
import org.springframework.transaction.support.TransactionTemplate
import java.sql.SQLException
import javax.sql.DataSource

class SqliteCatalog(dataSource: DataSource) : CatalogPort {
    private val jdbc = JdbcTemplate(dataSource)
    private val transaction = TransactionTemplate(DataSourceTransactionManager(dataSource))

    override fun snapshot(): List<CatalogProduct> = try {
        jdbc.query("SELECT Id, Name, Brand, Category FROM Product") { row, _ ->
            CatalogProduct(row.getLong("Id"), Product(row.getString("Name"), row.getString("Brand"), row.getString("Category")))
        }
    } catch (failure: DataAccessException) {
        throw CatalogUnavailable(failure)
    } catch (failure: java.io.IOException) {
        throw CatalogUnavailable(failure)
    }

    override fun confirm(destination: Destination, sellerName: String): WriteResult = try {
        requireNotNull(transaction.execute {
            val productId = when (destination) {
                is Destination.Existing -> destination.productId
                is Destination.New -> insertProduct(destination.representative)
            }
            val inserted = jdbc.update(
                """INSERT INTO SellerProduct(ProductId, SellerName, SellerKey) VALUES (?, ?, ?)
                    ON CONFLICT(ProductId, SellerKey) DO NOTHING""",
                productId, sellerName, sellerName.toSellerKey()
            )
            WriteResult.Committed(productId, destination is Destination.New, inserted == 1)
        })
    } catch (failure: DataAccessException) {
        // Uma falha do comando chega aqui após o rollback pelo TransactionTemplate.
        if (generateSequence<Throwable>(failure) { it.cause }.filterIsInstance<SQLException>()
                .any { (it.errorCode and 0xff) == 5 }) WriteResult.TransientRollback else WriteResult.RolledBack
    } catch (_: TransactionException) {
        WriteResult.Unconfirmed
    }

    private fun insertProduct(product: Product): Long = requireNotNull(
        jdbc.queryForObject(
            "INSERT INTO Product(Name, Brand, Category) VALUES (?, ?, ?) RETURNING Id",
            Long::class.java, product.name, product.brand, product.category
        )
    )
}
