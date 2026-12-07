package catalog_consolidation.port.out

import catalog_consolidation.domain.product.CatalogProduct
import catalog_consolidation.domain.product.OfferProductResolution

interface CatalogPort {
    fun snapshot(): List<CatalogProduct>

    fun confirm(
        productResolution: OfferProductResolution,
        sellerName: String,
    ): WriteResult
}

sealed interface WriteResult {
    data class Committed(
        val productId: Long,
        val productCreated: Boolean,
        val linkCreated: Boolean,
    ) : WriteResult

    data object TransientRollback : WriteResult

    data object RolledBack : WriteResult

    data object NotStarted : WriteResult

    data object Unconfirmed : WriteResult
}

class ImportSaturated : RuntimeException("Escritor ocupado.")

class CatalogUnavailable(
    cause: Throwable,
) : RuntimeException("Catálogo indisponível.", cause)
