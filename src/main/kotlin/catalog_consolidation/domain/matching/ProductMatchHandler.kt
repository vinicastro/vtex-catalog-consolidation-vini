package catalog_consolidation.domain.matching

internal fun interface ProductMatchHandler {
    // null encaminha para o próximo handler. Uma decisão inconclusiva encerra a cadeia.
    fun resolve(context: ProductMatchContext): ProductMatchResolution?
}

internal enum class MatchStage { EXACT, EVIDENCE }

internal data class ProductMatchResolution(
    val decision: IdentityDecision,
    val matchStage: MatchStage? = null,
)

internal fun resolveWithHandlers(
    context: ProductMatchContext,
    handlers: List<ProductMatchHandler>,
): ProductMatchResolution =
    handlers.firstNotNullOfOrNull { it.resolve(context) }
        ?: error("A cadeia de matching deve terminar com uma decisão de identidade")
