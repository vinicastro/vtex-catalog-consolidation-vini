package catalog_consolidation.service.consolidation

import catalog_consolidation.domain.consolidation.ImportBatch
import catalog_consolidation.domain.consolidation.ImportRecord
import catalog_consolidation.domain.consolidation.ImportResult
import catalog_consolidation.domain.consolidation.ImportReason
import catalog_consolidation.domain.consolidation.RecordResult
import catalog_consolidation.domain.consolidation.ImportStatus
import catalog_consolidation.domain.matching.IdentityDecision
import catalog_consolidation.domain.matching.decideIdentities
import catalog_consolidation.domain.matching.ApprovedIdentityFacts
import catalog_consolidation.domain.product.Destination
import catalog_consolidation.port.`in`.ImportCatalog
import catalog_consolidation.port.out.CatalogPort
import catalog_consolidation.port.out.WriteResult
import java.util.concurrent.locks.ReentrantLock
import catalog_consolidation.port.out.ImportTelemetry
import catalog_consolidation.port.out.ImportSaturated
import java.util.concurrent.TimeUnit

class ImportCatalogService(
    private val catalog: CatalogPort,
    private val identityFacts: ApprovedIdentityFacts = ApprovedIdentityFacts(),
    private val telemetry: ImportTelemetry? = null,
    private val writerWaitMs: Long = 1500,
    private val retryCount: Int = 1,
    private val retryWindowMs: Long = 3500
) : ImportCatalog {
    private val writer = ReentrantLock()

    init { require(writerWaitMs >= 0 && retryCount >= 0 && retryWindowMs >= 0) }

    override fun importBatch(batch: ImportBatch): ImportResult {
        val started = System.nanoTime()
        val acquired = try {
            writer.tryLock(writerWaitMs, TimeUnit.MILLISECONDS)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            throw ImportSaturated()
        } finally {
            telemetry?.writerWait(System.nanoTime() - started)
        }
        if (!acquired) throw ImportSaturated()
        return try {
            process(batch)
        } finally {
            writer.unlock()
        }
    }

    private fun confirmWithRetry(destination: Destination, sellerName: String): WriteResult {
        val started = System.nanoTime()
        repeat(retryCount) {
            val result = catalog.confirm(destination, sellerName)
            if (result != WriteResult.TransientRollback) return result
            if (TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started) + 25 >= retryWindowMs) return result
            try {
                Thread.sleep(25)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return result
            }
            telemetry?.retry()
        }
        return catalog.confirm(destination, sellerName)
    }

    private fun process(batch: ImportBatch): ImportResult {
        val offers = batch.records.filterIsInstance<ImportRecord.Offer>()
        val decisions = if (offers.isEmpty()) emptyMap() else decideIdentities(offers, catalog.snapshot(), identityFacts)
        val created = mutableMapOf<Destination.New, Destination.Existing>()
        var writesAvailable = true

        fun confirm(offer: ImportRecord.Offer, target: Destination): RecordResult {
            val destination = if (target is Destination.New) created[target] ?: target else target
            val failure = RecordResult(offer.recordIndex, ImportStatus.PROCESSING_ERROR, ImportReason.PERSISTENCE_FAILURE)
            if (!writesAvailable) return failure
            return when (val write = confirmWithRetry(destination, offer.sellerName)) {
                is WriteResult.Committed -> {
                    telemetry?.committed(write)
                    if (write.productCreated && target is Destination.New) created[target] = Destination.Existing(write.productId)
                    RecordResult(offer.recordIndex, if (write.productCreated) ImportStatus.NEW else ImportStatus.MATCH)
                }
                WriteResult.TransientRollback, WriteResult.RolledBack -> failure
                WriteResult.Unconfirmed -> {
                    writesAvailable = false
                    failure
                }
            }
        }

        val results = batch.records.map { record ->
            when (record) {
                is ImportRecord.Invalid -> RecordResult(record.recordIndex, ImportStatus.INVALID, record.reason, record.field)
                is ImportRecord.Offer -> when (val decision = decisions.getValue(record.recordIndex)) {
                    is IdentityDecision.Uncertain -> RecordResult(record.recordIndex, ImportStatus.INCONCLUSIVO, decision.reason)
                    is IdentityDecision.Confirmed -> confirm(record, decision.destination)
                }
            }
        }
        return ImportResult(batch.importId, results)
    }
}
