package catalog_consolidation.domain.seller

fun String.toSellerKey(): String {
    require(isNotBlank()) { "O nome do vendedor deve estar preenchido." }
    return trim(' ').lowercase()
}
