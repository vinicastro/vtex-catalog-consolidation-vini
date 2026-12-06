package catalog_consolidation.domain.consolidation

enum class ImportReason(val messageForOrigin: String) {
    REQUIRED_FIELD("Preencha Name e SellerName."),
    INVALID_TYPE("Verifique a estrutura do registro e os tipos dos campos."),
    INVALID_BRAND("Informe um nome comercial válido para Brand."),
    GENERIC_DESCRIPTION("Informe o tipo e a designação comercial do modelo."),
    AMBIGUOUS_VARIANT("Complemente os dados que distinguem o modelo ou a variante."),
    PERSISTENCE_FAILURE("O processamento do registro não foi confirmado."),
    CATALOG_UNAVAILABLE("O catálogo está indisponível."),
    MALFORMED_BATCH("Envie um único array JSON válido.")
}

