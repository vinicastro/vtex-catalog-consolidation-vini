package catalog_consolidation.adapter.http

import catalog_consolidation.domain.consolidation.ImportReason
import catalog_consolidation.domain.consolidation.ImportStatus
import com.fasterxml.jackson.annotation.JsonInclude
import java.util.UUID

data class ImportResponse(val importId: UUID, val results: List<ItemResponse>)
@JsonInclude(JsonInclude.Include.NON_NULL)
data class ItemResponse(val recordIndex: Int, val status: ImportStatus, val reason: ReasonResponse?)
data class ReasonResponse(val code: String, val message: String)
data class BatchError(val importId: UUID, val reason: ReasonResponse)

internal fun ImportReason.toResponse() = ReasonResponse(name, messageForOrigin)

