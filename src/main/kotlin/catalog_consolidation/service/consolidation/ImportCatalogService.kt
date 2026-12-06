package catalog_consolidation.service.consolidation

import catalog_consolidation.domain.consolidation.ImportBatch
import catalog_consolidation.domain.consolidation.ImportReason
import catalog_consolidation.domain.consolidation.ImportRecord
import catalog_consolidation.domain.consolidation.ImportResult
import catalog_consolidation.domain.consolidation.ImportStatus
import catalog_consolidation.domain.consolidation.RecordResult
import catalog_consolidation.domain.matching.ApprovedIdentityFacts
import catalog_consolidation.domain.matching.IdentityDecision
import catalog_consolidation.domain.matching.decideIdentities
import catalog_consolidation.domain.product.Destination
import catalog_consolidation.port.`in`.ImportCatalog
import catalog_consolidation.port.out.CatalogPort
import catalog_consolidation.port.out.ImportSaturated
import catalog_consolidation.port.out.ImportTelemetry
import catalog_consolidation.port.out.WriteResult
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock

class ImportCatalogService(
    private val catalog: CatalogPort,
    private val identityFacts: ApprovedIdentityFacts = ApprovedIdentityFacts(),
    private val telemetry: ImportTelemetry? = null,
    private val writerWaitMs: Long = 1500,
    private val retryCount: Int = 1,
    private val retryWindowMs: Long = 3500,
    private val processingMs: Long = 15000,
) : ImportCatalog {
    private val writer = ReentrantLock()

    init {
        require(writerWaitMs >= 0 && retryCount >= 0 && retryWindowMs >= 0 && processingMs > 0)
    }

    override fun importBatch(batch: ImportBatch): ImportResult {
        val started = System.nanoTime()
        val acquired =
            try {
                writer.tryLock(writerWaitMs, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                throw ImportSaturated()
            }
        if (!acquired) {
            observe { it.writerWait(System.nanoTime() - started) }
            throw ImportSaturated()
        }
        return try {
            observe { it.writerWait(System.nanoTime() - started) }
            process(batch, System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(processingMs))
        } finally {
            writer.unlock()
        }
    }

    private inline fun observe(action: (ImportTelemetry) -> Unit) {
        try {
            telemetry?.let(action)
        } catch (_: RuntimeException) {
            // A telemetria é auxiliar ao resultado da gravação.
        }
    }

    private fun confirmWithRetry(
        destination: Destination,
        sellerName: String,
        deadline: Long,
    ): WriteResult {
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
            if (System.nanoTime() >= deadline || TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started) >= retryWindowMs) return result
            observe { it.retry() }
        }
        return catalog.confirm(destination, sellerName)
    }

    private fun process(
        batch: ImportBatch,
        deadline: Long,
    ): ImportResult {
        val incomingOffers = batch.records.filterIsInstance<ImportRecord.Offer>()
        val identityDecisions =
            if (incomingOffers.isEmpty()) {
                emptyMap()
            } else {
                decideIdentities(
                    incomingOffers,
                    catalog.snapshot(),
                    identityFacts,
                )
            }
        val created = mutableMapOf<Destination.New, Destination.Existing>()
        var writesAvailable = true

        fun confirm(
            offer: ImportRecord.Offer,
            plannedDestination: Destination,
        ): RecordResult {
            val destination =
                when (plannedDestination) {
                    is Destination.New -> created[plannedDestination] ?: plannedDestination
                    is Destination.Existing -> plannedDestination
                }
            val failure = RecordResult(offer.recordIndex, ImportStatus.PROCESSING_ERROR, ImportReason.PERSISTENCE_FAILURE)
            if (!writesAvailable) return failure.copy(reason = ImportReason.PROCESSING_INTERRUPTED)
            if (System.nanoTime() >= deadline) return failure.copy(reason = ImportReason.PROCESSING_DEADLINE)
            return when (val write = confirmWithRetry(destination, offer.sellerName, deadline)) {
                is WriteResult.Committed -> {
                    if (write.productCreated && plannedDestination is Destination.New) {
                        created[plannedDestination] = Destination.Existing(write.productId)
                    }
                    observe { it.committed(write) }
                    RecordResult(offer.recordIndex, if (write.productCreated) ImportStatus.NEW else ImportStatus.MATCH)
                }

                WriteResult.TransientRollback, WriteResult.RolledBack -> {
                    failure
                }

                WriteResult.NotStarted -> {
                    failure.copy(reason = ImportReason.TRANSACTION_UNAVAILABLE)
                }

                WriteResult.Unconfirmed -> {
                    writesAvailable = false
                    failure.copy(reason = ImportReason.COMMIT_UNCONFIRMED)
                }
            }
        }

        val results =
            batch.records.map { record ->
                when (record) {
                    is ImportRecord.Invalid -> {
                        RecordResult(record.recordIndex, ImportStatus.INVALID, record.reason, record.field)
                    }

                    is ImportRecord.Offer -> {
                        when (val decision = identityDecisions.getValue(record.recordIndex)) {
                            is IdentityDecision.Uncertain -> {
                                RecordResult(
                                    record.recordIndex,
                                    ImportStatus.INCONCLUSIVO,
                                    decision.reason,
                                    decision.missingAttribute,
                                )
                            }

                            is IdentityDecision.Confirmed -> {
                                confirm(record, decision.destination)
                            }
                        }
                    }
                }
            }
        return ImportResult(batch.importId, results)
    }
}
