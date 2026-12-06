package catalog_consolidation.domain.matching

import catalog_consolidation.domain.product.Product

private val dimensions = Regex("""\d+(?:[.,]\d+)?x\d+(?:[.,]\d+)?""")

data class ApprovedIdentityFacts(
    val completeBaseDesignations: Set<Product> = emptySet(),
)

internal data class ProductIdentityEvidence(
    val product: Product,
    val name: String,
    val brand: String?,
    val family: List<String>,
    val qualifiers: Set<String>,
    val measures: Map<String, Set<String>>,
    val specific: Boolean,
    val approvedBase: Boolean,
    val supportsCreation: Boolean,
) {
    val compactFamily = family.joinToString("").filter(Char::isLetterOrDigit)
    val category = product.category?.comparisonText()
    val modelTokens =
        family
            .filter { word ->
                word.any(Char::isDigit) && word.any(Char::isLetter) && !dimensions.matches(word)
            }.toSet()
}
