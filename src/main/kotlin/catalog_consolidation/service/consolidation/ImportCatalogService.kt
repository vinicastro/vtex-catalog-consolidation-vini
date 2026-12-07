
package catalog_consolidation.service.consolidation

import catalog_consolidation.domain.consolidation.ImportBatch
import catalog_consolidation.domain.consolidation.ImportOutcomeReason
import catalog_consolidation.domain.consolidation.ImportRecord
import catalog_consolidation.domain.consolidation.ImportRecordStatus
import catalog_consolidation.domain.consolidation.ImportResult
import catalog_consolidation.domain.consolidation.RecordResult
import catalog_consolidation.domain.matching.ApprovedIdentityFacts
import catalog_consolidation.domain.matching.IdentityDecision
import catalog_consolidation.domain.matching.decideIdentities
import catalog_consolidation.domain.product.OfferProductResolution
import catalog_consolidation.port.`in`.ImportCatalog
import catalog_consolidation.port.out.CatalogPort
import catalog_consolidation.port.out.ImportSaturated
import catalog_consolidation.port.out.ImportTelemetry
import catalog_consolidation.port.out.WriteResult
import org.slf4j.LoggerFactory
import java.util.UUID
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
    private val logger = LoggerFactory.getLogger(javaClass)

    init {
        require(writerWaitMs >= 0 && retryCount >= 0 && retryWindowMs >= 0 && processingMs > 0)
    }

    private class ImportPersistenceState(
        val deadline: Long,
    ) {
        val productsCreatedDuringImport = mutableMapOf<OfferProductResolution.NewProduct, OfferProductResolution.ExistingProduct>()
        var canContinuePersisting = true
    }

    override fun importBatch(importBatch: ImportBatch): ImportResult {
        val operationStartedAtNanos = System.nanoTime()
        event(importBatch.importId, "started", count = importBatch.records.size)
        val lockWaitStartedAtNanos = System.nanoTime()
        acquireWriter(importBatch.importId, lockWaitStartedAtNanos)
        try {
            recordTelemetrySafely { telemetry?.writerWait(System.nanoTime() - lockWaitStartedAtNanos) }
            event(importBatch.importId, "lock_acquired", startedAt = lockWaitStartedAtNanos)
            val persistenceDeadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(processingMs)
            val incomingOffers = importBatch.records.filterIsInstance<ImportRecord.Offer>()
            val identityDecisions = evaluateOffers(importBatch.importId, incomingOffers)
            val persistenceState = ImportPersistenceState(persistenceDeadline)
            val recordResults =
                importBatch.records.map { record ->
                    consolidateRecord(importBatch.importId, record, identityDecisions, persistenceState)
                }
            return ImportResult(importBatch.importId, recordResults)
        } finally {
            writer.unlock()
            event(importBatch.importId, "finished", startedAt = operationStartedAtNanos)
        }
    }

    private fun acquireWriter(
        importId: UUID,
        waitStartedAtNanos: Long,
    ) {
        val catalogWriterLockAcquired =
            try {
                writer.tryLock(writerWaitMs, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                event(importId, "lock_interrupted", startedAt = waitStartedAtNanos)
                throw ImportSaturated()
            }
        if (!catalogWriterLockAcquired) {
            recordTelemetrySafely { telemetry?.writerWait(System.nanoTime() - waitStartedAtNanos) }
            event(importId, "lock_rejected", startedAt = waitStartedAtNanos)
            throw ImportSaturated()
        }
    }

    private fun evaluateOffers(
        importId: UUID,
        incomingOffers: List<ImportRecord.Offer>,
    ): Map<Int, IdentityDecision> {
        if (incomingOffers.isEmpty()) return emptyMap()
        val loadingStartedAtNanos = System.nanoTime()
        val catalogProducts = catalog.snapshot()
        event(importId, "catalog_loaded", count = catalogProducts.size, startedAt = loadingStartedAtNanos)
        val evaluationStartedAtNanos = System.nanoTime()
        val identityDecisions = decideIdentities(incomingOffers, catalogProducts, identityFacts)
        event(importId, "identity_evaluated", count = identityDecisions.size, startedAt = evaluationStartedAtNanos)
        return identityDecisions
    }

    private fun consolidateRecord(
        importId: UUID,
        record: ImportRecord,
        identityDecisions: Map<Int, IdentityDecision>,
        persistenceState: ImportPersistenceState,
    ): RecordResult =
        when (record) {
            is ImportRecord.Invalid -> {
                RecordResult(record.recordIndex, ImportRecordStatus.INVALID, record.reason, record.field)
            }

            is ImportRecord.Offer -> {
                when (val decision = identityDecisions.getValue(record.recordIndex)) {
                    is IdentityDecision.Uncertain -> {
                        RecordResult(record.recordIndex, ImportRecordStatus.INCONCLUSIVO, decision.reason, decision.missingAttribute)
                    }

                    is IdentityDecision.Confirmed -> {
                        persistResolution(importId, record, decision.productResolution, persistenceState)
                    }
                }
            }
        }

    private fun persistResolution(
        importId: UUID,
        offer: ImportRecord.Offer,
        plannedResolution: OfferProductResolution,
        persistenceState: ImportPersistenceState,
    ): RecordResult {
        val persistenceFailureResult =
            RecordResult(offer.recordIndex, ImportRecordStatus.PROCESSING_ERROR, ImportOutcomeReason.PERSISTENCE_FAILURE)
        if (!persistenceState.canContinuePersisting) {
            return persistenceFailureResult.copy(reason = ImportOutcomeReason.PROCESSING_INTERRUPTED)
        }
        if (System.nanoTime() >= persistenceState.deadline) {
            event(importId, "processing_deadline", recordIndex = offer.recordIndex)
            return persistenceFailureResult.copy(reason = ImportOutcomeReason.PROCESSING_DEADLINE)
        }
        val resolutionToPersist =
            when (plannedResolution) {
                is OfferProductResolution.NewProduct -> persistenceState.productsCreatedDuringImport[plannedResolution] ?: plannedResolution
                is OfferProductResolution.ExistingProduct -> plannedResolution
            }
        val writeResult = persistWithRetry(importId, offer, resolutionToPersist, persistenceState.deadline)
        if (writeResult is WriteResult.Committed) {
            if (writeResult.productCreated && plannedResolution is OfferProductResolution.NewProduct) {
                persistenceState.productsCreatedDuringImport[plannedResolution] =
                    OfferProductResolution.ExistingProduct(writeResult.productId)
            }
            recordTelemetrySafely { telemetry?.committed(writeResult) }
            return RecordResult(
                offer.recordIndex,
                if (writeResult.productCreated) ImportRecordStatus.NEW else ImportRecordStatus.MATCH,
                committedProductId = writeResult.productId,
                productCreated = writeResult.productCreated,
                sellerLinkCreated = writeResult.linkCreated,
            )
        }
        val failureReason =
            when (writeResult) {
                WriteResult.NotStarted -> {
                    ImportOutcomeReason.TRANSACTION_UNAVAILABLE
                }

                WriteResult.Unconfirmed -> {
                    persistenceState.canContinuePersisting = false
                    ImportOutcomeReason.COMMIT_UNCONFIRMED
                }

                else -> {
                    ImportOutcomeReason.PERSISTENCE_FAILURE
                }
            }
        event(importId, "persistence_failed", recordIndex = offer.recordIndex, reason = failureReason)
        return persistenceFailureResult.copy(reason = failureReason)
    }

    private fun persistWithRetry(
        importId: UUID,
        offer: ImportRecord.Offer,
        productResolution: OfferProductResolution,
        deadline: Long,
    ): WriteResult {
        val firstAttemptStartedAtNanos = System.nanoTime()
        repeat(retryCount) { retryIndex ->
            val writeResult = catalog.confirm(productResolution, offer.sellerName)
            if (writeResult != WriteResult.TransientRollback) return writeResult
            if (TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - firstAttemptStartedAtNanos) + 25 >= retryWindowMs) return writeResult
            try {
                Thread.sleep(25)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return writeResult
            }
            val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - firstAttemptStartedAtNanos)
            if (System.nanoTime() >= deadline || elapsedMs >= retryWindowMs) return writeResult
            recordTelemetrySafely { telemetry?.retry() }
            event(importId, "persistence_retry", recordIndex = offer.recordIndex, count = retryIndex + 1)
        }
        return catalog.confirm(productResolution, offer.sellerName)
    }

    private fun event(
        importId: UUID,
        phase: String,
        recordIndex: Int? = null,
        count: Int? = null,
        startedAt: Long? = null,
        reason: ImportOutcomeReason? = null,
    ) = recordTelemetrySafely {
        val log = if (reason != null) logger.atWarn() else logger.atInfo()
        log.addKeyValue("importId", importId).addKeyValue("phase", phase)
        recordIndex?.let { log.addKeyValue("recordIndex", it) }
        count?.let { log.addKeyValue("count", it) }
        startedAt?.let { log.addKeyValue("durationMs", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - it)) }
        reason?.let { log.addKeyValue("reason", it.name) }
        log.log("import.consolidation")
    }

    private fun recordTelemetrySafely(record: () -> Unit) {
        try {
            record()
        } catch (_: RuntimeException) {
            // O diagnóstico também é opcional quando o backend de logs falha.
            runCatching { logger.warn("import.telemetry_unavailable") }
        }
    }
}
