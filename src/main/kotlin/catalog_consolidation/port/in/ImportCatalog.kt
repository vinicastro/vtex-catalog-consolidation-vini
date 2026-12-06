package catalog_consolidation.port.`in`

import catalog_consolidation.domain.consolidation.ImportBatch
import catalog_consolidation.domain.consolidation.ImportResult

fun interface ImportCatalog {
    fun importBatch(batch: ImportBatch): ImportResult
}
