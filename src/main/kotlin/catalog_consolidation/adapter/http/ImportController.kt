package catalog_consolidation.adapter.http

import catalog_consolidation.domain.consolidation.ImportBatch
import catalog_consolidation.domain.consolidation.ImportReason
import catalog_consolidation.adapter.metrics.ImportMetrics
import catalog_consolidation.port.out.ImportSaturated
import org.springframework.beans.factory.annotation.Value
import java.util.concurrent.Semaphore
import catalog_consolidation.port.`in`.ImportCatalog
import catalog_consolidation.port.out.CatalogUnavailable
import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.CacheControl
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
class ImportController(
    private val reader: ImportJsonReader,
    private val catalog: ImportCatalog,
    private val metrics: ImportMetrics,
    @Value("\${catalog.import.max-admitted:4}") maxAdmitted: Int
) {
    private val permits = Semaphore(maxAdmitted.also { require(it > 0) })
    @PostMapping("/imports", consumes = [MediaType.APPLICATION_JSON_VALUE], produces = [MediaType.APPLICATION_JSON_VALUE])
    fun importBatch(request: HttpServletRequest): ResponseEntity<ImportResponse> {
        val importId = UUID.randomUUID()
        val started = System.nanoTime()
        if (!permits.tryAcquire()) {
            metrics.rejectedByCapacity()
            metrics.request(importId, 503, System.nanoTime() - started)
            throw ImportHttpFailure(HttpStatus.SERVICE_UNAVAILABLE, importId, ImportReason.IMPORT_SATURATED)
        }
        metrics.admitted(1)
        var status = 500
        try {
            val result = process(request, importId)
            status = 200
            return result
        } catch (failure: ImportHttpFailure) {
            status = failure.status.value()
            throw failure
        } finally {
            metrics.admitted(-1)
            permits.release()
            metrics.request(importId, status, System.nanoTime() - started)
        }
    }

    private fun process(request: HttpServletRequest, importId: UUID): ResponseEntity<ImportResponse> {
        val records = try {
            reader.read(request.inputStream)
        } catch (_: ImportBodyTooLarge) {
            throw ImportHttpFailure(HttpStatus.valueOf(413), importId, ImportReason.PAYLOAD_TOO_LARGE)
        }
            ?: throw ImportHttpFailure(HttpStatus.BAD_REQUEST, importId, ImportReason.MALFORMED_BATCH)
        metrics.received(records.size)
        val result = try {
            catalog.importBatch(ImportBatch(importId, records))
        } catch (_: ImportSaturated) {
            metrics.rejectedByCapacity()
            throw ImportHttpFailure(HttpStatus.SERVICE_UNAVAILABLE, importId, ImportReason.IMPORT_SATURATED)
        } catch (failure: CatalogUnavailable) {
            throw ImportHttpFailure(HttpStatus.SERVICE_UNAVAILABLE, importId, ImportReason.CATALOG_UNAVAILABLE)
        }
        metrics.completed(result)
        val items = result.records.map { ItemResponse(it.recordIndex, it.status, it.reason?.toResponse(it.field)) }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ImportResponse(result.importId, items))
    }

}
