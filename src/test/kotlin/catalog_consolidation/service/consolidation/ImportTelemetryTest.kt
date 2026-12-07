package catalog_consolidation.service.consolidation

import catalog_consolidation.domain.consolidation.ImportBatch
import catalog_consolidation.domain.consolidation.ImportRecord
import catalog_consolidation.domain.consolidation.ImportRecordStatus
import catalog_consolidation.domain.product.CatalogProduct
import catalog_consolidation.domain.product.OfferProductResolution
import catalog_consolidation.domain.product.Product
import catalog_consolidation.port.out.CatalogPort
import catalog_consolidation.port.out.ImportTelemetry
import catalog_consolidation.port.out.WriteResult
import org.junit.jupiter.api.Test
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals

class ImportTelemetryTest {
    @Test
    fun failingTelemetryPreservesCommittedResultAndReleasesWriter() {
        val product = Product("Camera Boreal Horizonte Lunar", "Boreal", null)
        val catalog =
            object : CatalogPort {
                override fun snapshot() = listOf(CatalogProduct(8, product))

                override fun confirm(
                    productResolution: OfferProductResolution,
                    sellerName: String,
                ) = WriteResult.Committed(8, productCreated = false, linkCreated = true)
            }
        val telemetry =
            object : ImportTelemetry {
                override fun committed(write: WriteResult.Committed) = error("telemetry unavailable")

                override fun writerWait(nanos: Long) = error("telemetry unavailable")

                override fun retry() = error("telemetry unavailable")
            }
        val service = ImportCatalogService(catalog, telemetry = telemetry)
        val batch = ImportBatch(UUID.randomUUID(), listOf(ImportRecord.Offer(0, null, "Loja", product)))
        assertEquals(
            ImportRecordStatus.MATCH,
            service
                .importBatch(batch)
                .records
                .single()
                .status,
        )
        val next = CompletableFuture.supplyAsync { service.importBatch(batch) }
        assertEquals(
            ImportRecordStatus.MATCH,
            next
                .get(3, TimeUnit.SECONDS)
                .records
                .single()
                .status,
        )
    }
}
