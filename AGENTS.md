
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
