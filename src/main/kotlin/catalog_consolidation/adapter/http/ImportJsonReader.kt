package catalog_consolidation.adapter.http

import catalog_consolidation.domain.consolidation.ImportReason
import catalog_consolidation.domain.consolidation.ImportRecord
import tools.jackson.core.JacksonException
import tools.jackson.core.ObjectReadContext
import tools.jackson.databind.DeserializationFeature
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.io.InputStream

class ImportJsonReader(
    mapper: ObjectMapper,
    private val maxBytes: Int = 1_048_576,
    maxDepth: Int = 32,
) {
    init {
        require(maxBytes in 1 until Int.MAX_VALUE && maxDepth > 0)
    }

    private val reader = mapper.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
    private val parserFactory =
        mapper
            .tokenStreamFactory()
            .rebuild()
            .streamReadConstraints(
                tools.jackson.core.StreamReadConstraints
                    .builder()
                    .maxNestingDepth(maxDepth)
                    .build(),
            ).build()
    private val fields = listOf("Name", "SellerName", "Id", "Brand", "Category")

    fun read(input: InputStream): List<ImportRecord>? {
        val bytes = input.readNBytes(maxBytes + 1)
        if (bytes.size > maxBytes) throw ImportBodyTooLarge()
        val root =
            try {
                parserFactory.createParser(ObjectReadContext.empty(), bytes).use { reader.readTree(it) }
            } catch (failure: JacksonException) {
                return null
            }
        return root?.takeIf { it.isArray }?.mapIndexed(::record)
    }

    private fun record(
        index: Int,
        node: JsonNode,
    ): ImportRecord {
        fun text(field: String) = node[field]?.stringValue()?.takeUnless(String::isBlank)

        fun invalid(reason: ImportReason) = ImportRecord.Invalid(index, reason)

        if (!node.isObject || fields.mapNotNull(node::get).any { !it.isNull && !it.isString }) {
            return invalid(ImportReason.INVALID_TYPE)
        }
        val suspiciousField = fields.firstOrNull { text(it)?.hasSuspiciousContent() == true }
        if (suspiciousField != null) return ImportRecord.Invalid(index, ImportReason.SUSPICIOUS_CONTENT, suspiciousField)
        val name = text("Name") ?: return invalid(ImportReason.REQUIRED_FIELD)
        val seller = text("SellerName") ?: return invalid(ImportReason.REQUIRED_FIELD)
        val brand = text("Brand")
        if (brand != null && brand.none(Char::isLetterOrDigit)) return invalid(ImportReason.INVALID_BRAND)
        return ImportEntryDto(name, seller, text("Id"), brand, text("Category")).toOffer(index)
    }
}
