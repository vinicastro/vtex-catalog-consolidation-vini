package catalog_consolidation.domain.matching

internal enum class ProductIdentityRelation { SAME, DISTINCT, POSSIBLE }

private fun ProductIdentityEvidence.brandConflict(other: ProductIdentityEvidence) =
    brand != null && other.brand != null && brand != other.brand

internal fun ProductIdentityEvidence.confirmsExact(other: ProductIdentityEvidence): Boolean =
    name == other.name && !brandConflict(other) &&
        ((hasSpecificDescription && other.hasSpecificDescription) || confirmsExplicitMeasuredProduct(other))

private fun ProductIdentityEvidence.confirmsExplicitMeasuredProduct(other: ProductIdentityEvidence): Boolean {
    val declaredBrand = brand?.takeIf { it == other.brand } ?: return false
    if (measuresByUnit.isEmpty() || measuresByUnit.values.any { it.size != 1 }) return false
    val descriptionWithoutBrand = Regex("(?<!\\p{L})" + Regex.escape(declaredBrand) + "(?!\\p{L})").replace(name, " ")
    val brandAppearsInDescription = descriptionWithoutBrand != name
    val productTypePresent =
        familyTokens.any { token ->
            token.any(Char::isLetter) && token !in declaredBrand.split(' ') && token !in measurementDescriptionModifiers
        }
    return brandAppearsInDescription && productTypePresent
}

private val measurementDescriptionModifiers =
    setOf("portable", "portatil", "wireless", "sem", "fio", "smart", "gaming", "com", "para", "with")

internal fun ProductIdentityEvidence.confirmsByEvidence(other: ProductIdentityEvidence): Boolean {
    val sharedBrand = brand?.takeIf { it == other.brand } ?: return false
    val model = commercialModelTokens.singleOrNull() ?: return false
    val hasCompatibleVariantEvidence = variantQualifiers == other.variantQualifiers && measuresByUnit == other.measuresByUnit
    if (!hasSpecificDescription || !other.hasSpecificDescription || !hasCompatibleVariantEvidence) return false
    // Só a ordem local entre marca declarada e modelo muda. O restante conserva a posição e a pontuação.
    val brandThenModel = "$sharedBrand $model"
    val modelThenBrand = "$model $sharedBrand"
    val words = Regex("(?<!\\S)" + Regex.escape(brandThenModel) + "(?!\\S)")
    return words.replace(name) { modelThenBrand } == other.name ||
        words.replace(other.name) { modelThenBrand } == name
}

private fun ProductIdentityEvidence.measureConflict(other: ProductIdentityEvidence) =
    measuresByUnit.keys.intersect(other.measuresByUnit.keys).any { unit ->
        fun quantities(evidence: ProductIdentityEvidence) =
            evidence.measuresByUnit
                .getValue(unit)
                .map { it.replace(',', '.').toBigDecimal().stripTrailingZeros() }
                .toSet()
        val left = quantities(this).singleOrNull()
        val right = quantities(other).singleOrNull()
        left != null && right != null && left != right
    }

internal fun ProductIdentityEvidence.compare(other: ProductIdentityEvidence): ProductIdentityRelation {
    val accessoryWords = setOf("capa", "case", "cover")
    val accessory = familyTokens.any { it in accessoryWords }
    val otherAccessory = other.familyTokens.any { it in accessoryWords }
    if (accessory != otherAccessory && hasSpecificDescription && other.hasSpecificDescription) return ProductIdentityRelation.DISTINCT
    if (name == other.name) {
        return if (confirmsExact(other)) ProductIdentityRelation.SAME else ProductIdentityRelation.POSSIBLE
    }
    if (confirmsByEvidence(other)) return ProductIdentityRelation.SAME
    if (familyTokens == other.familyTokens) {
        if (brandConflict(other)) return ProductIdentityRelation.POSSIBLE
        if (measureConflict(other)) return ProductIdentityRelation.DISTINCT
        if (variantQualifiers != other.variantQualifiers) {
            val contradictoryQualifiers =
                variantQualifiers.isNotEmpty() && other.variantQualifiers.isNotEmpty() &&
                    variantQualifiers.intersect(other.variantQualifiers).isEmpty()
            if (contradictoryQualifiers || (hasApprovedBaseDesignation && variantQualifiers.isEmpty()) ||
                (other.hasApprovedBaseDesignation && other.variantQualifiers.isEmpty())
            ) {
                return ProductIdentityRelation.DISTINCT
            }
        }
        return ProductIdentityRelation.POSSIBLE
    }
    if (sharesIdentityIndication(other)) return ProductIdentityRelation.POSSIBLE
    return ProductIdentityRelation.DISTINCT
}
