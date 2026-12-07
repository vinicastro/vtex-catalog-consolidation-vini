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
    val familyTokens: List<String>,
    val variantQualifiers: Set<String>,
    val measuresByUnit: Map<String, Set<String>>,
    val hasSpecificDescription: Boolean,
    val hasApprovedBaseDesignation: Boolean,
    val hasCreationEvidence: Boolean,
) {
    val compactFamilyDesignation = familyTokens.joinToString("").filter(Char::isLetterOrDigit)
    val category = product.category?.normalizeForComparison()
    val commercialModelTokens =
        familyTokens
            .filter { word ->
                word.any(Char::isDigit) && word.any(Char::isLetter) && !dimensions.matches(word)
            }.toSet()
}
