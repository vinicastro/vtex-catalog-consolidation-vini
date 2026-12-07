package catalog_consolidation.domain.matching

import java.text.Normalizer

private val accents = Regex("\\p{M}+")
private val spaces = Regex("\\s+")

// A unidade deve estar explícita após uma quantidade. O decimal faz parte da quantidade.
private val inches = Regex("""(\d+(?:[.,]\d+)?)\s*(?:"|”|″|''|polegadas\b|inches\b|inch\b)""")
private val aliases =
    mapOf(
        "celular" to "smartphone",
        "processador" to "processor",
        "roteador" to "router",
        "fone de ouvido" to "headphones",
        "notebook" to "laptop",
    )

internal fun String.normalizeForComparison(): String = normalizeCaseAndAccents().collapseWhitespace()

private fun String.normalizeCaseAndAccents() = accents.replace(Normalizer.normalize(trim().lowercase(), Normalizer.Form.NFD), "")

private fun String.collapseWhitespace() = replace(spaces, " ")

internal fun String.normalizeProductDescription(): String =
    normalizeForComparison()
        .normalizeExplicitInches()
        .applyApprovedAliases()
        .separateExplicitUnitFromQuantity()
        .collapseWhitespace()

private fun String.normalizeExplicitInches() = inches.replace(this) { it.groupValues[1] + " in" }

private fun String.applyApprovedAliases() =
    aliases.entries.fold(this) { description, (alias, canonical) ->
        description.replace(Regex("(?<![\\p{L}\\d])" + Regex.escape(alias) + "(?![\\p{L}\\d])"), canonical)
    }

private fun String.separateExplicitUnitFromQuantity() = replace(Regex("""(\d)\s*(gb|tb|in)\b"""), "$1 $2")
