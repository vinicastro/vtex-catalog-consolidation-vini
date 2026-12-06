# Tarefas — Consolidação de Catálogos de Produtos

**Funcionalidade** 001 · **Base** [Plan aprovado](plan.md), [especificação](spec.md) e [Constituição](../../.specify/memory/constitution.md)

**Desenho** [Pesquisa](research.md), [modelo de dados](data-model.md), [contrato HTTP](contracts/importacao.md), [guia de execução](quickstart.md) e ADRs de [identidade](adr/001-identidade.md), [persistência](adr/002-persistencia.md) e [entrega](adr/003-entrega-do-resultado.md).

## Formato e execução

`[P]` indica tarefas independentes entre si após suas dependências explícitas, com arquivos distintos. A execução pode ser inteiramente sequencial. `[US1]`, `[US2]` e `[US3]` correspondem às três histórias P1 da especificação. Os caminhos são relativos à raiz. Para cada comportamento novo, escrever o teste antes e verificar que ele falha pelo motivo esperado assim que os tipos necessários estiverem disponíveis.

## Fase 1 — Preparação compartilhada

- [X] T001 Configurar em `pom.xml` Spring JDBC, SQLite JDBC, Actuator/Micrometer e JaCoCo conforme o Plan. Reusar JUnit 5 e separar testes unitários em `test` de integração em `verify` com o Maven Wrapper.
- [X] T002 Preparar em `src/test/resources/catalog/legacy.sql` o esquema legado sintético com produtos, vínculos, nulos e sequência histórica. Os ensaios devem criar bancos temporários ou usar cópias isoladas de `data/reference/catalog.db`. O JSON de referência é insumo local somente leitura. Usar fixtures sintéticas na suíte padrão.

## Fase 2 — Fundação de persistência

- [X] T003 [P] Escrever em `src/test/kotlin/catalog_consolidation/adapter/database/CatalogMigrationIT.kt` testes de migração, reinício e reversão. Verificar preservação de valores, IDs, contagens, FK e sequência, além de abortar diante de órfãos, colisões de chave, esquema divergente ou dependências desconhecidas. Conferir integridade com os dois PRAGMAs. Depende de T001 e T002.
- [X] T004 [P] Implementar a identidade comercial pura em `src/main/kotlin/catalog_consolidation/domain/seller/SellerIdentity.kt`, compartilhada entre migração e escrita. Aplicar a definição de `SellerProduct.SellerName` e `SellerProduct.SellerKey` do [modelo](data-model.md#estruturas-persistidas). RF-10.
- [X] T005 Implementar a migração versionada em `src/main/kotlin/catalog_consolidation/adapter/database/CatalogMigration.kt`. Aplicar as definições de `Product.Id` e `SellerProduct.Id`, `SellerProduct.SellerName`, `SellerProduct.ProductId`, `SellerProduct.SellerKey` e `SellerProduct.SellerProductId` do [modelo](data-model.md#estruturas-persistidas). Preservar sequências e legado, adicionar unicidade composta e reverter migrações inválidas. Depende de T003 e T004.
- [X] T006 Configurar em `src/main/kotlin/catalog_consolidation/adapter/configuration/CatalogConfiguration.kt` e `src/main/resources/application.properties` o caminho de trabalho, a validação de versão e do caminho existente, FK verificada em cada conexão e espera SQLite configurável. Impedir migração do original de referência. Depende de T005.

## Fase 3 — US1 · Incorporar ofertas ao catálogo compartilhado (incremento 1)

**Aceite independente.** Em SQLite isolado, enviar oferta específica via HTTP, obter NEW e conferir um produto e um vínculo criados. Reenviar com outro Id de origem, obter MATCH e conferir os mesmos produto e vínculo. Executar também o cenário completo CA-01, com a variante existente e a nova no mesmo lote.

- [X] T007 [P] [US1] Escrever o teste de contrato em `src/test/kotlin/catalog_consolidation/adapter/http/ImportContractIT.kt` para a rota síncrona, ordem dos resultados e corpo mínimo de NEW/MATCH conforme o [contrato](contracts/importacao.md). RF-01, RF-08 e RF-14.
- [X] T008 [P] [US1] Escrever em `src/test/kotlin/catalog_consolidation/ImportVerticalIT.kt` o ensaio HTTP → SQLite do critério acima, incluindo nova conexão para inspeção dos commits e assertivas de CA-01, CA-04 e CA-05. No caso de rollback de CA-08, provocar falha ao criar o vínculo após a criação do produto e confirmar por outra conexão que nenhum dos dois ficou gravado. RF-01 a RF-05 e RF-07.
- [X] T009 [US1] Implementar tipos Kotlin em `src/main/kotlin/catalog_consolidation/domain/product/Product.kt` e `src/main/kotlin/catalog_consolidation/domain/consolidation/ImportBatch.kt`. Aplicar `Product.Id`, `Product.Name`, `Product.Brand`, `Product.Category` do [modelo](data-model.md#estruturas-persistidas) e `Importação.importId`, `Ocorrência.recordIndex`, `Ocorrência.Id`, `Ocorrência.SellerName`, `Ocorrência.Name`, `Ocorrência.Brand` e `Ocorrência.Category` do [modelo](data-model.md#estado-por-requisição). RF-01 a RF-03, RF-05, RF-08 e RF-12.
- [X] T010 [US1] Definir os contratos do núcleo em `src/main/kotlin/catalog_consolidation/port/in/ImportCatalog.kt` e `src/main/kotlin/catalog_consolidation/port/out/CatalogPort.kt` para importar um lote, ler a fotografia e confirmar a unidade produto–vínculo. Depende de T009.
- [X] T011 [P] [US1] Implementar em `src/main/kotlin/catalog_consolidation/domain/matching/ProductMatcher.kt` o núcleo puro para casos específicos e variantes explícitas de CA-01. Aplicar evidência positiva, abstenção conservadora e leitura do lote inteiro antes das decisões. RF-02, RF-03, RF-06, RF-09 e RF-11. Depende de T008 e T009.
- [X] T012 [P] [US1] Implementar em `src/main/kotlin/catalog_consolidation/adapter/database/SqliteCatalog.kt` leitura do catálogo e escrita parametrizada com uma transação por ocorrência. Aplicar `Product.Id`, `Product.Name`, `Product.Brand`, `Product.Category`, `SellerProduct.ProductId`, `SellerProduct.SellerKey`, `SellerProduct.SellerName` e `SellerProduct.SellerProductId` do [modelo](data-model.md#estruturas-persistidas). Tratar somente o conflito da chave composta como reaproveitamento, preservar atributos canônicos e primeira grafia, e expor efeitos após commit. RF-02 a RF-05, RF-07 e RF-10. Depende de T006, T008 e T010.
- [X] T013 [US1] Orquestrar em `src/main/kotlin/catalog_consolidation/service/consolidation/ImportCatalogService.kt` a exclusividade do escritor da fotografia ao último commit, o resultado por ocorrência e a confirmação de NEW/MATCH após commit. Aplicar `Decisão.motivo`, `Decisão.destino` e as [transições do modelo](data-model.md#estado-por-requisição). RF-02 a RF-05, RF-08, RF-11 e RF-14. Depende de T010 a T012.
- [X] T014 [US1] Ligar `POST /imports` em `src/main/kotlin/catalog_consolidation/adapter/http/ImportController.kt` e a validação inicial em `src/main/kotlin/catalog_consolidation/adapter/http/ImportJsonReader.kt`. Ler a raiz e o lote completo antes de gravar, validar os tipos originais e Brand no caminho vertical, gerar importId, manter recordIndex e usar o mapper do contrato para resultados seguros. Registrar a composição em `src/main/kotlin/catalog_consolidation/adapter/configuration/CatalogConfiguration.kt`. Para a execução local, vincular o serviço a `127.0.0.1` e apontar para uma cópia isolada do SQLite. O aceite de acesso em ambiente integrado segue CA-24. RF-01, RF-07, RF-08 e RF-12 a RF-15. Depende de T007, T009 e T013.
- [X] T015 [US1] Executar com `.\mvnw.cmd verify` os testes vertical e de contrato em `src/test/kotlin/catalog_consolidation/ImportVerticalIT.kt` e `src/test/kotlin/catalog_consolidation/adapter/http/ImportContractIT.kt`. Demonstrar em `127.0.0.1`, com cópia isolada do SQLite, NEW → MATCH com outro Id e contagens estáveis. Documentar a execução em `README.md`. Depende de T014.

## Fase 4 — US2 · Reprocessar ofertas conhecidas (incremento 2)

**Aceite independente.** Partir de catálogo conhecido, mudar ou repetir Ids, reenviar ofertas e verificar unicidade do par produto–vendedor, preservação dos atributos e da grafia inicial. No mesmo lote, comparar grupos equivalentes e variantes nas ordens originais e invertidas.

- [X] T016 [P] [US2] Escrever testes de domínio em `src/test/kotlin/catalog_consolidation/domain/matching/ProductMatcherTest.kt` para CA-02, CA-03, CA-06, CA-10 e CA-15 a CA-17. Cobrir grupos sem união transitiva por descrição genérica, duas linhas indistinguíveis, acessórios, aliases e formas explícitas de polegadas, com diferenças de decimal, pés e unidade ausente. RF-02, RF-03, RF-06, RF-09 e RF-11.
- [X] T017 [P] [US2] Escrever em `src/test/kotlin/catalog_consolidation/ReimportCatalogIT.kt` testes de CA-02, CA-04, CA-05, CA-09, CA-11 a CA-13 e CA-21. Verificar Id igual em ofertas distintas, reaproveitamento do produto após reenvio corrigido, grafia do vínculo e valores canônicos depois de correção legítima. Integrar CA-06, CA-10 e CA-15 por HTTP, verificando INCONCLUSIVO, motivo seguro e ausência de alterações em produtos ou vínculos. Para CA-16 e CA-17, importar cada permutação a partir de uma cópia independente do mesmo estado inicial, verificar o resultado por oferta e comparar o estado final do SQLite ao esperado em cada cenário. RF-02 a RF-06 e RF-09 a RF-11.
- [X] T018 [US2] Completar em `src/main/kotlin/catalog_consolidation/domain/matching/ProductMatcher.kt` e `src/main/kotlin/catalog_consolidation/domain/matching/ProductEvidence.kt` a comparação pura de fatos, conflitos, desconhecidos e variantes, a análise das evidências de todo o lote e a escolha estável de representante conforme ADR 001. Aplicar `Decisão.evidências` e `Decisão.candidatos plausíveis` conforme o [modelo](data-model.md#estado-por-requisição). Testar formas explícitas de polegadas e manter texto original no cadastro. RF-02, RF-03, RF-06, RF-09 e RF-11. Depende de T016.
- [X] T019 [US2] Completar em `src/main/kotlin/catalog_consolidation/service/consolidation/ImportCatalogService.kt` a materialização de destinos compartilhados e a reavaliação de reenvios pelo estado atual. A primeira criação confirmada gera NEW e as demais ocorrências confirmadas do grupo geram MATCH. Verificar os testes desta fase e a regressão vertical. RF-02 a RF-05, RF-09 a RF-11. Depende de T017 e T018.

## Fase 5 — US3 · Proteger o catálogo diante de incerteza ou falha (incremento 3)

**Aceite independente.** Importar lote misto, lote ilegível e lote sujeito a falha de persistência. Conferir resposta redigida, continuidade dos registros elegíveis e ausência de produto parcial ou duplicata. Exercitar também registros inconclusivos e a entrega privada do resultado.

- [X] T020 [P] [US3] Ampliar `src/test/kotlin/catalog_consolidation/adapter/http/ImportContractIT.kt` com CA-07, CA-14, CA-18 a CA-20, CA-22 e CA-23. Verificar raiz inválida ou malformada antes da escrita, campos sem coerção, correlação com Id ausente ou repetido e cinco classificações com motivos seguros. Cobrir limites e códigos HTTP do contrato. RF-07 a RF-09 e RF-12 a RF-14.
- [X] T021 [P] [US3] Escrever em `src/test/kotlin/catalog_consolidation/adapter/database/ImportResilienceIT.kt` CA-08 e regressões de concorrência, rollback da primeira ocorrência de um grupo, reenvio após reinício, espera limitada, saturação, retry seguro e commit indeterminado. Conferir que conflito de FK ou outra constraint difere de reaproveitamento da chave composta. RF-03 a RF-05 e RF-07.
- [X] T022 [P] [US3] Escrever em `src/test/kotlin/catalog_consolidation/ImportSafetyIT.kt` os testes de CA-25 com base temporária. Cobrir conteúdo comercial inválido e marca legítima com apóstrofo, continuidade do lote, preservação do esquema e dos dados e ausência de valores rejeitados nos logs e no retorno. Validar o registro de referência local em ensaio separado sem copiar seu conteúdo para o repositório. RF-07, RF-08 e RF-15.
- [X] T023 [P] [US3] Escrever em `src/test/kotlin/catalog_consolidation/adapter/metrics/ImportObservabilityIT.kt` asserções sobre sinais operacionais, contadores de negócio, correlação e sanitização. Conferir NEW/MATCH separadamente de produto criado, vínculo criado e vínculo reaproveitado, incluindo falha operacional em HTTP 200 e rollback. RF-08, RF-14 e RF-15.
- [X] T024 [US3] Completar `src/main/kotlin/catalog_consolidation/adapter/http/ImportJsonReader.kt` e `src/main/kotlin/catalog_consolidation/adapter/http/ImportController.kt` com limites, validação comercial antes do matching, rejeição parcial e motivos seguros. Aplicar RF-07, RF-08 e RF-12 a RF-15 e o [contrato](contracts/importacao.md). Depende de T020 e T022.
- [X] T025 [US3] Completar em `src/main/kotlin/catalog_consolidation/adapter/database/SqliteCatalog.kt` e `src/main/kotlin/catalog_consolidation/service/consolidation/ImportCatalogService.kt` saturação e prazos, rollback por ocorrência, retry limitado por falha transitória segura e interrupção das escritas após commit indeterminado. Validar recuperação do grupo por outra ocorrência após rollback confirmado. RF-03 a RF-05 e RF-07. Depende de T021 e T024.
- [X] T026 [US3] Implementar em `src/main/kotlin/catalog_consolidation/adapter/metrics/ImportMetrics.kt` e ligar no fluxo de `src/main/kotlin/catalog_consolidation/service/consolidation/ImportCatalogService.kt` os quatro Golden Signals, contadores de negócio pós-commit e logs estruturados com campos permitidos. Proteger gerenciamento, preservar baixa cardinalidade e conferir T023. RF-08, RF-14 e RF-15. Depende de T023 e T025.
- [X] T027 [US3] Verificar em `src/test/kotlin/catalog_consolidation/adapter/http/ImportContractIT.kt` a resposta síncrona, ausência de consulta posterior, cache desabilitado e campos permitidos. Documentar em `README.md` o aceite integrado CA-24 pela borda externa, incluindo origem autorizada, outra integração, solicitante sem acesso e acesso direto à aplicação. RF-13 e RF-14. Depende de T024.

## Fase final — Entrega e verificação transversal (incremento 4)

- [ ] T028 [P] Preparar `Dockerfile`, `compose.yaml` e `.dockerignore` com build multi-stage pelo Wrapper, runtime Java 21 não root, uma instância, health check de prontidão e volume SQLite gravável com inicialização explícita a partir de cópia. Excluir a referência do contexto e validar persistência após recriar o container. Depende de T026 e T027.
- [ ] T029 [P] Completar `README.md` com comandos locais e de teste, JaCoCo, envio de JSON por arquivo, inspeção SQLite e diagramas de arquitetura, decisão, sequência e modelo de dados. Usar exemplos sintéticos e documentar limitações, SDD e revisão humana no desenvolvimento assistido por IA. Depende de T026 e T027.
- [ ] T030 Integrar ao `README.md` os comandos reais de Compose e do volume, a verificação de health, o ensaio de backup/restauração e a premissa de segurança externa. Revisar os diagramas contra a entrega. Depende de T028 e T029.
- [ ] T031 Executar o [guia](quickstart.md) com `mvnw.cmd test` e `mvnw.cmd verify`, mais o ensaio Compose e a matriz abaixo. Registrar em `README.md` resultados, limitações e relatório `target/site/jacoco/index.html`. Conferir meta de linhas superior a 90%, revisar ramos críticos pelo comportamento e comparar os hashes de `data/reference/catalog.db` e `data/reference/ProductEntry.json` com a pesquisa. Registrar CA-24 como verificado apenas com a borda prevista disponível. Depende de T030 e da matriz completa.

## Rastreabilidade de verificação

| Cenários | Requisitos | Testes e ensaios |
|---|---|---|
| CA-01 | RF-01 a RF-04 | T008 |
| CA-02, CA-03 | RF-01, RF-03 a RF-06, RF-11 | T016, T017 |
| CA-04, CA-05, CA-11, CA-21 | RF-02 a RF-05 | T008, T017 |
| CA-06, CA-09, CA-10, CA-15 | RF-02, RF-03, RF-06, RF-09 | T016, T017 |
| CA-07, CA-14, CA-18, CA-19, CA-20 | RF-07, RF-08, RF-12, RF-14 | T020 |
| CA-08 | RF-07, RF-08 | T008 (rollback), T021 |
| CA-12, CA-13 | RF-04, RF-10 | T017 |
| CA-16, CA-17 | RF-06, RF-09, RF-11 | T016, T017 |
| CA-22, CA-23 | RF-08, RF-13, RF-14 | T020, T023 |
| CA-24 | RF-13, RF-14 | T027, T031 |
| CA-25 | RF-07, RF-08, RF-15 | T022, T023, T031 |

## Dependências e estratégia de implementação

- **Primeira entrega.** T001–T006 → T007–T015. A fundação converge em T005 e T006. As ramificações T011 e T012 convergem em T013 e a rota fica demonstrável em T015.
- **Reprocessamento.** Após T015, T016 e T017 podem avançar de forma independente. T018 e T019 consolidam as duas frentes.
- **Resiliência e contrato.** Após T019, T020–T023 têm arquivos de teste distintos. T024 → T025 → T026 fecha o fluxo. T027 depende de T024 e usa arquivo diferente de T025 e T026.
- **Entrega.** T026 e T027 liberam T028 e T029 em arquivos distintos. Ambos convergem em T030 → T031. Este é o caminho de dependências obrigatório, sem estimativa de duração por tarefa.
- **Sequência recomendada.** Validar o primeiro incremento em T015, depois cada história em sua própria fixture. A arquitetura assíncrona, mensageria e persistência distribuída seguem como evolução documentada nos ADRs.
