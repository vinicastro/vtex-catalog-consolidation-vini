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

internal fun String.comparisonText(): String =
    accents.replace(Normalizer.normalize(trim().lowercase(), Normalizer.Form.NFD), "").replace(spaces, " ")

internal fun String.descriptionKey(): String {
    val text = comparisonText()
    val measured = inches.replace(text) { it.groupValues[1] + " in" }
    return aliases.entries
        .fold(measured) { current, (alias, canonical) ->
            current.replace(Regex("(?<![\\p{L}\\d])" + Regex.escape(alias) + "(?![\\p{L}\\d])"), canonical)
        }.replace(Regex("""(\d)\s*(gb|tb|in)\b"""), "$1 $2")
        .replace(spaces, " ")
}
