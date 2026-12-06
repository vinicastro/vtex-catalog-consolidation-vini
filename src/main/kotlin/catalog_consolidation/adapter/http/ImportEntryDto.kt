package catalog_consolidation.adapter.http

import catalog_consolidation.domain.consolidation.ImportRecord
import catalog_consolidation.domain.product.Product

internal data class ImportEntryDto(
    val name: String,
    val sellerName: String,
    val id: String?,
    val brand: String?,
    val category: String?
)

internal fun ImportEntryDto.toOffer(recordIndex: Int) =
    ImportRecord.Offer(recordIndex, id, sellerName, Product(name, brand, category))
