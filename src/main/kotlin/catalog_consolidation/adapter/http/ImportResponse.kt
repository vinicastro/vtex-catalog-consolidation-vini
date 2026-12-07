package catalog_consolidation.adapter.http

import catalog_consolidation.domain.consolidation.ImportOutcomeReason
import catalog_consolidation.domain.consolidation.ImportRecord
import catalog_consolidation.domain.consolidation.ImportRecordStatus
import catalog_consolidation.domain.consolidation.ImportResult
import com.fasterxml.jackson.annotation.JsonInclude
import java.util.UUID

@JsonInclude(JsonInclude.Include.NON_NULL)
data class ImportResponse(
    val importId: UUID,
    val summary: ImportSummary,
    val results: List<ItemResponse>? = null,
    val issues: List<ItemResponse>? = null,
)

@JsonInclude(JsonInclude.Include.NON_NULL)
data class ItemResponse(
    val recordIndex: Int,
    val status: ImportRecordStatus,
    val reason: ReasonResponse?,
    val productName: String? = null,
    val sourceId: String? = null,
)

@JsonInclude(JsonInclude.Include.NON_NULL)
data class ReasonResponse(
    val code: String,
    val message: String,
    val field: String? = null,
)

data class BatchError(
    val importId: UUID,
    val reason: ReasonResponse,
)

internal fun ImportOutcomeReason.toResponse(field: String? = null) = ReasonResponse(name, messageForOrigin, field)

data class ImportSummary(
    val totalRecords: Int,
    val matched: Int,
    val new: Int,
    val inconclusive: Int,
    val invalid: Int,
    val processingErrors: Int,
    val productsCreated: Int,
    val sellerLinksCreated: Int,
    val sellerLinksReused: Int,
)

internal fun ImportResult.summary(): ImportSummary {
    val totals = records.groupingBy { it.status }.eachCount()
    return ImportSummary(
        totalRecords = records.size,
        matched = totals[ImportRecordStatus.MATCH] ?: 0,
        new = totals[ImportRecordStatus.NEW] ?: 0,
        inconclusive = totals[ImportRecordStatus.INCONCLUSIVO] ?: 0,
        invalid = totals[ImportRecordStatus.INVALID] ?: 0,
        processingErrors = totals[ImportRecordStatus.PROCESSING_ERROR] ?: 0,
        productsCreated = records.count { it.productCreated },
        sellerLinksCreated = records.count { it.sellerLinkCreated },
        sellerLinksReused = records.count { it.committedProductId != null && !it.sellerLinkCreated },
    )
}

internal fun String.safeImportLabel(): String? = takeIf { !it.hasSuspiciousContent() && none(Char::isISOControl) }?.take(160)

internal fun ImportRecord.safeProductName(): String? =
    when (this) {
        is ImportRecord.Offer -> product.name.safeImportLabel()
        is ImportRecord.Invalid -> productName
    }

internal fun ImportRecord.safeSourceId(): String? =
    when (this) {
        is ImportRecord.Offer -> sourceId?.safeImportLabel()
        is ImportRecord.Invalid -> sourceId
    }

internal fun ImportResult.toResponse(
    inputRecordsByIndex: Map<Int, ImportRecord>,
    summaryOnly: Boolean,
): ImportResponse {
    val visibleRecords = if (summaryOnly) records.filter { it.reason != null } else records
    val items =
        visibleRecords.map { record ->
            val inputRecord = inputRecordsByIndex[record.recordIndex]?.takeIf { record.reason != null }
            ItemResponse(
                record.recordIndex,
                record.status,
                record.reason?.toResponse(record.field),
                inputRecord?.safeProductName(),
                inputRecord?.safeSourceId(),
            )
        }
    return if (summaryOnly) ImportResponse(importId, summary(), issues = items) else ImportResponse(importId, summary(), results = items)
}
