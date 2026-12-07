package catalog_consolidation.domain.product

data class Product(
    val name: String,
    val brand: String?,
    val category: String?,
)

data class CatalogProduct(
    val id: Long,
    val product: Product,
)

sealed interface OfferProductResolution {
    data class ExistingProduct(
        val productId: Long,
    ) : OfferProductResolution

    data class NewProduct(
        val representativeProduct: Product,
    ) : OfferProductResolution
}
