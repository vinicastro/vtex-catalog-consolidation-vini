package catalog_consolidation.adapter.http

import catalog_consolidation.adapter.metrics.ImportMetrics
import catalog_consolidation.domain.consolidation.ImportBatch
import catalog_consolidation.domain.consolidation.ImportReason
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
import org.springframework.web.bind.annotation.RestController
import java.util.UUID
import java.util.concurrent.Semaphore

@RestController
class ImportController(
    private val reader: ImportJsonReader,
    private val catalog: ImportCatalog,
    private val metrics: ImportMetrics,
    @Value("\${catalog.import.max-admitted:4}") maxAdmitted: Int,
) {
    private val permits = Semaphore(maxAdmitted.also { require(it > 0) })

    @PostMapping("/imports", consumes = [MediaType.APPLICATION_JSON_VALUE], produces = [MediaType.APPLICATION_JSON_VALUE])
    fun importBatch(request: HttpServletRequest): ResponseEntity<ImportResponse> {
        val importId = UUID.randomUUID()
        val started = System.nanoTime()
        if (!permits.tryAcquire()) {
            observe { metrics.rejectedByCapacity() }
            observe { metrics.request(importId, HttpStatus.SERVICE_UNAVAILABLE.value(), System.nanoTime() - started) }
            throw ImportHttpFailure(HttpStatus.SERVICE_UNAVAILABLE, importId, ImportReason.IMPORT_SATURATED)
        }
        var status = HttpStatus.INTERNAL_SERVER_ERROR
        try {
            observe { metrics.admitted(1) }
            val result = process(request, importId, started)
            status = HttpStatus.OK
            return result
        } catch (failure: ImportHttpFailure) {
            status = failure.status
            throw failure
        } finally {
            permits.release()
            observe { metrics.admitted(-1) }
            observe { metrics.request(importId, status.value(), System.nanoTime() - started) }
        }
    }

    private inline fun observe(record: () -> Unit) {
        try {
            record()
        } catch (_: RuntimeException) {
            // Preserva a resposta e a liberação da admissão.
        }
    }

    private fun process(
        request: HttpServletRequest,
        importId: UUID,
        started: Long,
    ): ResponseEntity<ImportResponse> {
        val records =
            try {
                reader.read(request.inputStream)
            } catch (_: org.apache.catalina.connector.ClientAbortException) {
                throw ImportHttpFailure(HttpStatus.REQUEST_TIMEOUT, importId, ImportReason.BODY_TIMEOUT)
            } catch (_: java.net.SocketTimeoutException) {
                throw ImportHttpFailure(HttpStatus.REQUEST_TIMEOUT, importId, ImportReason.BODY_TIMEOUT)
            } catch (_: ImportBodyTooLarge) {
                throw ImportHttpFailure(HttpStatus.PAYLOAD_TOO_LARGE, importId, ImportReason.PAYLOAD_TOO_LARGE)
            }
                ?: throw ImportHttpFailure(HttpStatus.BAD_REQUEST, importId, ImportReason.MALFORMED_BATCH)
        observe { metrics.received(records.size) }
        val result =
            try {
                catalog.importBatch(ImportBatch(importId, records))
            } catch (_: ImportSaturated) {
                observe { metrics.rejectedByCapacity() }
                throw ImportHttpFailure(HttpStatus.SERVICE_UNAVAILABLE, importId, ImportReason.IMPORT_SATURATED)
            } catch (failure: CatalogUnavailable) {
                throw ImportHttpFailure(HttpStatus.SERVICE_UNAVAILABLE, importId, ImportReason.CATALOG_UNAVAILABLE)
            }
        observe { metrics.completed(result, System.nanoTime() - started) }
        val items = result.records.map { ItemResponse(it.recordIndex, it.status, it.reason?.toResponse(it.field)) }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ImportResponse(result.importId, items))
    }
}
