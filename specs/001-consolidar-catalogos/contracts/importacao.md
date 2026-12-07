# Contrato HTTP — importar catálogo

## Operação

`POST /imports` recebe um corpo `application/json` contendo o array de registros do arquivo. A resposta síncrona usa JSON. A integração autorizada recebe o resultado apenas na conexão que originou a importação. A versão inicial dispensa consulta posterior por importId. Em perda da resposta, reenviar é uma nova importação sobre o catálogo atual.

A fronteira externa deve autenticar o chamador, verificar a permissão de importação, proteger o transporte e impedir acesso direto à aplicação. A rota de importação é privada. Caso a borda rejeite o solicitante, não encaminha o lote nem disponibiliza identificadores ou resultados. Cabeçalhos livres enviados pelo cliente, Id e SellerName não concedem acesso. Marcar respostas `Cache-Control: no-store`; desabilitar cache compartilhado e captura de corpos na borda. A disponibilidade desses controles é uma dependência de implantação, a verificar em CA-24.

## Entrada

Cada elemento recebe recordIndex a partir de zero, inclusive um elemento estruturalmente inválido. Aplicam-se as regras de campos e nulidade de RF-12. Processar o documento JSON inteiro e verificar a raiz antes de iniciar gravações. Exigir parâmetros de limite de corpo, profundidade do JSON e admissão de importações concorrentes, alinhados entre borda e serviço. Validar limites em bytes efetivamente lidos, inclusive com tamanho inicialmente desconhecido. Os valores configuráveis estão no README. O padrão de quatro admissões simultâneas é inicial e ainda precisa ser dimensionado para o ambiente de produção.

## Retorno

A validação manual com Postman e DB Browser motivou a adição de `summary` às respostas de lotes processados. O resumo contém `totalRecords`, `matched`, `new`, `inconclusive`, `invalid`, `processingErrors`, `productsCreated`, `sellerLinksCreated` e `sellerLinksReused`. Os três últimos campos contabilizam apenas efeitos confirmados em commit.

`POST /imports?view=summary` retorna `importId`, `summary` e `issues`, em ordem de entrada, para as classificações `INCONCLUSIVO`, `INVALID` e `PROCESSING_ERROR`. A visão padrão mantém `results`. Ocorrências problemáticas podem incluir `productName` e `sourceId` fornecidos pela origem quando esses campos, avaliados individualmente, forem válidos e seguros. Cada campo é limitado a 160 caracteres. A integração continua recebendo `recordIndex` e `reason`.

| Situação | HTTP | Conteúdo mínimo |
|---|---:|---|
| Array interpretado e resultados individuais disponíveis | 200 | `importId`, `summary` e `results` com um item por posição. Na visão resumida, o retorno inclui `issues` com as ocorrências problemáticas. As listas preservam a ordem de entrada e podem ser vazias. |
| Sintaxe inválida ou raiz diferente de array | 400 | importId e motivo de arquivo; zero alterações. |
| Tipo de mídia incompatível ou corpo acima do limite | 415 ou 413 | Rejeição na admissão, antes de gravar. Erros gerados pela borda podem anteceder a atribuição de importId. |
| Inatividade durante a leitura do corpo | 408 | Motivo seguro e importId quando a conexão permite responder. Nenhuma escrita iniciada. |
| Integração sem autenticação ou sem permissão | 401 ou 403 na borda | Sem conteúdo de importação. |
| Serviço sem capacidade de admitir o lote ou banco indisponível antes da avaliação | 503 | Motivo operacional seguro. Se o serviço já atribuiu importId, incluí-lo. |

Cada item contém `recordIndex`, `status` e, quando aplicável, `reason` com código estável e mensagem segura. Os valores de status do contrato são `MATCH`, `NEW`, `INCONCLUSIVO`, `INVALID` e `PROCESSING_ERROR`. Os três últimos exigem motivo. O insucesso técnico de uma ocorrência não se transforma em produto novo nem invalida as demais. Motivos do arquivo usam o mesmo formato fora da lista.

Quando a evidência permitir identificar o atributo que falta para resolver uma variante, `AMBIGUOUS_VARIANT` inclui `reason.field` com o nome seguro do atributo. Os valores dos candidatos continuam restritos ao catálogo. `TRANSACTION_UNAVAILABLE` sinaliza que a transação não iniciou. `COMMIT_UNCONFIRMED` sinaliza falta de confirmação após tentativa de gravação.

```json
{
  "importId": "c63860a0-7ca5-4dae-889d-8fd63dd03409",
  "summary": {
    "totalRecords": 3,
    "matched": 1,
    "new": 0,
    "inconclusive": 1,
    "invalid": 1,
    "processingErrors": 0,
    "productsCreated": 0,
    "sellerLinksCreated": 1,
    "sellerLinksReused": 0
  },
  "results": [
    {"recordIndex": 0, "status": "MATCH"},
    {"recordIndex": 1, "status": "INVALID", "reason": {"code": "REQUIRED_FIELD", "message": "Preencha Name e SellerName.", "field": "SellerName"}},
    {"recordIndex": 2, "status": "INCONCLUSIVO", "reason": {"code": "GENERIC_DESCRIPTION", "message": "Informe o tipo e a designação comercial do modelo."}}
  ]
}
```

O JSON acima ilustra o formato. Um resultado de arquivo pode usar `MALFORMED_BATCH`; falhas por registro podem usar `PERSISTENCE_FAILURE`. Não devolver SQL, pilhas, entidades, candidatos, IDs internos, nomes de outros vendedores, dados de outros lotes ou cópias das entradas. Uma mensagem de validação pode indicar o nome do campo, sem repetir seu valor.
