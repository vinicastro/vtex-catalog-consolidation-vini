package catalog_consolidation.adapter.http

import catalog_consolidation.domain.consolidation.ImportBatch
import catalog_consolidation.domain.consolidation.ImportReason
import catalog_consolidation.domain.consolidation.ImportStatus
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
class ImportController(private val reader: ImportJsonReader, private val catalog: ImportCatalog) {
    @PostMapping("/imports", consumes = [MediaType.APPLICATION_JSON_VALUE], produces = [MediaType.APPLICATION_JSON_VALUE])
    fun importBatch(request: HttpServletRequest): ResponseEntity<ImportResponse> {
        val importId = UUID.randomUUID()
        val records = reader.read(request.inputStream)
            ?: throw ImportHttpFailure(HttpStatus.BAD_REQUEST, importId, ImportReason.MALFORMED_BATCH)
        val result = try {
            catalog.importBatch(ImportBatch(importId, records))
        } catch (failure: CatalogUnavailable) {
            throw ImportHttpFailure(HttpStatus.SERVICE_UNAVAILABLE, importId, ImportReason.CATALOG_UNAVAILABLE)
        }
        val items = result.records.map { ItemResponse(it.recordIndex, it.status, it.reason?.toResponse()) }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ImportResponse(result.importId, items))
    }

}
