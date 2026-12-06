package catalog_consolidation.port.out

interface ImportTelemetry {
    fun committed(write: WriteResult.Committed)

    fun retry()

    fun writerWait(nanos: Long)
}
