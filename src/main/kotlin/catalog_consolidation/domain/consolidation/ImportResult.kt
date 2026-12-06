package catalog_consolidation.domain.consolidation

import java.util.UUID

data class RecordResult(
    val recordIndex: Int,
    val status: ImportStatus,
    val reason: ImportReason? = null,
    val field: String? = null,
)

data class ImportResult(
    val importId: UUID,
    val records: List<RecordResult>,
)
