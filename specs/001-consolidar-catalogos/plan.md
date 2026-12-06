# Plano de implementação — Consolidação de Catálogos de Produtos

**Funcionalidade** 001 · **Data** 2026-12-05 · **Estado** Aprovado na revisão humana  
**Git** `main` · **Identificador resolvido pelo Spec Kit** `001-consolidar-catalogos` · [Especificação aprovada](spec.md)

## Resumo

Uma integração autorizada envia um arquivo JSON. O serviço valida o lote inteiro, avalia as evidências do catálogo e das ofertas e só então inicia as escritas. Cada registro confirmado recebe uma transação para garantir produto e vínculo. A resposta identifica cada ocorrência por importId e recordIndex. Propõe-se HTTP síncrono, uma instância escritora e um banco de trabalho local. O primeiro incremento deve demonstrar NEW, MATCH no reenvio e vínculo único, da entrada HTTP à consulta do SQLite.

O JSON real contém 269 ofertas, 255 Id distintos e três marcas nulas. O SQLite contém 975 produtos e zero vínculos. A presença de um `SellerProductId INTEGER NOT NULL` sem semântica comprovada requer uma migração explícita. A análise de nomes encontrou 262 correspondências após ajuste de caixa e espaços. A medida descreve coincidências e não constitui um gabarito. [Inspeção e alternativas](research.md)

## Contexto técnico

- **Base existente.** Aplicação JVM de um módulo Maven, Kotlin 2.4.21, Java 21, Spring Boot 4.2.0, Spring Web MVC, Jackson e JUnit 5, conforme o POM inspecionado. Preservar o Maven Wrapper e o pacote existente `catalog_consolidation`.
- **Dependências a introduzir.** Spring JDBC para conexão e transações, driver Xerial SQLite JDBC, Actuator/Micrometer para medição e JaCoCo para cobertura na fase `verify`. Usar versões compatíveis com o POM no primeiro incremento. SQL e migração versionados no adaptador. O caso de uso recebe tipos Kotlin e as operações de catálogo de que precisa.
- **Plataforma e escala.** Um processo JVM, SQLite em disco local, um escritor autorizado. Medir a duração e o pico de memória para a amostra e lotes sintéticos crescentes. Não há SLO, taxa esperada de MATCH nem tamanho máximo contratual fornecido. Limites configuráveis de admissão, corpo e tempo de espera devem ser dimensionados a partir dos ensaios e do timeout da integração.
- **Entrega do resultado.** A rota privada `POST /imports` responde na mesma chamada. Isso atende a CA-24 sem implementar consulta posterior, histórico ou fila. A perda da conexão após um commit exige reenvio seguro pela origem. A mudança para execução assíncrona exigiria propriedade e retenção dos resultados. [Contrato de importação](contracts/importacao.md)

## Verificação da Constituição

Na entrada, a especificação fornece RF-01 a RF-15, CA-01 a CA-25 e as decisões D-01 a D-04. Após o desenho, os oito princípios têm a seguinte forma de verificação. A conformidade desta fase é documental; as verificações executáveis pertencem à implementação.

| Princípio | Evidência do desenho e verificação prevista |
|---|---|
| I. Correção e integridade | Unidade de commit por ocorrência, FK ativa, unicidade do vínculo. Exercitar falha intermediária e reenvio concorrente. |
| II. Hexagonal pragmática | Domínio Kotlin puro, um caso de uso e adaptadores HTTP/JDBC. Testes de domínio independentes de Spring e SQLite. |
| III. Qualidade | Matriz de aceite abaixo, SQLite real em arquivo, contrato HTTP e verificação de cobertura pelo Wrapper. |
| IV. Decisões arquiteturais | Três ADRs registram alternativas e limites das decisões sobre identidade, garantias de escrita e entrega privada dos resultados. |
| V. Revisão humana | RF e cenários aprovados vinculam o desenho. A revisão humana aprovou as diretrizes de identidade, a migração e o HTTP síncrono. |
| VI. Consolidação | Confirmação por evidência positiva e avaliação do lote inteiro, com abstenção e motivos verificáveis. |
| VII. Contratos e validação | Tipos do JSON verificados antes de coerção, cinco resultados, rejeição parcial e rejeição de arquivo distinguíveis. |
| VIII. Diagnóstico | Campos de log permitidos, motivos seguros e métricas de baixa cardinalidade. |

Nenhuma exceção constitucional proposta. A premissa externa de segurança tem aceite próprio no ambiente integrado.

## Estrutura do projeto e responsabilidades

Os caminhos abaixo são relativos a `src/main/kotlin/catalog_consolidation/`. Criar cada pacote quando houver código correspondente.

| Pacote | Responsabilidade |
|---|---|
| `adapter/configuration` | Configuração Spring, composição das dependências e propriedades externas. |
| `adapter/database` | JDBC, SQLite, migração, inserção condicional e transações. |
| `adapter/http` | Fronteira MVC, leitura do JSON, validação de forma e tipos e tradução do contrato. |
| `adapter/metrics` | Instrumentação Micrometer e integração com observabilidade. |
| `domain/product`, `domain/seller` | Produto comercial, atributos e identidade do vendedor. |
| `domain/matching`, `domain/consolidation` | Evidências, classificação e invariantes da consolidação. |
| `port/in`, `port/out` | Contrato de entrada do caso de uso e contratos de saída do núcleo, incluindo leitura da fotografia e escrita atômica. |
| `service/consolidation` | Implementa a porta de entrada, orquestra o lote e confirma resultados por ocorrência. |
| `exception`, `extension` | Usar somente quando houver exceções ou extensões concretas com responsabilidade clara. |

Em Kotlin, delimitar o segmento `in` com crases na declaração e nos imports, pois é palavra reservada. O domínio permanece independente de Spring, HTTP, JDBC e SQLite. Adaptadores dependem das portas. A configuração faz a composição. Recursos e testes permanecem em `src/main/resources` e `src/test/kotlin/catalog_consolidation`.

A organização de pacotes acima está aprovada. Usar funções puras e objetos de domínio que representem evidências, conflitos e informações desconhecidas. Avaliar padrões adicionais durante a implementação quando houver necessidade concreta de extensão ou composição.

## Fluxo de execução e pontos de falha

1. A borda externa identifica e autoriza a integração. O serviço limita admissões e gera um importId por chamada. Validar sintaxe e forma do array antes de escrever. Validar tipos e conteúdo comercial conforme RF-12 e RF-15. Para Brand, validar o valor inteiro como nome comercial, composto por trechos alfanuméricos e separadores usados no nome. Rejeitar conteúdo com estrutura de instrução ou controle incompatível com o campo e testar marcas legítimas com pontuação. Emitir um motivo fixo de conteúdo inválido, sem incluir o valor recebido. Elementos inválidos de um array legível recebem INVALID, com posição original a partir de zero. No adaptador JDBC, parametrizar as consultas com valores da entrada e vincular os parâmetros.
2. Serializar as importações no único escritor. Carregar o catálogo atual e confrontar as ofertas válidas com ele e entre si. Registrar um destino existente, um grupo novo ou uma abstenção por ocorrência. O mesmo resultado de identidade deve valer nas duas ordens de CA-16 e CA-17. [ADR 001 — Identidade](adr/001-identidade.md)
3. Processar as decisões na ordem original. Garantir cada par produto/vendedor em uma transação. Atualizar o estado em memória e publicar NEW ou MATCH após commit. Uma ocorrência que falhou não reserva o destino para a seguinte. A grafia do primeiro vínculo bem-sucedido é preservada.
4. Enviar uma lista ordenada de resultados exclusivamente à origem. INVALID e INCONCLUSIVO são resultados funcionais distintos; PROCESSING_ERROR identifica falha operacional. Em reinício, reler o catálogo em disco. O importId identifica a tentativa e o Id da oferta serve apenas como referência complementar. [ADR 002 — Persistência](adr/002-persistencia.md) · [ADR 003 — Entrega do resultado](adr/003-entrega-do-resultado.md)

## Observabilidade e proteção de dados

Eventos estruturados de início, término, rejeição e falha devem permitir filtrar por `importId`, `recordIndex` quando aplicável, `status`, `reasonCode`, etapa e duração. Eventos de término incluem contagens agregadas. Usar uma lista explícita de campos exportáveis. Não registrar corpo, credenciais, nomes comerciais, candidatos, SQL com valores ou mensagens brutas de parser/JDBC. Separar telemetria interna do resultado entregue ao integrador. Proteger também as rotas de gerenciamento.

| Sinal | Instrumentação pretendida e interpretação |
|---|---|
| Latência | Histograma de duração da importação e do commit; examinar mediana e p95 com volume de amostra e separar sucesso de falha. Medir espera pelo escritor separadamente. |
| Tráfego | Taxas de lotes e de registros recebidos e bytes por lote. Distinguir um lote grande de aumento no número de requisições. |
| Erros | Contagem de falhas de leitura do arquivo, rejeições de admissão, 5xx e PROCESSING_ERROR por código estável, inclusive dentro de um HTTP 200. INVALID é qualidade da entrada e INCONCLUSIVO é abstenção de negócio. |
| Saturação | Escritor ocupado, chamadas aguardando admissão/escrita, duração da espera e ocorrências de banco ocupado. Acompanhar heap durante avaliação do lote e espaço livre no volume SQLite. |
| Negócio | Contadores distintos para registros por classificação final, produtos criados, vínculos criados e vínculos reaproveitados. Contar efeitos e reaproveitamentos confirmados somente após commit. Um MATCH pode criar ou reaproveitar um vínculo. Medir também a taxa de abstenção. Comparar contadores com os efeitos no catálogo e casos rotulados. |

Usar apenas dimensões de conjunto limitado, como status, etapa e código de motivo. importId, recordIndex, textos e nomes de vendedores ficam fora de rótulos de métricas. A política de alerta e os limites numéricos dependem da linha de base coletada. [Four Golden Signals](https://sre.google/sre-book/monitoring-distributed-systems/)

## Entrega incremental e aceite

| Incremento | Fluxo que deve funcionar ao final | Verificação principal |
|---|---|---|
| 1. Caminho completo mínimo | POST local privado com oferta específica, validação, decisão sobre catálogo conhecido, gravação em cópia migrada, retorno correlacionado. Reenvio com outro Id preserva um produto e um vínculo. | CA-01, CA-04 e CA-05. Teste HTTP com SQLite em arquivo e leitura posterior em nova conexão. |
| 2. Identidade no lote | Variantes, incerteza, grupos novos e vendedores; incluir dois cadastros canônicos indistinguíveis em fixture. | CA-02, CA-03, CA-06, CA-09 a CA-13, CA-15 a CA-17. Testes de domínio por tabela e permutação, testes parametrizados de unidades explícitas e persistência de vínculos. |
| 3. Validação e recuperação | Lote misto, arquivo inválido, rollback do vínculo, colisão comercial e reimportação após correção legítima. | CA-07, CA-08, CA-14, CA-18 a CA-21. Testar também duas importações simultâneas, saturação, prazo de bloqueio, retry seguro, commit indeterminado, reinício, repetição de migração, falha com primeiro representante de grupo e preservação das linhas legadas. |
| 4. Contrato, segurança e operação | Resposta completa, entrega exclusiva na mesma chamada, telemetria e limites. Validar os sinais de falha mesmo quando o lote retorna 200. | CA-22 a CA-25, aceite de validação comercial e preservação do SQLite, teste negativo de divulgação e smoke test integrado à borda. Medir o comportamento na amostra e em lotes ampliados. |

Executar `.\mvnw.cmd verify` com JUnit 5 e relatório JaCoCo. Meta superior a 90% de linhas cobertas no código da funcionalidade; revisar também cobertura de ramos em validação, matching e rollback. Conferir dados finais e motivos dos resultados, incluindo regressões, antes de aceitar o percentual. Testar efeito transacional em SQLite real com migração, evitando simulações do banco como única evidência. [Guia de execução](quickstart.md) · [JaCoCo no Maven](https://www.jacoco.org/jacoco/trunk/doc/check-mojo.html)

## Execução e documentação da entrega

Entregar Dockerfile multi-stage com build pelo Maven Wrapper e runtime Java 21, executado por usuário não root. O Compose sobe uma instância com health check em rota de gerenciamento restrita, volume gravável dedicado ao SQLite e permissões compatíveis com o UID do processo. O health check verifica prontidão da aplicação e acesso à base migrada sem executar imports. Inicializar o volume explicitamente com uma cópia da referência, sem sobrescrever um volume já populado. Excluir a referência do contexto de build e da imagem. A execução local expõe a rota apenas em loopback. Em ambiente integrado, a borda externa protege a rota de importação. [Docker multi-stage](https://docs.docker.com/build/building/multi-stage/)

Prever no README execução local com Maven Wrapper e com Compose, comandos separados para testes unitários e integrados, relatório JaCoCo, envio de arquivo JSON e conferência do SQLite. Incluir diagramas de arquitetura, decisão funcional do matching e sequência, além do modelo de dados, decisões, limitações e evoluções futuras. Documentar SDD e o uso de IA com revisão humana e rastreabilidade da especificação aos testes. Atualizar diagramas conforme a implementação entregue. Usar exemplos sintéticos e manter materiais confidenciais da avaliação e dados de referência privados fora da publicação.

## Verificações para a implementação

- Verificar os exemplos de distinção e de abstenção nos testes. As estatísticas do arquivo não validam precisão nem substituem os cenários de negócio.
- Ensaiar a migração aprovada e a restauração da cópia. Verificar compatibilidade de eventuais consumidores legados e medir os limites de admissão, espera do escritor, bloqueio SQLite e retry seguro.
- Verificar a convenção aprovada de NEW/MATCH por ocorrência, incluindo rollback e criação por outra ocorrência válida. Confirmar que a fronteira externa consegue isolar a rota e que os limites de lote cabem no tempo da integração.
- Uma correção legítima do catálogo pode alterar a avaliação de um reenvio. Preservar atributos em MATCH e tratar reconciliação retroativa entre importações como evolução que depende de regra própria.
- A arquitetura conceitual de produção, mensageria, persistência distribuída e demais evoluções dos ADRs ficam fora do escopo obrigatório.
