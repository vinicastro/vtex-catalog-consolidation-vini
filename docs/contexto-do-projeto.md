# Contexto do Projeto — Catalog Consolidation

## 1. Objetivo

Esta aplicação faz parte do ecossistema de um marketplace e tem como principal responsabilidade consolidar informações de produtos recebidas de diferentes vendedores em um catálogo compartilhado.

O marketplace possui um catálogo de produtos previamente cadastrados e precisa incorporar os produtos oferecidos por novos vendedores.

Como diferentes vendedores podem representar o mesmo produto utilizando descrições distintas, a aplicação deve identificar produtos equivalentes, evitando cadastros duplicados e preservando as associações entre produtos e vendedores.

## 2. Responsabilidades funcionais

A aplicação deverá:

1. Receber arquivos contendo produtos de diferentes vendedores.
2. Preparar as informações recebidas para identificação de produtos equivalentes, considerando possíveis variações de escrita.
3. Confrontar os registros recebidos com o catálogo existente.
4. Identificar produtos já cadastrados e produtos que precisam ser incluídos no catálogo.
5. Associar cada produto recebido ao vendedor correspondente, sem criar associações duplicadas.
6. Preservar a integridade e a consistência dos dados durante as operações de importação.

**Decisão proposta:** distinguir três resultados para a identificação de produtos:

- **Existente:** há evidências suficientes de equivalência com um produto cadastrado.
- **Novo:** há evidências suficientes para tratar o produto como distinto dos existentes.
- **Inconclusivo:** as informações disponíveis não permitem uma decisão segura.

O comportamento dos registros inconclusivos será detalhado durante a clarificação dos requisitos.

## 3. Dados de entrada

A aplicação recebe um arquivo JSON contendo registros de produtos de múltiplos vendedores.

Exemplo ilustrativo:

```json
[
  {
    "Id": "a1b2c3d4-e5f6-4a5b-8c9d-0e1f2a3b4c5d",
    "SellerName": "MegaStore",
    "Name": "Smartphone Galaxy S23",
    "Brand": "Samsung",
    "Category": "Electronics"
  },
  {
    "Id": "b2c3d4e5-f6a7-4b5c-9d0e-1f2a3b4c5d6e",
    "SellerName": "TechWorld",
    "Name": "iPhone 15 Pro",
    "Brand": "Apple",
    "Category": "Electronics"
  }
]
```

O arquivo pode conter produtos equivalentes com descrições idênticas ou diferentes.

O significado e as garantias de unicidade do campo `Id` precisam ser confirmados antes da implementação.

## 4. Persistência

A aplicação recebe um banco SQLite previamente populado com produtos.

O modelo disponibilizado possui duas tabelas conceituais:

- **Product:** representa os produtos do catálogo compartilhado.
- **SellerProduct:** representa as associações entre produtos e vendedores.

Um produto equivalente a outro já cadastrado não deve gerar uma nova linha na tabela `Product`.

É necessário preservar a associação do produto com cada vendedor correspondente.

A estrutura do banco poderá ser alterada quando houver justificativa técnica.

## 5. Identidade dos vendedores

O arquivo contém `SellerName`, mas não disponibiliza um identificador externo estável de vendedor.

**Hipótese inicial:** no escopo do desafio, consideraremos o nome do vendedor como identificador de sua identidade comercial.

Essa hipótese possui limitações:

- Vendedores diferentes podem possuir nomes iguais.
- Um mesmo vendedor pode ser representado por grafias diferentes.
- Erros de digitação podem prejudicar a identificação.

Para um ambiente de produção, seria recomendável utilizar um identificador estável de vendedor disponibilizado pela integração de origem.

## 6. Identificação de produtos equivalentes

A identificação deverá considerar que os dados recebidos podem apresentar diferenças de formatação, nomenclatura e preenchimento.

Atributos ausentes não representam necessariamente atributos conflitantes.

Por outro lado, diferenças em características relevantes, como modelo e capacidade, podem representar produtos distintos mesmo quando as descrições são muito semelhantes.

Exemplos de situações a considerar:

- Diferenças de caixa, espaços e pontuação.
- Erros de digitação.
- Marca ausente ou representada no nome.
- Modelos semelhantes, porém diferentes.
- Variantes de capacidade ou outras características comerciais.
- Múltiplos candidatos potencialmente equivalentes.

O algoritmo de identificação, os critérios de confiança e os comportamentos inconclusivos ainda serão definidos.

## 7. Idempotência e integridade

A reimportação de um mesmo arquivo não deve produzir produtos ou associações duplicadas.

Essa propriedade também deve ser observada quando arquivos diferentes contiverem informações sobre produtos ou associações já existentes.

O comportamento de reprocessamento deverá considerar possíveis mudanças legítimas no catálogo entre duas execuções, incluindo decisões posteriores de revisão.

As regras de unicidade, os limites transacionais e o tratamento de falhas serão definidos nas etapas de especificação e planejamento.

## 8. Origem da importação e segurança

O arquivo contém registros pertencentes a diferentes vendedores.

**Hipótese arquitetural:** consideraremos que o lote foi previamente reunido por outra parte do ecossistema do marketplace, independentemente de sua implementação.

O mecanismo de entrada da aplicação ainda será definido.

A autenticação e a autorização do serviço chamador deverão ser consideradas na arquitetura, mas a implementação de um provedor de identidade não faz parte do objetivo principal deste desafio.

Os contratos externos não devem expor desnecessariamente informações internas da persistência ou dados de outros participantes do marketplace.

A ausência de autenticação implementada, caso adotada para simplificar o exercício, será explicitamente documentada como limitação.

## 9. Questões ainda não resolvidas

As seguintes decisões serão discutidas durante a especificação, clarificação e planejamento:

- Critérios suficientes para considerar dois registros o mesmo produto.
- Estratégia de tratamento de erros de digitação e descrições incompletas.
- Tratamento de múltiplos candidatos e casos inconclusivos.
- Identidade de vendedores e garantias de unicidade.
- Garantias e semântica dos identificadores de entrada.
- Comportamento diante de registros inválidos ou falhas parciais de importação.
- Política de atualização dos atributos de produtos existentes.
- Limites transacionais e estratégia de reprocessamento.
- Contrato de entrada e retorno da operação.
- Necessidade de processamento síncrono ou assíncrono.
- Avaliação de mecanismos de matching determinísticos e baseados em IA.

## 10. Princípio orientador

O objetivo principal é demonstrar compreensão do problema, decisões técnicas justificáveis e uma implementação correta e verificável.

Serão priorizados mecanismos simples, testáveis e adequados aos requisitos observados.

Soluções mais complexas, incluindo modelos de IA, mensageria e revisão humana, serão avaliadas conforme seu benefício, custo e impacto sobre a confiabilidade da solução.
