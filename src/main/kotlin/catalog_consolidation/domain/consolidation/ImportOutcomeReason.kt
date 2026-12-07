package catalog_consolidation.domain.consolidation

enum class ImportOutcomeReason(
    val messageForOrigin: String,
) {
    REQUIRED_FIELD("Preencha Name e SellerName."),
    INVALID_TYPE("Verifique a estrutura do registro e os tipos dos campos."),
    SUSPICIOUS_CONTENT("Revise o conteúdo do campo indicado."),
    IMPORT_SATURATED("A capacidade de importação está ocupada."),
    PAYLOAD_TOO_LARGE("O lote excede o limite de bytes."),
    INVALID_BRAND("Informe um nome comercial válido para Brand."),
    GENERIC_DESCRIPTION("Informe o tipo e a designação comercial do modelo."),
    AMBIGUOUS_VARIANT("Complemente os dados que distinguem o modelo ou a variante."),
    PERSISTENCE_FAILURE("O processamento do registro não foi confirmado."),
    TRANSACTION_UNAVAILABLE("Não foi possível iniciar a transação."),
    COMMIT_UNCONFIRMED("O resultado da gravação é indeterminado. Reenvie para reavaliar o catálogo."),
    PROCESSING_INTERRUPTED("A gravação foi interrompida antes de processar este registro."),
    PROCESSING_DEADLINE("O prazo de processamento foi atingido."),
    BODY_TIMEOUT("O prazo de inatividade durante o envio foi atingido."),
    CATALOG_UNAVAILABLE("O catálogo está indisponível."),
    MALFORMED_BATCH("Envie um único array JSON válido."),
}
