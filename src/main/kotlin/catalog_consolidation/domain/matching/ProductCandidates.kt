package catalog_consolidation.domain.matching

internal fun ProductIdentityEvidence.sharesIdentityIndication(other: ProductIdentityEvidence): Boolean {
    val containedFamily =
        family.isNotEmpty() && other.family.isNotEmpty() &&
            (family.containsAll(other.family) || other.family.containsAll(family))
    val fragmentedDesignation =
        compactFamily.isNotEmpty() && other.compactFamily.isNotEmpty() &&
            (compactFamily.contains(other.compactFamily) || other.compactFamily.contains(compactFamily))
    val corroboratedModel =
        modelTokens.any { it in other.modelTokens } &&
            ((brand != null && brand == other.brand) || (category != null && category == other.category))
    return containedFamily || fragmentedDesignation || corroboratedModel || hasSingleWordTypo(other) || hasTransposedModel(other)
}

// Uma edição em uma palavra lexical, cercada pelos mesmos termos, só recupera um candidato.
private fun ProductIdentityEvidence.hasSingleWordTypo(other: ProductIdentityEvidence): Boolean {
    if (family.size < 2 || family.size != other.family.size) return false
    val differences = family.zip(other.family).filter { (a, b) -> a != b }
    val (left, right) = differences.singleOrNull() ?: return false
    if (minOf(left.length, right.length) < 4 || !left.all(Char::isLetter) || !right.all(Char::isLetter)) return false
    if (left.length == right.length) {
        val changed = left.indices.filter { left[it] != right[it] }
        return changed.size == 1 || (
            changed.size == 2 && changed[1] == changed[0] + 1 &&
                left[changed[0]] == right[changed[1]] && left[changed[1]] == right[changed[0]]
        )
    }
    val (shorter, longer) = if (left.length < right.length) left to right else right to left
    return longer.length == shorter.length + 1 &&
        longer.indices.any { index ->
            longer.removeRange(index, index + 1) == shorter
        }
}

private fun ProductIdentityEvidence.hasTransposedModel(other: ProductIdentityEvidence): Boolean {
    if (brand == null || brand != other.brand) return false
    val left = modelTokens.singleOrNull() ?: return false
    val right = other.modelTokens.singleOrNull() ?: return false
    if (left.length != right.length || family.filterNot { it == left } != other.family.filterNot { it == right }) return false
    val differences = left.indices.filter { left[it] != right[it] }
    if (differences.size != 2) return false
    val (first, second) = differences
    return second == first + 1 && left[first] == right[second] && left[second] == right[first]
}

private fun ProductIdentityEvidence.relevantTo(other: ProductIdentityEvidence) = name == other.name || sharesIdentityIndication(other)

// A verificação da via exata para assim que encontra uma alternativa plausível.
internal fun ProductIdentityEvidence.couldChallengeExact(other: ProductIdentityEvidence): Boolean =
    relevantTo(other) && compare(other) != Relation.DISTINCT

internal data class CatalogProductEvidence(
    val productId: Long,
    val evidence: ProductIdentityEvidence,
)

internal data class ComparedCandidate(
    val productId: Long,
    val relation: Relation,
)

internal fun recoverCandidates(
    evidence: ProductIdentityEvidence,
    catalog: List<CatalogProductEvidence>,
): List<ComparedCandidate> =
    catalog.mapNotNull { (id, candidate) ->
        if (evidence.relevantTo(candidate)) {
            evidence.compare(candidate).takeUnless { it == Relation.DISTINCT }?.let { ComparedCandidate(id, it) }
        } else {
            null
        }
    }
