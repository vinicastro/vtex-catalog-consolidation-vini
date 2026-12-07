package catalog_consolidation.domain.consolidation

import catalog_consolidation.domain.product.Product
import java.util.UUID

data class ImportBatch(
    val importId: UUID,
    val records: List<ImportRecord>,
)

sealed interface ImportRecord {
    val recordIndex: Int

    data class Offer(
        override val recordIndex: Int,
        val sourceId: String?,
        val sellerName: String,
        val product: Product,
    ) : ImportRecord

    data class Invalid(
        override val recordIndex: Int,
        val reason: ImportOutcomeReason,
        val field: String? = null,
        val productName: String? = null,
        val sourceId: String? = null,
    ) : ImportRecord
}
