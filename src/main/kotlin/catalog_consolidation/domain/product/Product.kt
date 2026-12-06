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

sealed interface Destination {
    data class Existing(
        val productId: Long,
    ) : Destination

    data class New(
        val representative: Product,
    ) : Destination
}
