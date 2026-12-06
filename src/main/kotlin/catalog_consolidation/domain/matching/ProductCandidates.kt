package catalog_consolidation.domain.matching

internal fun ProductIdentityEvidence.sharesIdentityIndication(other: ProductIdentityEvidence): Boolean {
    val containedFamily = family.isNotEmpty() && other.family.isNotEmpty() &&
        (family.containsAll(other.family) || other.family.containsAll(family))
    val fragmentedDesignation = compactFamily.isNotEmpty() && other.compactFamily.isNotEmpty() &&
        (compactFamily.contains(other.compactFamily) || other.compactFamily.contains(compactFamily))
    val corroboratedModel = modelTokens.any { it in other.modelTokens } &&
        ((brand != null && brand == other.brand) || (category != null && category == other.category))
    return containedFamily || fragmentedDesignation || corroboratedModel
}

private fun ProductIdentityEvidence.relevantTo(other: ProductIdentityEvidence) =
    name == other.name || sharesIdentityIndication(other)

// A verificação da via exata para assim que encontra uma alternativa plausível.
internal fun ProductIdentityEvidence.couldChallengeExact(other: ProductIdentityEvidence): Boolean =
    relevantTo(other) && compare(other) != Relation.DISTINCT

internal fun recoverCandidates(
    evidence: ProductIdentityEvidence,
    catalog: List<Pair<Long, ProductIdentityEvidence>>
): List<Pair<Long, Relation>> = catalog.mapNotNull { (id, candidate) ->
    if (evidence.relevantTo(candidate)) {
        evidence.compare(candidate).takeUnless { it == Relation.DISTINCT }?.let { id to it }
    } else null
}
