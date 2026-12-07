package catalog_consolidation.domain.matching

internal class ProductMatchContext(
    val offerEvidence: ProductIdentityEvidence,
    private val incomingOfferEvidence: Collection<ProductIdentityEvidence>,
    val catalogProductEvidence: List<CatalogProductEvidence>,
    val sameDescriptionCandidates: List<CatalogProductEvidence>,
) {
    val hasDescriptionForEvaluation: Boolean
        get() = offerEvidence.hasSpecificDescription || sameDescriptionCandidates.any { offerEvidence.confirmsExact(it.evidence) }

    val uncertainRelatedOffers by lazy {
        incomingOfferEvidence.filter(offerEvidence::leavesIdentityUncertainWith)
    }

    val equivalentOffers by lazy {
        incomingOfferEvidence.filter { offerEvidence.compare(it) == ProductIdentityRelation.SAME }
    }

    val hasInconsistentEquivalentOffers by lazy {
        equivalentOffers.any { equivalentOffer ->
            equivalentOffers.any { otherEquivalentOffer -> equivalentOffer.compare(otherEquivalentOffer) != ProductIdentityRelation.SAME }
        }
    }

    val canConfirmExistingProduct: Boolean
        get() = hasDescriptionForEvaluation && uncertainRelatedOffers.isEmpty() && !hasInconsistentEquivalentOffers

    val evaluatedCatalogCandidates by lazy {
        val comparedCandidates = recoverCandidates(offerEvidence, catalogProductEvidence)
        val equivalentCandidates = comparedCandidates.filter { it.relation == ProductIdentityRelation.SAME }
        CatalogCandidateEvaluation(
            equivalentCandidate = equivalentCandidates.singleOrNull(),
            hasAmbiguity = equivalentCandidates.size > 1 || comparedCandidates.any { it.relation == ProductIdentityRelation.POSSIBLE },
        )
    }
}

internal data class CatalogCandidateEvaluation(
    val equivalentCandidate: ComparedCandidate?,
    val hasAmbiguity: Boolean,
)

private fun ProductIdentityEvidence.leavesIdentityUncertainWith(otherOffer: ProductIdentityEvidence): Boolean {
    val compatibleBrand = brand == null || otherOffer.brand == null || brand == otherOffer.brand
    val explicitVariantOverGenericBase =
        familyTokens == otherOffer.familyTokens && variantQualifiers.isNotEmpty() &&
            otherOffer.variantQualifiers.isEmpty() && !otherOffer.hasApprovedBaseDesignation
    val explicitMeasureOverMissingMeasure =
        measuresByUnit.isNotEmpty() && otherOffer.measuresByUnit.isEmpty() &&
            (familyTokens == otherOffer.familyTokens || name.withoutMeasurementUnits() == otherOffer.name) &&
            variantQualifiers == otherOffer.variantQualifiers
    val incompleteRelatedOffer = compatibleBrand && (explicitVariantOverGenericBase || explicitMeasureOverMissingMeasure)
    return !incompleteRelatedOffer && compare(otherOffer) == ProductIdentityRelation.POSSIBLE
}
