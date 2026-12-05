<!--
Relatório de impacto da sincronização
Versão: 1.0.0 → 2.0.0.
Princípios revisados: Contratos do Catálogo e Validação de Entradas foram reunidos
em Contratos e Validação de Entradas. Consolidação Determinística passou a Regras
de Consolidação, com retirada da obrigação de independência da ordem de
processamento. Verificação Automatizada passou a Qualidade e Verificação.
Diagnóstico Operacional foi preservado.
Princípios adicionados: Correção Funcional e Integridade, Arquitetura Hexagonal
Pragmática, Decisões Arquiteturais e Desenvolvimento Assistido por IA.
Seções de nível 2 adicionadas ou removidas: nenhuma.
Pendências de preenchimento: nenhuma. Decisões funcionais seguem em especificação.
-->

# Constituição do Projeto Catalog Consolidation

## Princípios Fundamentais

### I. Correção Funcional e Integridade

- A prevenção de consolidações incorretas deve orientar as decisões sobre
  equivalência e persistência.
- O plano deve explicitar quais alterações de estado devem ser atômicas e como
  falhas afetam as transações. A persistência deve preservar a integridade
  referencial.
- As operações de persistência devem ser idempotentes conforme as regras de
  negócio aprovadas. A especificação deve definir o efeito esperado do
  reprocessamento, considerando mudanças legítimas no catálogo.

### II. Arquitetura Hexagonal Pragmática

- O domínio deve manter suas regras independentes de Spring, SQLite e outras
  tecnologias externas. Adaptadores devem concentrar o código que integra essas
  tecnologias ao núcleo da aplicação.
- A introdução de uma abstração ou padrão deve indicar a necessidade concreta
  que resolve e justificar a complexidade adicionada.

### III. Qualidade e Verificação

- Os testes automatizados devem verificar os resultados das regras de negócio,
  priorizando casos negativos, conflitos e integração com a persistência.
- Mudanças em contratos devem ter testes na fronteira afetada. Correções de
  defeitos devem incluir um teste de regressão que reproduza o problema.
- A meta de cobertura é superior a 90%. A revisão deve avaliar também os
  cenários e resultados verificados pelos testes.

### IV. Decisões Arquiteturais

- Decisões significativas sobre dependências entre componentes, contratos
  externos ou garantias de persistência devem ser registradas em ADRs.
- Cada ADR deve registrar o contexto, as alternativas consideradas, a
  justificativa, as consequências e as limitações da decisão. Decisões locais e
  triviais dispensam ADR.

### V. Desenvolvimento Assistido por IA

- Propostas produzidas com IA devem distinguir requisitos confirmados,
  hipóteses e recomendações. Regras de negócio devem ter origem em requisitos
  aprovados antes de orientar a implementação.
- Decisões relevantes propostas com IA devem passar por revisão humana antes
  da adoção. Na revisão do código, deve ser possível explicar seu comportamento,
  verificar seus efeitos com testes e justificar a abordagem adotada.

### VI. Regras de Consolidação

- A especificação deve explicitar os critérios de equivalência e conflito,
  incluindo o comportamento esperado quando a evidência for insuficiente.
- Similaridade textual, por si só, é insuficiente para comprovar identidade.
- A escolha de algoritmos ou limiares numéricos deve ser precedida de análise e
  justificativa que considerem os dados disponíveis e os efeitos de falsos
  positivos e falsos negativos.

### VII. Contratos e Validação de Entradas

- Contratos novos ou alterados devem explicitar entradas aceitas, campos
  obrigatórios, significado dos identificadores e saídas. Mudanças em contratos
  publicados devem documentar os consumidores afetados e o caminho de migração.
- Entradas externas devem ser validadas antes de afetar os dados consolidados.
  A especificação deve definir como comunicar registros inválidos e em quais
  condições o processamento pode prosseguir.

### VIII. Diagnóstico Operacional

- Falhas de consolidação devem informar sua categoria e fornecer contexto
  suficiente para localizar a operação ou o registro afetado.
- Os logs devem omitir credenciais, tokens e conteúdo integral das entradas.

## Restrições Técnicas

- A stack do projeto deve usar Kotlin, Java 21, Spring Boot, Maven e SQLite.
- Configurações que variam entre ambientes devem ser externas à aplicação.
  Credenciais devem ficar fora do controle de versão.
- Especificações, ADRs e demais documentos do projeto devem ser escritos em
  português brasileiro. Identificadores de código e nomes de APIs devem
  permanecer em inglês.

## Fluxo de Desenvolvimento

- A especificação deve definir critérios de aceitação observáveis. O plano deve
  indicar os princípios aplicáveis e as formas de verificá-los. A implementação
  só pode começar após a aprovação da especificação e do plano.
- Requisitos, decisões, tarefas e testes devem ser rastreáveis entre si.
- Antes de integrar mudanças na aplicação, deve-se executar o ciclo de
  verificação com o Maven Wrapper e registrar os resultados e as limitações
  na revisão.

## Governança

Esta constituição rege especificações, planos, implementações e revisões.
A revisão deve verificar a conformidade com os princípios aplicáveis e exigir
a resolução das violações antes da integração das mudanças.

Toda emenda deve registrar sua justificativa e seu impacto, incluir um plano de
migração quando afetar trabalho existente e receber aprovação de um mantenedor
antes da integração. A emenda deve atualizar a versão e a data da última
alteração e preservar a data original de ratificação.

A versão deve seguir o versionamento semântico. Aumente MAJOR para mudanças
incompatíveis em princípios ou na governança, MINOR para novos princípios ou
ampliações substanciais compatíveis e PATCH para esclarecimentos que preservem
as obrigações vigentes.

**Versão** 2.0.0 | **Ratificação** 2026-12-03 | **Última alteração** 2026-12-04
