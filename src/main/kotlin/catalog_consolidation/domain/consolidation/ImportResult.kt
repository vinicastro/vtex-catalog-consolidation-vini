package catalog_consolidation.domain.consolidation

import java.util.UUID

data class RecordResult(
    val recordIndex: Int,
    val status: ImportRecordStatus,
    val reason: ImportOutcomeReason? = null,
    val field: String? = null,
    val committedProductId: Long? = null,
    val productCreated: Boolean = false,
    val sellerLinkCreated: Boolean = false,
)

data class ImportResult(
    val importId: UUID,
    val records: List<RecordResult>,
)
