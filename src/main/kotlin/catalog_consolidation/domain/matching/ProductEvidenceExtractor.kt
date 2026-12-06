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
    val name = product.name.descriptionKey()
    val measures =
        measurement
            .findAll(name)
            .groupBy({ it.groupValues[2] }, { it.groupValues[1] })
            .mapValues { (_, values) -> values.toSet() }
    val words = token.findAll(measurement.replace(name, " ")).map { it.value }.toList()
    val qualifiers = words.filter { it in qualifierWords }.toSet()
    val family = words.filter { it !in qualifierWords }
    val identifyingWords = family.filter { it !in genericWords && it != product.brand?.comparisonText() }
    val approved = product in facts.completeBaseDesignations
    val modelEvidence = identifyingWords.any { word -> word.any(Char::isDigit) && word != "5g" }
    val compoundDesignation = identifyingWords.size >= 2
    val brandCorroborated =
        product.brand?.comparisonText()?.let { brand ->
            brand in name && identifyingWords.isNotEmpty()
        } == true
    val supportsCreation =
        approved || modelEvidence || brandCorroborated ||
            (qualifiers.isNotEmpty() && identifyingWords.isNotEmpty())
    val specific =
        approved || (
            (
                modelEvidence || compoundDesignation || brandCorroborated ||
                    (qualifiers.isNotEmpty() && identifyingWords.isNotEmpty())
            ) &&
                "com" !in words && "para" !in words
        )
    return ProductIdentityEvidence(
        product,
        name,
        product.brand?.comparisonText(),
        family,
        qualifiers,
        measures,
        specific,
        approved,
        supportsCreation,
    )
}
