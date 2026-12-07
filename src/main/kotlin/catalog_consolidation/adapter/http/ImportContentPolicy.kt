package catalog_consolidation.adapter.http

// Marcadores de instrução combinados. Pontuação comercial isolada é permitida.
private val suspiciousContentPattern = Regex(""";\s*\p{L}[\p{L}\s]+;|;\s*(?:--|/\*)|[\p{Cc}&&[^\r\n\t]]""")

internal fun String.hasSuspiciousContent(): Boolean = suspiciousContentPattern.containsMatchIn(this)
