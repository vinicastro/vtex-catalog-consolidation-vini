# ADR 001 — Identidade explicável com evidências do lote inteiro

**Status** Aprovado na revisão humana.

**Data** 2026-12-05 (reorganização documental)

**Referências** RF-02, RF-03, RF-06, RF-09 e RF-11. [Especificação](../spec.md) · [Pesquisa](../research.md) · [Tarefas](../tasks.md)

## Contexto

A entrada e o catálogo têm 262 coincidências de nome após ajustes de caixa e espaços, mas faltam rótulos de identidade. O mesmo texto pode descrever uma variante incompleta ou um acessório. Uma decisão imediata por registro pode cadastrar a oferta genérica antes da evidência que a torna inconclusiva. Um escore fuzzy ou um modelo de IA exigiria medir falsos positivos com exemplos rotulados. Uma lista completa de políticas por categoria limitaria a cobertura aprovada em D-02.

## Direcionadores da decisão

Preservar a identidade na granularidade comercial do catálogo, explicar as decisões e considerar as evidências do lote antes da escrita. Tratar informação ausente como desconhecida e manter cobertura proporcional aos dados disponíveis.

## Alternativas consideradas

Avaliação imediata por registro, escore fuzzy ou IA, catálogo completo de regras por categoria e avaliação conservadora do lote inteiro por evidências.

## Análise de trade-offs

| Alternativa | Benefícios | Desvantagens | Riscos | Adequação ao contexto |
|---|---|---|---|---|
| Decisão por registro | Avaliação imediata | Desconsidera ofertas posteriores | A ordem pode induzir cadastro indevido | Inadequada para variantes reveladas no lote |
| Escore fuzzy ou IA | Pode ampliar a recuperação de candidatos | Exige calibração com exemplos rotulados | Equivalência incorreta por semelhança | Similaridade pode apoiar a busca |
| Políticas completas por categoria | Regras explícitas por família | Exige levantamento amplo de atributos | Cobertura inicial limitada | Excede os dados disponíveis na primeira versão |
| Avaliação do lote por evidências | Decisão explicável e abstenção | Maior custo de comparação | Mais casos inconclusivos em dados incompletos | Escolhida |

## Decisão e justificativa

A avaliação global usa evidência positiva e permite abstenção quando os dados deixam alternativas plausíveis.

1. Ler o lote completo antes da primeira escrita. Manter a posição original e separar registros inválidos. Construir uma representação comparável dos registros válidos e da fotografia do catálogo. Conservar o texto original para cadastro/apresentação. Aplicar trim, caixa independente de locale, condensação de espaços e comparação sem diacríticos em descrições de produto, preservando sinais com significado comercial, separadores decimais, unidades e identificadores de modelo. Tratar pontuação, unidades explícitas e aliases conhecidos por regras localizadas e testadas. Proteger identificadores cuja grafia seja significativa. Marca pode usar aliases conhecidos e forma comparável própria. Categoria auxilia na busca. Para vendedor, aplicar exclusivamente RF-10, com trim e comparação de caixa.
2. Identificar evidências com funções puras e regras pequenas acompanhadas de exemplos aprovados. Começar por tipo de produto, designação comercial ou modelo identificável e qualificadores explícitos (por exemplo, Pro, capacidade ou medida com unidade). Marca declarada e marca inequívoca no nome podem corroborar a identidade. Categoria e similaridade textual ajudam a recuperar candidatos. A confirmação exige evidência na granularidade comercial do catálogo. A igualdade de descrições específicas normalizadas pode sustentar MATCH quando os atributos são compatíveis, o candidato é único e a evidência disponível afasta conflitos e variantes indistinguíveis. Isso vale também para um catálogo sem identificação completa de SKU. Modelo compartilhado entre um aparelho e sua capa exige checar o tipo do item oferecido.
3. Na primeira versão, avaliar todos os produtos e os demais registros válidos do lote. Índices em memória podem acelerar comparações que preservem candidatos. Procurar evidência de família mesmo com diferenças de grafia, marca ausente ou nomenclatura traduzida. Usar aliases explicados e testados quando a equivalência da grafia for conhecida. Preservar como plausível a alternativa cujo modelo ou tipo permanece duvidoso. Ausência de correspondência textual, número sem unidade, digitação desconhecida ou ausência de candidatos em um índice estreito não autorizam NEW.
4. Comparar evidência observada dos dois lados. Conflito explícito de modelo, tipo ou variante comercial pode descartar um candidato quando os fatos são confiáveis. Atributo ausente é desconhecido. Se houver variantes no lote, avaliar cada descrição frente às distinções reveladas. O nome base só identifica a versão base com evidência positiva (por exemplo, designação comercial confirmada em um exemplo aprovado).
5. **MATCH** quando um único produto é confirmado por identidade específica, os fatos relevantes são compatíveis e as demais alternativas plausíveis foram descartadas. **NEW** quando a oferta identifica um produto específico e cada possível equivalente cadastrado foi descartado. **INCONCLUSIVO** para informações genéricas, candidato ainda plausível, conflito de evidências não resolvido ou duas linhas canônicas igualmente compatíveis. Manter códigos de motivo como `GENERIC_DESCRIPTION`, `AMBIGUOUS_VARIANT` e `CONFLICTING_EVIDENCE`; no retorno, explicar apenas o que a origem pode corrigir. Nunca usar a ordem, o menor ID, a similaridade textual ou o vendedor como desempate.
6. Entre ofertas de um produto novo, só compartilhar destino se houver evidência positiva de uma mesma identidade na granularidade comercial disponível, consistente para **todas** as integrantes. A compatibilidade de A com B e de B com C não implica equivalência entre A e C. Uma oferta genérica não une grupos confirmados. Escolher um representante válido e específico por regra estável (mais atributos corroborados, depois ordem lexical da tripla original); usar a tripla de uma única oferta sem sintetizar atributos conflitantes. Validar que esse representante preserva a evidência de identidade necessária à reimportação. Se as alternativas específicas forem incompatíveis e a identidade continuar incerta, abster-se.
7. Fixar as decisões do lote antes de materializar os destinos. Processar as ocorrências em ordem original para preservar a grafia do primeiro vínculo confirmado. Somente a ocorrência que confirma em commit a criação do produto recebe NEW. As demais ocorrências do grupo recebem MATCH após confirmar seu vínculo. Em falha com rollback, a ocorrência recebe PROCESSING_ERROR, o destino permanece sem materialização e outra ocorrência válida pode criá-lo.

### Normalização de polegadas

Com a mesma quantidade e unidade explícita, tratar como equivalentes `12.9"`, `12.9”`, `12.9″`, `12.9''`, `12.9 polegadas`, `12.9 inch` e `12.9 inches`, em contexto de medida. Preservar os valores originais e o significado do decimal. Testes parametrizados devem cobrir essas formas, quantidades distintas como 12.9 e 129, medidas em pés e casos sem unidade. Uma medida sem unidade mantém essa informação desconhecida e segue as regras de INCONCLUSIVO quando a unidade for necessária para distinguir variantes. O escopo é a equivalência explícita de grafias de polegada.

### Resolução progressiva

A confirmação de um cadastro existente admite uma descrição normalizada exata com marca declarada coincidente, presente no nome, tipo de produto e medida explícita. A composição precisa identificar um candidato único após a avaliação de conflitos e variantes no catálogo e no lote. Essa evidência por comparação com um cadastro existente não é suficiente para criar um produto novo.

Para criar um produto, a designação composta precisa de corroboração positiva, como marca declarada presente no nome, evidência de modelo, qualificador discriminante ou fato aprovado. Termos genéricos como “sem fio” não acrescentam identidade. A comparação só descarta variedades por medidas quando há valores explícitos e comparáveis de cada lado. Conjuntos de medidas diferentes ou qualificadores parcialmente coincidentes podem refletir informação ausente. A transposição adjacente em um código comercial, com marca e termos de família coincidentes, recupera um candidato plausível. Quando um atributo ausente é identificável, o motivo informa apenas seu nome seguro.

`Name` é a evidência principal. `Brand` e `Category` corroboram a descrição e ajudam a recuperar candidatos. Ausência de marca ou categoria representa informação desconhecida. Uma divergência isolada de categoria permite MATCH quando a identidade pelo nome é suficiente. Marcas explicitamente conflitantes exigem cautela mesmo com nomes iguais. Em MATCH, os atributos canônicos são preservados.

A busca recupera uma palavra lexical com uma única substituição, inserção, remoção ou transposição adjacente quando os demais termos coincidem. A regra reduz o risco de duplicatas por erros pequenos, inclusive sem código de modelo. A semelhança só gera um candidato plausível. Se ofertas equivalentes produzirem decisões de destino diferentes, suas escritas ficam suspensas.

O `ProductMatcher` normaliza o catálogo e o lote, extrai suas evidências e indexa os produtos pela descrição normalizada. Para cada oferta, prepara um `ProductMatchContext` imutável que referencia as evidências do catálogo e do lote. A recuperação completa de candidatos só ocorre quando uma etapa precisa dela. O orquestrador declara a cadeia em código Kotlin, na ordem abaixo.

1. **`ExactMatchHandler`** confirma um único cadastro pela descrição normalizada, com evidência suficiente e sem conflitos que impeçam a confirmação. Verifica candidatos concorrentes e as relações do lote antes de decidir.
2. **`EvidenceMatchHandler`** recupera e compara candidatos por indícios de família, fragmentos de designação ou modelo corroborado por marca ou categoria. Confirma apenas quando há uma equivalência demonstrada e nenhuma alternativa plausível ou relação impeditiva no lote. A troca local de posição entre marca declarada e modelo continua sujeita à compatibilidade da descrição, dos qualificadores e das medidas.
3. **`AmbiguityHandler`** encerra o caso como INCONCLUSIVO quando a descrição é insuficiente, há relações incompatíveis no lote ou permanecem alternativas plausíveis no catálogo. Usa o nome seguro do atributo diferenciador quando ele é identificável. Quando uma variante conhecida torna o nome base ambíguo, CA-17 fornece a designação aprovada por `ApprovedIdentityFacts`.
4. **`NewProductHandler`** exige designação específica e evidência positiva no grupo de ofertas equivalentes. Se a criação for confirmada como destino, escolhe o representante pela regra estável aprovada. Evidência insuficiente produz INCONCLUSIVO.

Um handler que retorna sem decisão passa o contexto para o próximo. Uma confirmação ou abstenção encerra a cadeia daquela oferta. Depois, o orquestrador compara as decisões preliminares das ofertas equivalentes e torna inconclusivas as confirmações divergentes. A classificação final de uma ocorrência continua dependendo do efeito confirmado em commit.

```mermaid
flowchart TD
    P[Preparar evidências do lote e índice do catálogo] --> X{ExactMatchHandler: candidato único sem bloqueios?}
    X -->|Sem decisão| E{EvidenceMatchHandler: evidência confirma candidato único?}
    E -->|Sem decisão| A{AmbiguityHandler: descrição insuficiente ou ambiguidade?}
    A -->|Sem decisão| N{NewProductHandler: há evidência para criação?}
    X -->|Confirma existente| V[Validar decisões entre ofertas equivalentes]
    E -->|Confirma existente| V
    N -->|Confirma novo| V
    A -->|Abstenção| I[INCONCLUSIVO]
    N -->|Evidência insuficiente| I
    V -->|Decisões divergentes| I
    V -->|Decisões coerentes| D[Resolução para persistência]
```

Comparar todas as evidências para cada oferta simplificaria a ordem de execução, ao custo de repetir comparações quando a identidade exata já é confiável. Aceitar apenas igualdade normalizada reduziria o custo, mas perderia variantes e grafias que precisam de avaliação. A via progressiva usa a consulta exata com verificação de alternativas e reserva a recuperação completa para os demais casos. A busca por indícios ainda pode perder grafias muito divergentes. A varredura de alternativas e a comparação do lote continuam tendo custo mesmo quando a via exata resolve a maioria das ofertas.

## Consequências

### Positivas

A abordagem favorece precisão e expõe motivos de abstenção. Uma variante revelada em outro lote não dispara fusão, retificação ou enriquecimento retroativo.

### Negativas

Para n ofertas e m produtos, a varredura de candidatos tem custo da ordem de O(n × m). A comparação das ofertas pode crescer quadraticamente, e as verificações par a par dentro dos grupos equivalentes acrescentam custo. A avaliação de acurácia exige uma amostra rotulada.

## Riscos e mitigações

Medir latência e memória antes de estreitar a busca. Derivar regras reutilizáveis por tipo de evidência e testá-las com exemplos sintéticos além da amostra. O Galaxy S23 real não informa capacidade. Os cenários de 128 GB e 256 GB exercitam variantes conhecidas e preservam INCONCLUSIVO quando falta o atributo diferenciador.

## Validação

| Evidência | Expectativa funcional |
|---|---|
| Mesmo tipo, modelo e capacidade comprovados, só muda a grafia dos espaços | MATCH com candidato único confirmado. |
| Mesmo modelo com 128 GB e 256 GB declarados como variantes distintas | Preservar produtos distintos. Um registro específico sem equivalente pode ser NEW. |
| “Modelo X” e “Modelo X Pro”, sem evidência de que o primeiro identifica a versão base | Genérico INCONCLUSIVO. Com a versão base comercialmente confirmada e ambas as variantes novas, dois produtos. Repetir nas duas ordens. |
| Celular versus capa para o mesmo modelo | A referência ao celular no nome da capa não une os produtos. |
| Registro genérico e catálogo sem candidato | INCONCLUSIVO, inclusive em catálogo vazio. |
| Duas linhas preexistentes compatíveis com a mesma identidade | INCONCLUSIVO. Preservar ambas. |

T016 verifica o domínio e T017 inclui as permutações e abstenções no fluxo HTTP com SQLite. Os testes isolados cobrem as quatro responsabilidades, a ordem da cadeia e a interrupção após confirmação ou abstenção.

## Critérios para reavaliação

Reavaliar a busca com as medições de latência e memória e o comportamento observado de abstenção. Como evolução, avaliar Produto–SKU–Oferta para distinguir o produto comercial de suas variantes e ofertas, GTIN/EAN confiáveis e enriquecimento de atributos assistido por IA com validação das evidências.
