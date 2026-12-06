package catalog_consolidation.adapter.http

import catalog_consolidation.domain.consolidation.ImportRecord
import catalog_consolidation.domain.consolidation.ImportReason
import catalog_consolidation.domain.product.Product
import tools.jackson.core.JacksonException
import tools.jackson.databind.DeserializationFeature
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.io.InputStream

class ImportJsonReader(mapper: ObjectMapper) {
    private val reader = mapper.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
    private val fields = listOf("Name", "SellerName", "Id", "Brand", "Category")
    private val brandName = Regex("""[\p{L}\p{N}][\p{L}\p{M}\p{N} '&’.,+/®™()\-]*""")

    fun read(input: InputStream): List<ImportRecord>? {
        val root = try {
            reader.readTree(input)
        } catch (failure: JacksonException) {
            return null
        }
        return root?.takeIf { it.isArray }?.mapIndexed(::record)
    }

    private fun record(index: Int, node: JsonNode): ImportRecord {
        fun text(field: String) = node[field]?.stringValue()?.takeUnless(String::isBlank)
        fun invalid(reason: ImportReason) = ImportRecord.Invalid(index, reason)

        if (!node.isObject || fields.mapNotNull(node::get).any { !it.isNull && !it.isString }) {
            return invalid(ImportReason.INVALID_TYPE)
        }
        val name = text("Name") ?: return invalid(ImportReason.REQUIRED_FIELD)
        val seller = text("SellerName") ?: return invalid(ImportReason.REQUIRED_FIELD)
        val brand = text("Brand")
        if (brand != null && !brandName.matches(brand.trim())) return invalid(ImportReason.INVALID_BRAND)
        return ImportEntryDto(name, seller, text("Id"), brand, text("Category")).toOffer(index)
    }
}
