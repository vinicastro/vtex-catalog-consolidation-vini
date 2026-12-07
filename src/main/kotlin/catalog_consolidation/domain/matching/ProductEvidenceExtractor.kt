package catalog_consolidation.domain.matching

import catalog_consolidation.domain.product.Product

private val measurement = Regex("""(?<![\w.,])(\d+(?:[.,]\d+)?)\s*(gb|tb|in|feet|ft|kg|mg|mah|w|l)\b""")

internal fun String.withoutMeasurementUnits() = measurement.replace(this) { it.groupValues[1] }

private val token = Regex("""[\p{L}\d]+(?:[-./][\p{L}\d]+)*""")
private val qualifierWords = setOf("pro", "plus", "ultra", "max", "mini", "base")
private val genericWords =
    setOf(
        "smartphone",
        "camera",
        "laptop",
        "monitor",
        "tablet",
        "headphones",
        "modelo",
        "acessorio",
        "eletronico",
        "product",
        "produto",
        "descricao",
        "generica",
        "with",
        "com",
        "para",
        "wireless",
        "sem",
        "fio",
        "smart",
        "gaming",
        "portable",
        "cordless",
        "electric",
    )

internal fun extractIdentityEvidence(
    product: Product,
    facts: ApprovedIdentityFacts,
): ProductIdentityEvidence {
    val name = product.name.normalizeProductDescription()
    val measuresByUnit =
        measurement
            .findAll(name)
            .groupBy({ it.groupValues[2] }, { it.groupValues[1] })
            .mapValues { (_, values) -> values.toSet() }
    val words = token.findAll(measurement.replace(name, " ")).map { it.value }.toList()
    val variantQualifiers = words.filter { it in qualifierWords }.toSet()
    val familyTokens = words.filter { it !in qualifierWords }
    val identifyingWords = familyTokens.filter { it !in genericWords && it != product.brand?.normalizeForComparison() }
    val approved = product in facts.completeBaseDesignations
    val modelEvidence = identifyingWords.any { word -> word.any(Char::isDigit) && word != "5g" }
    val compoundDesignation = identifyingWords.size >= 2
    val brandCorroborated =
        product.brand?.normalizeForComparison()?.let { brand ->
            brand in name && identifyingWords.isNotEmpty()
        } == true
    val hasQualifiedDesignation = variantQualifiers.isNotEmpty() && identifyingWords.isNotEmpty()
    val hasCorroboratingEvidence = modelEvidence || brandCorroborated || hasQualifiedDesignation
    val isDirectDescription = "com" !in words && "para" !in words
    val hasDescriptiveEvidence = hasCorroboratingEvidence || compoundDesignation
    return ProductIdentityEvidence(
        product = product,
        name = name,
        brand = product.brand?.normalizeForComparison(),
        familyTokens = familyTokens,
        variantQualifiers = variantQualifiers,
        measuresByUnit = measuresByUnit,
        hasSpecificDescription = approved || (hasDescriptiveEvidence && isDirectDescription),
        hasApprovedBaseDesignation = approved,
        hasCreationEvidence = approved || hasCorroboratingEvidence,
    )
}
