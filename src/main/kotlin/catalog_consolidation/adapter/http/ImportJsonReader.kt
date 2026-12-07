package catalog_consolidation.adapter.http

import catalog_consolidation.domain.consolidation.ImportOutcomeReason
import catalog_consolidation.domain.consolidation.ImportRecord
import tools.jackson.core.JacksonException
import tools.jackson.core.ObjectReadContext
import tools.jackson.databind.DeserializationFeature
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.io.InputStream

class ImportJsonReader(
    mapper: ObjectMapper,
    private val maxBytes: Int,
    private val parserFactory: tools.jackson.core.TokenStreamFactory,
) {
    init {
        require(maxBytes in 1 until Int.MAX_VALUE)
    }

    private val reader = mapper.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
    private val fields = listOf("Name", "SellerName", "Id", "Brand", "Category")

    fun read(input: InputStream): List<ImportRecord>? {
        val bytes = input.readLimitedPayload()
        val root =
            try {
                parserFactory.createParser(ObjectReadContext.empty(), bytes).use { reader.readTree(it) }
            } catch (failure: JacksonException) {
                return null
            }
        return root?.takeIf { it.isArray }?.mapIndexed(::validateRecord)
    }

    private fun InputStream.readLimitedPayload(): ByteArray {
        val payload = readNBytes(maxBytes + 1)
        if (payload.size > maxBytes) throw ImportBodyTooLarge()
        return payload
    }

    private fun validateRecord(
        index: Int,
        node: JsonNode,
    ): ImportRecord {
        fun text(field: String) = node[field]?.takeIf { it.isString }?.stringValue()?.takeUnless(String::isBlank)

        fun invalid(
            reason: ImportOutcomeReason,
            field: String? = null,
        ) = ImportRecord.Invalid(index, reason, field, text("Name")?.safeImportLabel(), text("Id")?.safeImportLabel())

        if (!node.isObject || fields.mapNotNull(node::get).any { !it.isNull && !it.isString }) {
            return invalid(ImportOutcomeReason.INVALID_TYPE)
        }
        val suspiciousField = fields.firstOrNull { text(it)?.hasSuspiciousContent() == true }
        if (suspiciousField != null) return invalid(ImportOutcomeReason.SUSPICIOUS_CONTENT, suspiciousField)
        val name = text("Name") ?: return invalid(ImportOutcomeReason.REQUIRED_FIELD)
        val seller = text("SellerName") ?: return invalid(ImportOutcomeReason.REQUIRED_FIELD)
        val brand = text("Brand")
        if (brand != null && brand.none(Char::isLetterOrDigit)) return invalid(ImportOutcomeReason.INVALID_BRAND)
        val validatedEntry = ImportEntryDto(name, seller, text("Id"), brand, text("Category"))
        return validatedEntry.toOffer(index)
    }
}
