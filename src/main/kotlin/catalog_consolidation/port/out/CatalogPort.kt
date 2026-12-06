package catalog_consolidation.port.out

import catalog_consolidation.domain.product.CatalogProduct
import catalog_consolidation.domain.product.Destination

interface CatalogPort {
    fun snapshot(): List<CatalogProduct>
    fun confirm(destination: Destination, sellerName: String): WriteResult
}

sealed interface WriteResult {
    data class Committed(val productId: Long, val productCreated: Boolean, val linkCreated: Boolean) : WriteResult
    data object RolledBack : WriteResult
    data object Unconfirmed : WriteResult
}

class CatalogUnavailable(cause: Throwable) : RuntimeException("Catálogo indisponível.", cause)
