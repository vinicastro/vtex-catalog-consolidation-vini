package catalog_consolidation.adapter.http

import catalog_consolidation.adapter.metrics.ImportMetrics
import catalog_consolidation.domain.consolidation.ImportBatch
import catalog_consolidation.domain.consolidation.ImportOutcomeReason
import catalog_consolidation.port.`in`.ImportCatalog
import catalog_consolidation.port.out.CatalogUnavailable
import catalog_consolidation.port.out.ImportSaturated
import jakarta.servlet.http.HttpServletRequest
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.CacheControl
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.util.UUID
import java.util.concurrent.Semaphore

@RestController
class ImportController(
    private val importReader: ImportJsonReader,
    private val importCatalog: ImportCatalog,
    private val metrics: ImportMetrics,
    @Value("\${catalog.import.max-admitted:4}") maxAdmitted: Int,
) {
    private val admissionPermits = Semaphore(maxAdmitted.also { require(it > 0) })

    @PostMapping("/imports", consumes = [MediaType.APPLICATION_JSON_VALUE], produces = [MediaType.APPLICATION_JSON_VALUE])
    fun importBatch(
        request: HttpServletRequest,
        @RequestParam(required = false) view: String? = null,
    ): ResponseEntity<ImportResponse> {
        val importId = UUID.randomUUID()
        val started = System.nanoTime()
        if (!admissionPermits.tryAcquire()) {
            recordTelemetrySafely { metrics.rejectedByCapacity() }
            recordTelemetrySafely { metrics.request(importId, HttpStatus.SERVICE_UNAVAILABLE.value(), System.nanoTime() - started) }
            throw ImportHttpFailure(HttpStatus.SERVICE_UNAVAILABLE, importId, ImportOutcomeReason.IMPORT_SATURATED)
        }
        var status = HttpStatus.INTERNAL_SERVER_ERROR
        try {
            recordTelemetrySafely { metrics.admitted(1) }
            recordTelemetrySafely { metrics.started(importId) }
            val validatedRecords = readValidatedRecords(request, importId)
            recordTelemetrySafely { metrics.received(validatedRecords.size) }
            val importResult = consolidate(ImportBatch(importId, validatedRecords))
            val inputRecordsByIndex = validatedRecords.associateBy { it.recordIndex }
            recordTelemetrySafely { metrics.completed(importResult, System.nanoTime() - started, inputRecordsByIndex) }
            val response =
                ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
                    importResult.toResponse(
                        inputRecordsByIndex,
                        view == "summary",
                    ),
                )
            status = HttpStatus.OK
            return response
        } catch (failure: ImportHttpFailure) {
            status = failure.status
            throw failure
        } finally {
            admissionPermits.release()
            recordTelemetrySafely { metrics.admitted(-1) }
            recordTelemetrySafely { metrics.request(importId, status.value(), System.nanoTime() - started) }
        }
    }

    private fun recordTelemetrySafely(record: () -> Unit) {
        try {
            record()
        } catch (_: RuntimeException) {
        }
    }

    private fun readValidatedRecords(
        request: HttpServletRequest,
        importId: UUID,
    ) = try {
        importReader.read(request.inputStream)
    } catch (_: org.apache.catalina.connector.ClientAbortException) {
        throw ImportHttpFailure(HttpStatus.REQUEST_TIMEOUT, importId, ImportOutcomeReason.BODY_TIMEOUT)
    } catch (_: java.net.SocketTimeoutException) {
        throw ImportHttpFailure(HttpStatus.REQUEST_TIMEOUT, importId, ImportOutcomeReason.BODY_TIMEOUT)
    } catch (_: ImportBodyTooLarge) {
        throw ImportHttpFailure(HttpStatus.CONTENT_TOO_LARGE, importId, ImportOutcomeReason.PAYLOAD_TOO_LARGE)
    }
        ?: throw ImportHttpFailure(HttpStatus.BAD_REQUEST, importId, ImportOutcomeReason.MALFORMED_BATCH)

    private fun consolidate(importBatch: ImportBatch) =
        try {
            importCatalog.importBatch(importBatch)
        } catch (_: ImportSaturated) {
            recordTelemetrySafely { metrics.rejectedByCapacity() }
            throw ImportHttpFailure(HttpStatus.SERVICE_UNAVAILABLE, importBatch.importId, ImportOutcomeReason.IMPORT_SATURATED)
        } catch (_: CatalogUnavailable) {
            throw ImportHttpFailure(HttpStatus.SERVICE_UNAVAILABLE, importBatch.importId, ImportOutcomeReason.CATALOG_UNAVAILABLE)
        }
}
