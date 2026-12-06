package catalog_consolidation.domain.matching

internal enum class Relation { SAME, DISTINCT, POSSIBLE }

private fun ProductIdentityEvidence.brandConflict(other: ProductIdentityEvidence) =
    brand != null && other.brand != null && brand != other.brand

internal fun ProductIdentityEvidence.confirmsExact(other: ProductIdentityEvidence): Boolean =
    name == other.name && specific && other.specific && !brandConflict(other)

internal fun ProductIdentityEvidence.confirmsByEvidence(other: ProductIdentityEvidence): Boolean {
    val sharedBrand = brand?.takeIf { it == other.brand } ?: return false
    val model = modelTokens.singleOrNull() ?: return false
    if (!specific || !other.specific || qualifiers != other.qualifiers || measures != other.measures) return false
    // Só a ordem local entre marca declarada e modelo muda. O restante conserva a posição e a pontuação.
    val brandThenModel = "$sharedBrand $model"
    val modelThenBrand = "$model $sharedBrand"
    val words = Regex("(?<!\\S)" + Regex.escape(brandThenModel) + "(?!\\S)")
    return words.replace(name) { modelThenBrand } == other.name ||
        words.replace(other.name) { modelThenBrand } == name
}

private fun ProductIdentityEvidence.measureConflict(other: ProductIdentityEvidence) =
    measures.keys.intersect(other.measures.keys).any { unit ->
        fun quantities(evidence: ProductIdentityEvidence) =
            evidence.measures
                .getValue(unit)
                .map { it.replace(',', '.').toBigDecimal().stripTrailingZeros() }
                .toSet()
        val left = quantities(this).singleOrNull()
        val right = quantities(other).singleOrNull()
        left != null && right != null && left != right
    }

internal fun ProductIdentityEvidence.compare(other: ProductIdentityEvidence): Relation {
    val accessoryWords = setOf("capa", "case", "cover")
    val accessory = family.any { it in accessoryWords }
    val otherAccessory = other.family.any { it in accessoryWords }
    if (accessory != otherAccessory && specific && other.specific) return Relation.DISTINCT
    if (name == other.name) {
        return if (confirmsExact(other)) Relation.SAME else Relation.POSSIBLE
    }
    if (confirmsByEvidence(other)) return Relation.SAME
    if (family == other.family) {
        if (brandConflict(other)) return Relation.POSSIBLE
        if (measureConflict(other)) return Relation.DISTINCT
        if (qualifiers != other.qualifiers) {
            val contradictoryQualifiers =
                qualifiers.isNotEmpty() && other.qualifiers.isNotEmpty() &&
                    qualifiers.intersect(other.qualifiers).isEmpty()
            if (contradictoryQualifiers || (approvedBase && qualifiers.isEmpty()) ||
                (other.approvedBase && other.qualifiers.isEmpty())
            ) {
                return Relation.DISTINCT
            }
        }
        return Relation.POSSIBLE
    }
    if (sharesIdentityIndication(other)) return Relation.POSSIBLE
    return Relation.DISTINCT
}
