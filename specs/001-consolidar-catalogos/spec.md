# Especificação funcional — Consolidação de Catálogos de Produtos

**Funcionalidade** 001 · **Criação** 2026-12-05 · **Estado** Rascunho para Clarify

O marketplace precisa incorporar ofertas de vários vendedores a um catálogo compartilhado. O resultado de interesse é poder identificar cada produto e seus vendedores, inclusive quando as descrições recebidas diferem das já cadastradas. A base desta especificação é o [contexto do projeto](../../docs/contexto-do-projeto.md), com as garantias de integridade e validação da [Constituição](../../.specify/memory/constitution.md).

## Cenários de uso e testes de aceite

Nos exemplos, A e B designam vendedores que o negócio reconhece como distintos. Os exemplos de produtos equivalentes ou distintos pressupõem essa relação conhecida por quem verifica o resultado. Eles permitem conferir os efeitos da importação sem antecipar como a aplicação decidirá a identidade em dados reais.

### História 1 — Incorporar ofertas ao catálogo compartilhado (P1)

Quem mantém o catálogo precisa cadastrar um produto novo uma vez e encontrar todos os vendedores que o oferecem. Esta é a finalidade principal da importação. Para verificá-la isoladamente, compare os produtos e seus respectivos vendedores antes e depois de importar um arquivo conhecido.

| Caso | Dado | Quando | Então |
|---|---|---|---|
| CA-01 | O catálogo contém P, oferecido por A. Q é distinto de todos os produtos cadastrados. | Um arquivo válido traz P de B com outra grafia equivalente e Q de A. | P mantém seu cadastro e passa a ter A e B. Q ganha um cadastro com A. O catálogo cresce em exatamente um produto. |
| CA-02 | Q ainda está ausente do catálogo. | Um único arquivo traz Q duas vezes de A e uma vez de B. | Há um único Q, um vínculo Q–A e um vínculo Q–B. |
| CA-03 | Duas variantes com descrições muito semelhantes são produtos distintos segundo o negócio. | O arquivo traz ambas e a distinção está comprovada pelos critérios aprovados. | Cada variante mantém seu próprio cadastro e apenas os vínculos que correspondem aos seus vendedores. |

### História 2 — Reprocessar ofertas conhecidas (P1)

Quem envia arquivos pode repetir ofertas já incorporadas. A repetição precisa preservar o catálogo. O teste pode partir de um catálogo com produtos e vínculos conhecidos.

| Caso | Dado | Quando | Então |
|---|---|---|---|
| CA-04 | Um arquivo foi incorporado e o catálogo não sofreu alterações desde então. | O mesmo arquivo é importado novamente. | O conjunto de produtos e de pares produto–vendedor é idêntico ao anterior, com a mesma quantidade de cadastros e vínculos. |
| CA-05 | P já está associado a A. | Outro arquivo traz novamente P de A e também P de B, cujo vínculo é novo. | P continua único. O único acréscimo é o vínculo P–B. |

### História 3 — Proteger o catálogo diante de incerteza ou falha (P1)

Uma associação incorreta atribui uma oferta ao produto errado. Para verificar a proteção, use um catálogo conhecido e examine os vínculos após cada tentativa abaixo.

| Caso | Dado | Quando | Então |
|---|---|---|---|
| CA-06 | Um registro omite a marca e tem descrição parecida com a de dois produtos cadastrados. | As informações disponíveis são insuficientes para distinguir os candidatos. | A ausência da marca, isoladamente, não prova conflito. A semelhança textual, isoladamente, não autoriza vincular a oferta a qualquer candidato. O destino do registro depende de D-02. |
| CA-07 | Um arquivo contém um registro válido e outro que viola uma regra de entrada aprovada. | A aplicação recebe o arquivo. | O registro inválido não altera o catálogo. É possível identificar a categoria da falha e localizar a operação ou o registro afetado. O efeito sobre o registro válido depende de D-03. |
| CA-08 | Uma falha interrompe uma importação. | São examinados os dados resultantes e o diagnóstico da operação. | Todo vínculo existente aponta para um produto existente e para o vendedor correspondente. A falha pode ser localizada sem revelar credenciais, a entrada integral ou dados alheios desnecessários. |

### Casos de borda

Homônimos e variações de grafia de um vendedor podem alterar o resultado de CA-02 e CA-05. A repetição de CA-04 após uma correção legítima do catálogo requer uma expectativa específica. As decisões D-01 e D-03 registram essas duas lacunas.

## Requisitos

### Requisitos funcionais confirmados

| ID | Comportamento exigido | Aceite |
|---|---|---|
| RF-01 | Receber arquivo JSON com produtos de múltiplos vendedores e considerar o vendedor de cada registro. | CA-01, CA-02 |
| RF-02 | Preparar as informações para comparação com o catálogo, considerando variações de escrita. Reutilizar o produto quando houver equivalência confirmada. | CA-01 |
| RF-03 | Cadastrar uma única vez cada produto confirmado como novo e preservar a distinção entre produtos comprovadamente diferentes. | CA-01, CA-02, CA-03 |
| RF-04 | Associar o produto a cada vendedor correspondente, preservar os vínculos existentes e evitar vínculos repetidos. | CA-01, CA-02, CA-05 |
| RF-05 | Evitar duplicação de produtos e vínculos quando uma oferta se repetir no arquivo, na reimportação ou em outro arquivo. | CA-02, CA-04, CA-05 |
| RF-06 | Exigir evidência de identidade além da semelhança textual e distinguir informação ausente de evidência de conflito. | CA-03, CA-06 |
| RF-07 | Validar a entrada antes de permitir que o registro altere o catálogo e preservar a integridade dos vínculos em caso de falha. | CA-07, CA-08 |
| RF-08 | Informar a categoria e o contexto necessário para localizar a falha, protegendo dados de outros participantes e detalhes internos desnecessários. Os diagnósticos registrados devem omitir credenciais, tokens e entradas integrais. | CA-07, CA-08 |

### Entidades principais

- **Arquivo de importação** reúne registros que podem pertencer a vendedores distintos.
- **Registro recebido** descreve um produto oferecido por um vendedor. A interpretação de `Id` está pendente.
- **Produto do catálogo** representa um produto compartilhado que pode aparecer sob diferentes descrições.
- **Vendedor e vínculo produto–vendedor** representam quem oferece o produto e sua associação ao cadastro compartilhado.

## Critérios de sucesso

| ID | Resultado mensurável nos cenários de aceite |
|---|---|
| CS-01 | Em CA-01 e CA-02, a diferença entre os conjuntos esperado e observado de pares produto–vendedor é vazia, e cada par aparece uma única vez. |
| CS-02 | Em CA-04, a reimportação acrescenta zero produtos e zero vínculos. Em CA-05, acrescenta zero produtos e exatamente um vínculo. |
| CS-03 | Em CA-03, zero fusões entre as variantes distintas. Em CA-06, zero associações a candidatos sustentadas apenas pela semelhança textual. |
| CS-04 | Em CA-07 e CA-08, quem investiga consegue localizar a falha e reconhecer sua categoria. Há zero alterações atribuíveis ao registro inválido e zero vínculos órfãos. |

## Hipóteses e dependências

- **H-01 — Identidade do vendedor.** O contexto propõe usar `SellerName` como identidade comercial no desafio. Os testes dependem de saber quem são A e B. Usar o nome como chave ainda exige confirmação.
- **H-02 — Origem do arquivo.** O contexto supõe que outro participante do marketplace reuniu os registros. Os critérios de aceite dependem apenas de receber o arquivo com a indicação do vendedor de cada registro.
- **Dependência confirmada.** O catálogo já contém produtos. Para verificar equivalência e conflito em entradas reais, os responsáveis pelo negócio precisam aprovar exemplos com resultados esperados.

## Decisões pendentes para Clarify

| ID | Questões para decisão humana | Efeito sobre o aceite |
|---|---|---|
| D-01 — Identificadores | O que `Id` identifica, em qual escopo é único e é estável entre arquivos? Como distinguir vendedores homônimos ou reconhecer grafias diferentes de um mesmo vendedor? | Determina quando dois registros representam o mesmo vínculo em CA-02, CA-04 e CA-05. |
| D-02 — Equivalência e conflito | Que evidências bastam para confirmar equivalência ou distinção diante de erros de grafia, atributos ausentes, variantes ou múltiplos candidatos? O contexto propõe os resultados *existente*, *novo* e *inconclusivo*. Essa classificação deve ser adotada? Que efeito um caso inconclusivo tem no catálogo e o que o solicitante deve saber? | Permite validar exemplos reais em CA-01, CA-03 e CA-06 e completar o resultado esperado de CA-06. |
| D-03 — Falhas e reprocessamento | Quais campos e valores tornam um registro inválido? Quais alterações podem permanecer após falha parcial? Quando outras entradas podem prosseguir? Após uma correção ou revisão legítima, o que deve ser preservado ou atualizado na reimportação? | Completa os resultados esperados de CA-04, CA-07 e CA-08 sob essas condições. |
| D-04 — Contrato e acesso | Quem pode enviar arquivos e consultar resultados? Quais informações devem ser comunicadas, a quem e em que momento? Quais atributos existentes podem ser atualizados? | Define os limites de exposição de RF-08 e o efeito sobre os atributos de um produto já cadastrado em CA-01. |

A escolha do algoritmo e do mecanismo de entrada e as decisões técnicas sobre persistência pertencem ao planejamento, após a clarificação do comportamento.
