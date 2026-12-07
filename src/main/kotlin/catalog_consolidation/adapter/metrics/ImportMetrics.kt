package catalog_consolidation.adapter.metrics

import catalog_consolidation.adapter.http.safeProductName
import catalog_consolidation.adapter.http.safeSourceId
import catalog_consolidation.adapter.http.summary
import catalog_consolidation.domain.consolidation.ImportRecord
import catalog_consolidation.domain.consolidation.ImportRecordStatus
import catalog_consolidation.domain.consolidation.ImportResult
import catalog_consolidation.port.out.ImportTelemetry
import catalog_consolidation.port.out.WriteResult
import io.micrometer.core.instrument.MeterRegistry
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@Component
class ImportMetrics(
    private val registry: MeterRegistry,
) : ImportTelemetry {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val active = requireNotNull(registry.gauge("catalog.import.active", AtomicInteger()))

    fun admitted(delta: Int) {
        active.addAndGet(delta)
    }

    fun received(records: Int) = registry.counter("catalog.import.records.received").increment(records.toDouble())

    override fun retry() = registry.counter("catalog.import.retries").increment()

    override fun writerWait(nanos: Long) = registry.timer("catalog.import.writer.wait").record(nanos, TimeUnit.NANOSECONDS)

    fun rejectedByCapacity() = registry.counter("catalog.import.saturation.rejected").increment()

    fun started(importId: UUID) {
        logger.atInfo().addKeyValue("importId", importId).log("import.started")
    }

    fun request(
        id: UUID,
        status: Int,
        nanos: Long,
    ) {
        registry.timer("catalog.import.requests", "status", status.toString()).record(nanos, TimeUnit.NANOSECONDS)
        logger
            .atInfo()
            .addKeyValue("importId", id)
            .addKeyValue("httpStatus", status)
            .log("import.request")
    }

    override fun committed(write: WriteResult.Committed) {
        if (write.productCreated) registry.counter("catalog.import.products.created").increment()
        val effect = if (write.linkCreated) "created" else "reused"
        registry.counter("catalog.import.links", "effect", effect).increment()
    }

    fun completed(
        result: ImportResult,
        elapsedNanos: Long,
        inputRecordsByIndex: Map<Int, ImportRecord>,
    ) {
        val totals = result.records.groupingBy { it.status }.eachCount()
        logger
            .atInfo()
            .addKeyValue("importId", result.importId)
            .addKeyValue("durationMs", TimeUnit.NANOSECONDS.toMillis(elapsedNanos))
            .addKeyValue("received", result.records.size)
            .addKeyValue("classifications", totals.mapKeys { it.key.name })
            .addKeyValue("summary", result.summary())
            .log("import.completed")
        result.records.forEach { record ->
            registry.counter("catalog.import.records", "status", record.status.name).increment()
            val inputRecord = inputRecordsByIndex[record.recordIndex]
            val event =
                when (record.status) {
                    ImportRecordStatus.MATCH -> logger.atDebug()
                    ImportRecordStatus.NEW -> logger.atInfo()
                    ImportRecordStatus.INCONCLUSIVO, ImportRecordStatus.INVALID -> logger.atWarn()
                    ImportRecordStatus.PROCESSING_ERROR -> logger.atError()
                }
            event
                .addKeyValue("sourceId", inputRecord?.safeSourceId())
                .addKeyValue("productName", inputRecord?.safeProductName())
                .addKeyValue("productId", record.committedProductId)
                .addKeyValue("importId", result.importId)
                .addKeyValue("recordIndex", record.recordIndex)
                .addKeyValue("status", record.status.name)
                .addKeyValue("reason", record.reason?.name)
                .addKeyValue("field", record.field)
                .log("import.record")
        }
    }
}
