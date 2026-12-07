
# Instruções para agentes de IA

## Contexto

Este projeto é uma avaliação técnica de engenharia de software
envolvendo consolidação de catálogos de produtos de marketplace.

Antes de propor regras funcionais ou mudanças de arquitetura,
consulte `docs/contexto-do-projeto.md` e
`.specify/memory/constitution.md`.

## Idioma

- Responda e explique suas decisões em português brasileiro.
- Escreva especificações, ADRs e documentação em português.
- Mantenha identificadores de código e nomes de APIs em inglês.
- Preserve termos técnicos em inglês quando forem apropriados.

## Responsabilidade pelas decisões

- Diferencie requisitos confirmados, hipóteses e recomendações.
- Nunca transforme hipóteses em requisitos obrigatórios sem validação.
- Identifique ambiguidades e solicite decisão humana quando relevante.
- Não invente regras de deduplicação ou resolução de conflitos.
- Explique alternativas e trade-offs antes de decisões arquiteturais relevantes.

## Engenharia

- Respeite a Constitution do projeto.
- Use Kotlin, Java 21, Spring Boot e Maven.
- Prefira arquitetura hexagonal pragmática.
- Mantenha as regras de domínio independentes de infraestrutura.
- Evite abstrações e componentes sem justificativa.
- Priorize correção funcional e testes significativos.

## Convenções de código Kotlin

- Nomeie variáveis pelo conteúdo e pela etapa, como `incomingOffers`, `catalogProductEvidence` e `identityDecisions`. Na aplicação, a origem pode aparecer no nome, como `productsFromDb`. Use nomes independentes de infraestrutura no domínio.
- Prefira uma data class nomeada quando `Pair` esconder o significado dos valores. Use extensões para transformações naturais e priorize clareza sobre concisão.

- Consulte os exemplos em `docs/kotlin-style-guide.md`. Mantenha DTOs HTTP explicitamente tipados, conversões em extensões e enums de importação em arquivos com responsabilidade própria.

- Prefira `val`. Use `var` quando o estado realmente precisar mudar. Considere `data class` para modelos, DTOs e objetos de valor com igualdade por conteúdo, e value classes quando distinguirem tipos que poderiam ser confundidos.
- Prefira funções de nível superior ou extensões para conversões, normalizações e operações puras quando a chamada expressar melhor a intenção. Mantenha dependências e efeitos colaterais visíveis.
- Use expression bodies em funções simples e os recursos de null safety para evitar `!!` e verificações redundantes.
- Use `when`, operações de coleções e destructuring quando facilitarem a leitura. Use `let`, `apply`, `also`, `run` e `with` com parcimônia.
- Injete dependências privadas e imutáveis pelo construtor. Concentre anotações Spring nas camadas apropriadas e mantenha o domínio em Kotlin puro.
- Reserve companion objects para constantes, factories ou loggers associados à classe. Use `object` para singletons ou operações sem estado com uma responsabilidade comum.
- Escolha nomes descritivos em inglês. Escreva documentação, explicações e comentários necessários em português. Prefira código que explique a intenção por si mesmo.
- Respeite os pacotes aprovados. Introduza interfaces, abstrações e padrões quando resolverem uma necessidade concreta. Preserve clareza, integridade, desempenho e testabilidade ao simplificar o código.
- Prefira nomes que expressem o conceito de negócio, a origem dos dados e seu estágio de processamento. Evite nomes genéricos que obriguem o leitor a navegar por outras classes para compreender seu significado. Distinga decisões preliminares de resultados efetivamente confirmados.

## Fluxo de trabalho

- Utilize as skills do Spec Kit nas etapas apropriadas.
- Não inicie a implementação antes da aprovação da especificação e do plano.
- Mantenha rastreabilidade entre requisitos, decisões, tarefas e testes.
- Registre decisões arquiteturais relevantes em ADRs utilizando o template localizado em `.specify/templates/adr-template.md`.
- Proponha alterações para revisão humana antes de decisões significativas.

## Validação

- Execute os testes utilizando o Maven Wrapper.
- Busque cobertura superior a 90%, sem sacrificar a qualidade dos testes.
- Não declare uma validação bem-sucedida sem executá-la.
- Documente resultados e limitações encontradas.

Nas orquestrações, ordene as etapas pelo fluxo de negócio. Dê nome às condições compostas quando isso esclarecer a decisão. Use argumentos nomeados quando a posição dos valores esconder seu significado. Reserve funções locais e `inline` para situações com benefício concreto.
