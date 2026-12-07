# Revisão de manutenibilidade e diagnóstico

Este documento registra rodadas intermediárias em que as regras e os resultados ainda evoluíam. Para as contagens finais e a regressão da Chain of Responsibility, consulte o [relatório de verificação da entrega](verificacao-entrega.md#verificação-final).

A refatoração mantém o comportamento de T001–T015. O controller usa resposta tipada e tratamento centralizado de erros. ImportOutcomeReason, ImportRecordStatus e ImportResult possuem arquivos próprios. As funções de normalização, a representação de evidências e a comparação foram separadas do fluxo do matcher.

O comando `mvnw.cmd -B -ntp clean verify` passou com 5 testes unitários e 23 de integração, sem falhas, erros ou testes ignorados. O JaCoCo registrou 294 de 313 linhas e 228 de 304 ramos cobertos.

## Diagnóstico em cópia temporária

Foi iniciado um processo local em loopback com uma cópia do catálogo. O arquivo de 269 registros foi enviado duas vezes. O processo foi encerrado e a cópia temporária descartada após o ensaio.

| Resultado | Primeira importação | Reimportação |
|---|---:|---:|
| MATCH | 0 | 0 |
| NEW | 0 | 0 |
| INCONCLUSIVO | 268 | 268 |
| INVALID | 1 | 1 |
| PROCESSING_ERROR | 0 | 0 |
| Produtos criados | 0 | 0 |
| Vínculos criados | 0 | 0 |

Nas duas execuções houve 264 motivos GENERIC_DESCRIPTION e quatro AMBIGUOUS_VARIANT. O estado final continuou com 975 produtos e zero vínculos. Os PRAGMAs confirmaram integridade e ausência de violações de FK.

A exigência atual de modelo alfanumérico e a lista restrita de tipos provocam abstenção sistemática. A separação dos arquivos ainda precisa evoluir para as responsabilidades e regras previstas em T016–T019. Estes resultados descrevem o matcher anterior à ampliação e não medem precisão.

## Lacuna de CA-17

CA-16 e CA-17 podem conter os mesmos valores Name, Brand e Category. CA-17 acrescenta uma evidência confiável externa de que o nome identifica a versão base. O contrato e o domínio atuais não representam essa evidência. É necessário definir como ela será fornecida ou representada para verificar os dois cenários sem atribuir significados diferentes à mesma entrada por uma regra implícita.

O responsável aprovou fatos opcionais de domínio explicitamente fornecidos ao matching. `ApprovedIdentityFacts` recebe designações base completas. O conjunto de produção permanece vazio. As fixtures sintéticas fornecem o fato para CA-17 e exercitam CA-16 sem ele. O contrato HTTP permanece com os campos aprovados.

## Resultado após a ampliação

O matching agora extrai designações numéricas e compostas, normaliza grafias explícitas de polegadas, usa aliases localizados e distingue conflitos de unidade ou variante. A recuperação de candidatos é exaustiva. A consistência de grupos é verificada par a par, antes da escolha estável do representante.

| Resultado | Primeira importação | Reimportação |
|---|---:|---:|
| MATCH | 259 | 259 |
| NEW | 0 | 0 |
| INCONCLUSIVO | 9 | 9 |
| INVALID | 1 | 1 |
| PROCESSING_ERROR | 0 | 0 |
| Produtos criados | 0 | 0 |
| Vínculos criados | 247 | 0 |

O estado final foi 975 produtos e 247 vínculos. As nove inconclusões tiveram sete motivos AMBIGUOUS_VARIANT e dois GENERIC_DESCRIPTION. As formas de tablet/TV sem unidade mantêm alternativas plausíveis às formas explícitas. O monitor portátil também conservou ambiguidade. As descrições de cinto e motosserra permaneceram genéricas. A segunda execução confirmou o mesmo estado persistido.

A contagem de MATCH descreve decisões do programa. A amostra não possui gabarito validado para estimar precisão. A extração de designações e os aliases são heurísticas limitadas, sujeitas a revisão com exemplos de negócio.

Foram executados 20 testes unitários e 28 de integração, sem falhas, erros ou ignorados. A cobertura medida foi 331/349 linhas e 254/316 ramos.

```mermaid
flowchart TD
  A[Validar cada ocorrência] --> B[Extrair evidências do catálogo e lote inteiro]
  B --> C{Designação suficientemente específica?}
  C -->|Não| I[INCONCLUSIVO]
  C -->|Sim| D[Comparar candidatos e relações do lote]
  D --> E{Incerteza ou grupo incompatível?}
  E -->|Sim| I
  E -->|Não| F{Um cadastro confirmado?}
  F -->|Sim| M[MATCH após garantir vínculo e commit]
  F -->|Não| N[Escolher representante estável]
  N --> O[NEW após criação e commit]
```

Os SHA-256 das referências coincidiram com os registrados antes da execução.

Na regressão da confirmação por marca, tipo e medida explícita, o registro 36 foi a única alteração de classificação nos quatro envios. Passou de `INCONCLUSIVO/GENERIC_DESCRIPTION` para `MATCH` com o produto 104. O registro 180 continuou inválido e passou a incluir somente os identificadores de entrada que passaram na validação individual. O lote original terminou com 975 produtos e 252 vínculos. O ampliado terminou com 976 produtos e 254 vínculos. Os reenvios preservaram essas contagens.

## Revisão do pipeline progressivo

O índice exato resolve correspondências específicas com marca compatível, após verificar alternativas conhecidas e as relações do lote. A recuperação por indícios usa família, fragmentos de designação e modelos corroborados por marca ou categoria. Dimensões como `8x10` preservam seu significado e ficam fora dos indícios de modelo. A comparação por evidências foi exercitada com a troca da posição entre uma marca declarada e seu modelo, incluindo a preservação do cadastro original no SQLite.

| Resultado | Envio inicial | Reenvio |
|---|---:|---:|
| MATCH pela via exata | 263 | 263 |
| MATCH pela via de evidências | 0 | 0 |
| NEW | 0 | 0 |
| INCONCLUSIVO · AMBIGUOUS_VARIANT | 3 | 3 |
| INCONCLUSIVO · GENERIC_DESCRIPTION | 2 | 2 |
| INVALID · INVALID_BRAND | 1 | 1 |
| PROCESSING_ERROR | 0 | 0 |
| Produtos criados | 0 | 0 |
| Vínculos criados | 251 | 0 |

O catálogo começou com 975 produtos e zero vínculos. Terminou ambos os envios com 975 produtos e 251 vínculos. Os dois PRAGMAs passaram e os hashes dos arquivos originais coincidiram. A etapa de cada MATCH foi aferida pelo mesmo matcher sobre a fotografia anterior a cada envio e cruzada pelo índice da ocorrência com a resposta HTTP.

Tablet e TV com números sem unidade e um monitor portátil permaneceram ambíguos. As descrições de cinto e motosserra ficaram abaixo da evidência necessária. Os resultados medem o comportamento nessa amostra. A verificação de exatidão depende de exemplos rotulados.

## Verificação em T020–T027

A tabela por posição corrige a atribuição anterior para monitor e cinto. A descrição anterior dos totais por código estava correta.

| recordIndex | Descrição | Código observado | Justificativa |
|---:|---|---|---|
| 36 | Portable Monitor ASUS 15.6" | GENERIC_DESCRIPTION | O extrator reconhece marca e medida, mas considera insuficiente a designação restante. |
| 188 | Belt Leather Reversible | AMBIGUOUS_VARIANT | A grafia da marca diverge entre entrada e catálogo. Nenhum alias de fabricante foi fornecido. |
| 216 | Chainsaw Electric | GENERIC_DESCRIPTION | O nome descreve o tipo e a alimentação, sem designação comercial suficiente. |
| 267 | Tablet iPad Pro 12.9 | AMBIGUOUS_VARIANT | A unidade ausente deixa plausível a descrição com polegadas explícitas. |
| 268 | Smart TV Samsung 55 | AMBIGUOUS_VARIANT | A unidade ausente deixa plausível a descrição com polegadas explícitas. |

| Ensaio | MATCH | NEW | INCONCLUSIVO | INVALID | PROCESSING_ERROR | Produtos criados | Vínculos criados |
|---|---:|---:|---:|---:|---:|---:|---:|
| Original, envio inicial | 263 | 0 | 5 | 1 | 0 | 0 | 251 |
| Original, reenvio | 263 | 0 | 5 | 1 | 0 | 0 | 0 |
| Ampliado, envio inicial | 264 | 1 | 5 | 1 | 0 | 1 | 253 |
| Ampliado, reenvio | 265 | 0 | 5 | 1 | 0 | 0 | 0 |

O rejeitado recebeu `SUSPICIOUS_CONTENT` em todos os envios. No lote ampliado, duas ofertas de `Camera Boreal Horizonte Lunar` geraram NEW e MATCH e exatamente dois vínculos. No reenvio, ambas receberam MATCH. Os estados finais foram 975 produtos e 251 vínculos e 976 produtos e 253 vínculos, respectivamente. Os 975 produtos originais foram comparados por ID e atributos. Os ensaios confirmaram `integrity_check`, zero violações em `foreign_key_check` e SHA-256 idêntico nas referências.
