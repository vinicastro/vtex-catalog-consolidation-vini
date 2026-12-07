package catalog_consolidation.adapter.http

import catalog_consolidation.domain.consolidation.ImportOutcomeReason
import org.springframework.http.CacheControl
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import java.util.UUID

internal class ImportBodyTooLarge : RuntimeException()

internal class ImportHttpFailure(
    val status: HttpStatus,
    val importId: UUID,
    val reason: ImportOutcomeReason,
) : RuntimeException(reason.name)

@RestControllerAdvice
class ImportHttpErrors {
    @ExceptionHandler(ImportHttpFailure::class)
    internal fun handleImportFailure(failure: ImportHttpFailure): ResponseEntity<BatchError> =
        ResponseEntity
            .status(failure.status)
            .cacheControl(CacheControl.noStore())
            .body(BatchError(failure.importId, failure.reason.toResponse()))
}
