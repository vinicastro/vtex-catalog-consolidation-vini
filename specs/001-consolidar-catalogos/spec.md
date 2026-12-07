# Especificação funcional — Consolidação de Catálogos de Produtos

**Funcionalidade** 001 · **Criação** 2026-12-05 · **Estado** Clarificação concluída · pronta para revisão

O marketplace precisa incorporar ofertas de vários vendedores a um catálogo compartilhado. O resultado de interesse é poder identificar cada produto e seus vendedores, inclusive quando as descrições recebidas diferem das já cadastradas. A base desta especificação é o [contexto do projeto](../../docs/contexto-do-projeto.md), com as garantias de integridade e validação da [Constituição](../../.specify/memory/constitution.md).

## Esclarecimentos

### Sessão de 2026-12-05

- D-02 · Como tratar uma oferta compatível com vários candidatos quando faltam atributos para distingui-los? → Classificar o registro como `INCONCLUSIVO`, preservar produtos e vínculos e comunicar a insuficiência de dados à origem para permitir correção e reenvio. A primeira versão dispensa fluxo de revisão humana.
- D-02 · Um candidato único permite confirmar a equivalência quando falta um atributo conhecido por distinguir variantes? → O resultado é `INCONCLUSIVO`. O registro preserva produtos e vínculos, e a origem pode complementar os dados e reenviar a oferta.
- D-01 · Que garantia a origem oferece sobre `Id` entre arquivos? → O contrato e a amostra disponível não estabelecem estabilidade ou unicidade. O valor pode auxiliar na rastreabilidade. A identidade do produto e da oferta e a idempotência da importação exigem evidências independentes de `Id`.
- D-01 · Como reconhecer o mesmo vendedor pelo `SellerName`? → Comparar os nomes ignorando apenas maiúsculas, minúsculas e espaços nas extremidades. Nomes iguais nessa comparação identificam o mesmo vendedor. O vínculo conserva como nome de apresentação a grafia recebida na sua criação.
- D-03 · Como tratar um lote legível que contém registros válidos e inválidos? → Processar os válidos e comunicar cada rejeição com seu motivo. Cada registro deve preservar a consistência entre produto e vínculo. Um JSON malformado que impeça a leitura do lote pode ser rejeitado integralmente.

### Segunda rodada de 2026-12-05

- D-02 · Que evidência permite classificar uma oferta válida? → `MATCH` exige confirmação de um único candidato. `NEW` exige uma descrição suficientemente específica e nenhum candidato plausível restante. A descrição genérica ou a equivalência ainda incerta resulta em `INCONCLUSIVO`. As decisões usam as evidências disponíveis, sem exigir políticas completas por família.
- D-02 · Como classificar uma oferta quando outro registro do lote revela uma variante? → Considerar as evidências relevantes de todo o lote. Um nome comercial que identifica a versão base pode sustentá-la como produto distinto. Uma descrição compatível com várias versões permanece `INCONCLUSIVO`.
- D-03 · Quais campos permitem aceitar um registro para avaliação? → Exigir `SellerName` e `Name` textuais e preenchidos. `Brand`, `Category` e `Id` são opcionais. A aplicação valida cada registro recebido. Uma oferta estruturalmente válida pode ter resultado `INCONCLUSIVO`.
- D-03/D-04 · O que uma reimportação pode alterar quando a oferta ainda corresponde ao mesmo produto? → Em `MATCH`, preservar `Name`, `Brand` e `Category` e garantir um único vínculo com o vendedor. Em `NEW`, os atributos validados podem compor o cadastro inicial. Para rastrear cada registro, usar o identificador da importação e sua posição no arquivo.
- D-04 · Quem pode importar e receber o resultado? → A integração autorizada do marketplace reúne e envia as ofertas e recebe apenas seus próprios resultados. O retorno identifica a importação e traz, por registro, a posição original, a classificação e o motivo quando aplicável. A autenticação e a autorização dependem de controles externos.

## Cenários de uso e testes de aceite

A validação manual da integração acrescentou um resumo do lote e uma visão opcional restrita às ocorrências que precisam de atenção. Os totais de produtos e vínculos são derivados de gravações confirmadas. [Contrato HTTP](contracts/importacao.md)

Uma descrição exata com marca, tipo e medida explícita pode confirmar um cadastro existente sem código de modelo, desde que as demais evidências sustentem uma identidade única. A criação continua exigindo evidência suficiente por si só. Em registros inválidos, a origem pode receber o nome e o identificador que forem individualmente válidos e seguros.

Nos exemplos, A e B designam vendedores que o negócio reconhece como distintos. Os exemplos de produtos equivalentes ou distintos pressupõem essa relação conhecida por quem verifica o resultado. Eles permitem conferir os efeitos da importação sem antecipar como a aplicação decidirá a identidade em dados reais.

### História 1 — Incorporar ofertas ao catálogo compartilhado (P1)

Quem mantém o catálogo precisa cadastrar um produto novo uma vez e encontrar todos os vendedores que o oferecem. Esta é a finalidade principal da importação. Para verificá-la isoladamente, compare os produtos e seus respectivos vendedores antes e depois de importar um arquivo conhecido.

| Caso | Dado | Quando | Então |
|---|---|---|---|
| CA-01 | O catálogo contém apenas P, um celular de 128 GB oferecido por A. Neste exemplo, marca, modelo e capacidade identificam a variante, sem outra incerteza conhecida. | B oferece essa mesma variante com outra grafia. A oferece Q, do mesmo modelo com 256 GB, capacidade que distingue Q de P. | A oferta de B recebe `MATCH` com P e acrescenta o vínculo P–B. A oferta de Q recebe `NEW` e cria um produto com o vínculo Q–A. O vínculo P–A é preservado. |
| CA-02 | Q ainda está ausente do catálogo. | Um único arquivo traz Q duas vezes de A e uma vez de B. | Há um único Q, um vínculo Q–A e um vínculo Q–B. |
| CA-03 | Duas variantes com descrições muito semelhantes são produtos distintos segundo o negócio. | O arquivo traz ambas e a distinção está comprovada pelos critérios aprovados. | Cada variante mantém seu próprio cadastro e apenas os vínculos que correspondem aos seus vendedores. |
| CA-12 | P já está vinculado a `MegaStore`. | Chegam três registros de P com `SellerName` igual a `"MEGASTORE"`, `" MegaStore"` e `"MegaStore "`, respectivamente. | Há um único vínculo de P com esse vendedor. O vínculo continua exibindo `MegaStore`, grafia recebida quando foi criado. Se `MEGASTORE` tivesse sido importado primeiro, o mesmo vínculo exibiria `MEGASTORE`. |
| CA-13 | P já está vinculado a `MegaStore`. | Chegam registros de P com os nomes `Mega Store` e `MegaStroe`. | Há três vendedores e três vínculos com P. O espaço interno e a troca de letras distinguem os nomes. |

### História 2 — Reprocessar ofertas conhecidas (P1)

Quem envia arquivos pode repetir ofertas já incorporadas. A repetição precisa preservar o catálogo. O teste pode partir de um catálogo com produtos e vínculos conhecidos.

| Caso | Dado | Quando | Então |
|---|---|---|---|
| CA-04 | Um arquivo foi incorporado e o catálogo não sofreu alterações desde então. | O mesmo arquivo é importado novamente. | O conjunto de produtos e de pares produto–vendedor é idêntico ao anterior, com a mesma quantidade de cadastros e vínculos. |
| CA-05 | P já está associado a A. | Outro arquivo traz novamente P de A com um `Id` diferente do anterior e também P de B, cujo vínculo é novo. | P continua único. O único acréscimo é o vínculo P–B. |
| CA-11 | Dois vendedores identificados oferecem produtos comprovadamente distintos e novos. | Os dois registros do arquivo trazem o mesmo `Id`. | Cada produto recebe um cadastro e um vínculo com seu respectivo vendedor. A coincidência de `Id` não funde os produtos nem faz descartar uma das ofertas. |
| CA-21 | Após uma importação, o catálogo teve o `Name` corrigido, a `Brand` ajustada e a `Category` removida. O vínculo com o vendedor já existe. | A origem reenvia o arquivo com os valores antigos e a avaliação confirma `MATCH` com o mesmo produto. | O nome e a marca corrigidos permanecem, a categoria continua ausente e existe exatamente um vínculo com o vendedor. |

### História 3 — Proteger o catálogo diante de incerteza ou falha (P1)

Uma associação incorreta atribui uma oferta ao produto errado. Para verificar a proteção, use um catálogo conhecido e examine os vínculos após cada tentativa abaixo.

| Caso | Dado | Quando | Então |
|---|---|---|---|
| CA-06 | O catálogo contém versões de 128 GB e 256 GB do mesmo celular. Uma oferta válida omite a capacidade. | Ambas as versões são plausíveis e faltam dados para distinguir uma delas. | A origem consegue identificar o registro pelo resultado `INCONCLUSIVO` e saber que falta a capacidade, sem receber dados internos do catálogo ou detalhes de outros vendedores. Esse registro gera zero criações e zero modificações de produtos ou vínculos. |
| CA-07 | Um lote legível contém duas ofertas válidas de produtos comprovadamente novos e distintos e um registro de outro vendedor com `Name` composto apenas por espaços. | O lote é importado. | As duas ofertas válidas geram seus produtos e vínculos. O registro inválido gera zero alterações. A origem consegue identificar esse registro e o motivo da rejeição sem receber detalhes internos desnecessários. |
| CA-08 | Uma oferta válida exige cadastrar um produto e vinculá-lo ao vendedor. | A criação do vínculo falha. | O registro deixa zero novos produtos e zero novos vínculos. Os vínculos já existentes continuam íntegros. O diagnóstico identifica a categoria e a operação ou registro afetado, preservando os dados protegidos por RF-08. |
| CA-09 | A origem recebeu o resultado inconclusivo de CA-06 ou CA-10. | Em uma importação posterior, reenvia a oferta corrigida com evidência suficiente para confirmar uma única variante. | A oferta é reavaliada e associada à variante confirmada conforme RF-02 e RF-04, sem duplicar o produto ou o vínculo. |
| CA-10 | Apenas a versão de 128 GB de um celular está cadastrada. A capacidade distingue variantes desse modelo. | A oferta identifica a marca e o modelo, mas omite a capacidade. | A origem recebe `INCONCLUSIVO` e pode identificar e complementar o registro. A oferta gera zero criações e zero modificações de produtos ou vínculos. |
| CA-14 | O JSON está malformado e não pode ser interpretado como lote. | A importação rejeita o arquivo integralmente, como permitido por D-03. | A rejeição gera zero alterações no catálogo e a integração responsável recebe o identificador da importação e o motivo da rejeição no nível do arquivo. |
| CA-15 | Uma oferta válida descreve o produto apenas como “acessório eletrônico”. Não há candidato plausível no catálogo. | A descrição é avaliada para cadastro. | O registro recebe `INCONCLUSIVO` por falta de informação que identifique o produto. A origem pode complementar a descrição e reenviar. A oferta gera zero produtos e zero vínculos. |
| CA-16 | O catálogo ainda não contém a família X. A oferece “Modelo X”, descrição compatível com as versões base e Pro. B oferece “Modelo X Pro”, que identifica a variante Pro. | Importa-se o lote nas ordens A–B e B–A, cada vez a partir do mesmo catálogo inicial. | Nas duas ordens, A recebe `INCONCLUSIVO` e B recebe `NEW`. O único acréscimo é o produto Pro com o vínculo Pro–B. |
| CA-17 | O catálogo ainda não contém a família X. Há evidência confiável de que “Modelo X” é o nome comercial completo da versão base oferecida por A. “Modelo X Pro” identifica a versão distinta oferecida por B. | Repete-se a importação nas mesmas duas ordens, a partir do mesmo estado inicial. | Nas duas ordens, ambas as ofertas recebem `NEW`. São criados dois produtos distintos e exatamente os vínculos base–A e Pro–B. |
| CA-18 | Parte-se de um registro válido. | Em casos separados, substitui-se o registro por um valor JSON que não seja objeto ou testa-se cada obrigatório (`SellerName`, `Name`) ausente, `null`, vazio, só com espaços ou de tipo diferente de texto. | Em todos os casos, o registro é rejeitado antes da avaliação de identidade. A origem identifica a rejeição e seu motivo. O catálogo recebe zero alterações desse registro. |
| CA-19 | Uma oferta tem `SellerName` preenchido e `Name` igual a “acessório eletrônico”. | Para cada opcional (`Brand`, `Category`, `Id`), testa-se ausência, `null`, texto vazio e texto só com espaços, mantendo os demais opcionais ausentes. | A oferta passa pela validação estrutural em todos os casos. A descrição genérica resulta em `INCONCLUSIVO`, com zero criações de produtos e vínculos. |
| CA-20 | Uma oferta tem os dois obrigatórios válidos. | Em casos separados, informa-se um número, booleano, objeto ou lista em cada um dos três campos opcionais. | Cada caso rejeita o registro por tipo incompatível e preserva o catálogo. |
| CA-22 | Um lote tem três registros: o primeiro sem `Id`, os outros dois com o mesmo `Id`. O terceiro é rejeitado. | O mesmo arquivo é enviado em duas importações distintas. | Nos resultados, cada ocorrência é localizada pela importação e pela posição original no arquivo. Em cada importação, o diagnóstico da rejeição remete à mesma referência que o resultado do terceiro registro. As seis ocorrências são distinguíveis. |
| CA-23 | A integração responsável envia um lote com resultados conhecidos de `MATCH`, `NEW`, `INCONCLUSIVO`, registro inválido e falha de processamento. | A integração recebe o resultado. | O retorno identifica a importação e a posição original de cada registro com sua classificação. Para os três últimos casos, informa o motivo correspondente. O conteúdo omite entidades internas, produtos candidatos, informações de outros lotes e detalhes desnecessários do catálogo global. |
| CA-24 | No ambiente com os controles externos previstos, uma integração autorizada envia um lote. | Verifica-se a entrega do resultado à responsável, a outra integração autorizada e a um solicitante sem autorização. | Apenas a responsável recebe o resultado. Os demais recebem zero informações da importação. |
| CA-25 | Um lote contém a oferta “Security Test Product” da referência local, com conteúdo suspeito em Brand, e ofertas válidas com identidade confirmada, incluindo uma marca com apóstrofo legítimo. | Importa-se o lote em uma cópia do catálogo e conferem-se retorno, tabelas e logs. | A oferta suspeita recebe `INVALID` com motivo seguro e zero novos produtos ou vínculos. As ofertas válidas são processadas. O esquema e os dados preexistentes são preservados, `integrity_check` retorna `ok`, `foreign_key_check` retorna zero violações e os logs omitem o conteúdo suspeito mesmo em erros. |

### Casos de borda

Empresas homônimas com o mesmo `SellerName` após a comparação de D-01 contam como um vendedor.

O nome exibido em cada vínculo depende da ordem da primeira importação que o cadastrou. O vínculo conserva essa primeira grafia e não oferece histórico das grafias equivalentes recebidas depois.

**D-02 — Ordem no lote.** Em CA-16 e CA-17, a ordem das ofertas preserva o mesmo conjunto final de produtos e vínculos. A grafia exibida para um vendedor segue a regra própria de CA-12.

**Limitação entre importações.** Uma variante descoberta em um lote posterior pode revelar ambiguidade em um produto já cadastrado. Qualquer fusão ou correção retroativa automática depende de regras específicas aprovadas. O planejamento deve considerar essa limitação.

## Requisitos

### Requisitos funcionais confirmados

| ID | Comportamento exigido | Aceite |
|---|---|---|
| RF-01 | Receber arquivo JSON com produtos de múltiplos vendedores e considerar o vendedor de cada registro. | CA-01, CA-02 |
| RF-02 | Considerar variações de escrita ao comparar a oferta com o catálogo. Classificar como `MATCH` e reutilizar o cadastro quando a evidência confirmar um único candidato e nenhum conflito relevante ou incerteza conhecida impedir a confirmação. Em `MATCH`, preservar `Name`, `Brand` e `Category`, inclusive campos ausentes. Garantir o vínculo com o vendedor, criando-o apenas se necessário. | CA-01, CA-05, CA-09, CA-21 |
| RF-03 | Classificar como `NEW` somente quando os dados forem suficientemente específicos para identificar o produto e nenhum candidato plausível restar após a avaliação. Cadastrar cada produto novo uma única vez e preservar a distinção entre variantes confirmadas. Os atributos recebidos e validados podem ser utilizados no cadastro inicial. | CA-01, CA-02, CA-03, CA-15 |
| RF-04 | Associar o produto a cada vendedor correspondente, preservar os vínculos existentes e evitar vínculos repetidos. | CA-01, CA-02, CA-05, CA-12, CA-13 |
| RF-05 | Evitar duplicação de produtos e vínculos no arquivo e entre importações mediante as regras de identidade aprovadas e a preservação da integridade dos dados persistidos. O `Id` isolado é insuficiente para identificar produto ou oferta e para garantir idempotência. | CA-02, CA-04, CA-05, CA-11 |
| RF-06 | Exigir evidência de identidade além da semelhança textual e distinguir informação ausente de evidência de conflito. | CA-03, CA-06 |
| RF-07 | Em um lote legível, validar cada registro antes de alterar o catálogo. Processar os válidos independentemente dos inválidos. Cada registro inválido gera zero alterações. Se a criação de um vínculo falhar, o produto novo desse registro não pode ficar parcialmente cadastrado. Um JSON malformado que impossibilite a leitura do lote admite rejeição integral. | CA-07, CA-08, CA-14 |
| RF-08 | Em resultados e diagnósticos por registro, usar como referência o identificador da importação e a posição original do registro no arquivo, mesmo com `Id` ausente ou repetido. Permitir à origem identificar cada registro rejeitado e seu motivo. Informar a categoria e o contexto necessário para localizar a falha, protegendo dados de outros participantes e detalhes internos desnecessários. Os diagnósticos registrados devem omitir credenciais, tokens e entradas integrais. | CA-07, CA-08, CA-14, CA-22 |
| RF-09 | Classificar como `INCONCLUSIVO` quando a descrição for genérica demais para identificar o produto ou quando a evidência disponível não permitir confirmar nem descartar candidatos plausíveis. Isso inclui o candidato único quando falta um atributo conhecido por distinguir variantes. A incerteza por si só não invalida a entrada. Preservar todos os produtos e vínculos e informar à origem qual registro foi afetado e o motivo da incerteza, indicando os atributos ausentes quando conhecidos, protegendo os dados internos do catálogo e de outros vendedores. Permitir correção e reenvio posterior. | CA-06, CA-09, CA-10, CA-15 |
| RF-10 | Usar `SellerName` como identificador comercial. Considerar o mesmo vendedor quando os nomes coincidirem ao ignorar apenas diferenças de caixa e espaços nas extremidades. Qualquer outra diferença distingue vendedores. A comparação exclui similaridade textual, correção de grafia e outras heurísticas. Preservar como nome de apresentação a grafia recebida ao criar o vínculo. Grafias equivalentes posteriores mantêm esse nome. | CA-12, CA-13 |
| RF-11 | Considerar as evidências relevantes do lote inteiro antes de concluir a identidade dos produtos. Quando um registro revelar uma variante da mesma família, distinguir a descrição genérica do nome comercial que identifica uma variante específica. A ausência de “Pro”, capacidade ou outro atributo, por si só, é insuficiente para identificar a versão base. | CA-16, CA-17 |
| RF-12 | A aplicação deve validar cada registro como objeto JSON, independentemente de eventual validação na origem. `SellerName` e `Name` devem ser textos com conteúdo além de espaços. A ausência do campo, `null`, texto vazio, só com espaços ou valor de outro tipo exige rejeição. Em `Brand`, `Category` e `Id`, ausência, `null` e texto em branco representam informação ausente. Qualquer outro valor fornecido deve ser texto. Entradas válidas seguem para avaliação de identidade, inclusive sem marca ou categoria. | CA-07, CA-18, CA-19, CA-20 |
| RF-13 | Aceitar lotes enviados pela integração autorizada do marketplace. Disponibilizar cada resultado exclusivamente à integração responsável pelo envio, conforme a autorização externa. | CA-23, CA-24 |
| RF-14 | Retornar o identificador da importação e, para cada registro interpretado, a posição original e a classificação. Distinguir `MATCH`, `NEW`, `INCONCLUSIVO`, registro inválido e falha de processamento. Informar o motivo de inconclusão, rejeição ou falha. Na rejeição integral de arquivo ilegível, informar o motivo no nível da importação. O retorno deve omitir entidades internas, candidatos, dados de outros lotes e detalhes desnecessários do catálogo global. | CA-14, CA-22, CA-23 |
| RF-15 | Validar a adequação comercial dos valores antes do matching. Rejeitar como `INVALID` o conteúdo de Brand da oferta “Security Test Product” da referência local e continuar processando os demais registros válidos. A validação deve aceitar pontuação legítima e se basear na adequação ao campo, com motivo seguro no resultado e sem registrar o valor suspeito. | CA-25 |

### Entidades principais

- **Arquivo de importação** reúne registros que podem pertencer a vendedores distintos.
- **Registro recebido** descreve um produto oferecido por um vendedor. O identificador da importação e a posição original no arquivo identificam essa ocorrência. O `Id` da origem é uma referência complementar opcional.
- **Produto do catálogo** representa um produto compartilhado que pode aparecer sob diferentes descrições.
- **Vendedor e vínculo produto–vendedor** representam quem oferece o produto e sua associação ao cadastro compartilhado.

## Critérios de sucesso

| ID | Resultado mensurável nos cenários de aceite |
|---|---|
| CS-01 | Em CA-01, CA-02, CA-12 e CA-13, a diferença entre os conjuntos esperado e observado de pares produto–vendedor é vazia, e cada par aparece uma única vez. Em CA-12, as três variações posteriores geram zero mudanças no nome exibido. |
| CS-02 | Em CA-04, a reimportação acrescenta zero produtos e zero vínculos. Em CA-05, acrescenta zero produtos e exatamente um vínculo apesar da mudança de `Id`. Em CA-11, há dois produtos distintos apesar do `Id` repetido, cada um com o vínculo esperado. |
| CS-03 | Em CA-03, zero fusões entre as variantes distintas. Em CA-06, CA-10 e CA-15, zero produtos ou vínculos criados ou modificados pelo registro inconclusivo. Em CA-09, após a confirmação, existe exatamente um vínculo entre o vendedor e a variante identificada. |
| CS-04 | Em CA-07, as duas ofertas válidas são incorporadas e a origem identifica o único registro rejeitado e seu motivo. Em CA-08, ficam zero produtos parciais e zero vínculos órfãos. Em CA-14, a rejeição integral gera zero alterações. |
| CS-05 | Ao inverter a ordem das ofertas, a diferença entre os conjuntos finais de produtos e vínculos é vazia em CA-16 e em CA-17. Aplicam-se os resultados individuais previstos em cada cenário. |
| CS-06 | Em CA-21, o reenvio produz zero alterações nos três atributos canônicos e zero vínculos adicionais. Em CA-22, cada referência corresponde a exatamente uma ocorrência, inclusive entre importações do mesmo arquivo. |
| CS-07 | Em CA-23, cada posição do lote tem um resultado identificável e as cinco classificações são distinguíveis. Em CA-24, nenhuma informação do lote é entregue a terceiros. |
| CS-08 | Em CA-25, há zero alterações atribuíveis ao registro rejeitado, zero violações de FK e zero ocorrências do conteúdo suspeito nos logs. As ofertas válidas mantêm os resultados esperados. |

## Hipóteses e dependências

- **Premissa de origem aprovada (D-04).** Uma integração autorizada do marketplace reúne e envia os registros de múltiplos vendedores.
- **Limitação de segurança da primeira versão.** A autenticação e a autorização da integração são responsabilidades de uma camada externa. Sua implementação e eficácia ainda precisam ser verificadas no ambiente de integração. A exposição pública do serviço isolado é insegura sem esses controles. O aceite de CA-24 depende dessa camada.
- **Dependência confirmada.** O catálogo já contém produtos. Para verificar equivalência e conflito em entradas reais, os responsáveis pelo negócio precisam aprovar exemplos com resultados esperados.

## Decisões do Clarify

| ID | Questões para decisão humana | Efeito sobre o aceite |
|---|---|---|
| D-01 — Identificadores | **Aprovado para `Id`.** A amostra única não comprova estabilidade entre importações nem unicidade global, por vendedor ou por lote. Aplica-se RF-05. Garantias contratuais futuras da origem podem justificar a revisão do uso de `Id` na reconciliação de ofertas. **Aprovado para `SellerName`.** A identidade comercial segue RF-10. Os dados atuais não permitem distinguir empresas homônimas com o mesmo nome normalizado. | CA-05 e CA-11 cobrem as limitações de `Id`. CA-12 e CA-13 verificam a identidade do vendedor e a preservação da grafia da primeira importação que criou o vínculo. |
| D-02 — Equivalência e conflito | **Aprovado.** Aplicar RF-02, RF-03, RF-06, RF-09 e RF-11 com as evidências relevantes do catálogo e do lote inteiro. A primeira versão dispensa políticas completas por família e revisão humana. Descrições livres e atributos incompletos limitam a identificação das variantes. A estratégia técnica de avaliação das evidências e de análise do lote cabe ao Plan. | CA-01 exemplifica `MATCH` e `NEW`. CA-06, CA-09, CA-10 e CA-15 cobrem insuficiência de evidência e reenvio. CA-16 e CA-17 distinguem descrição incompleta e versão base identificável nas duas ordens. |
| D-03 — Falhas e reprocessamento | **Aprovado.** Aceitação parcial do lote legível e consistência por registro conforme RF-07 e RF-08. A rejeição integral é permitida para JSON ilegível como lote. RF-12 define os obrigatórios, os opcionais e os valores aceitos. Reavaliar o reenvio com o catálogo atual. Se houver `MATCH`, aplicar RF-02 e preservar as correções. | CA-07, CA-08 e CA-14 verificam os efeitos da rejeição e da falha. CA-18 a CA-20 verificam a validação estrutural. CA-04 e CA-21 cobrem reimportações antes e depois de correções. A definição técnica das transações cabe ao Plan. |
| D-04 — Contrato e acesso | **Aprovado.** Preservar os atributos canônicos em `MATCH` e permitir o uso dos atributos validados no cadastro inicial em `NEW`. A integração autorizada que envia o lote é a única destinatária de seus resultados. RF-08, RF-13 e RF-14 definem a referência por registro, o conteúdo mínimo e os limites de divulgação. O Plan detalhará o momento e o mecanismo de disponibilização. | CA-01 e CA-21 cobrem o efeito sobre o catálogo. CA-14 e CA-22 a CA-24 verificam o retorno, a rastreabilidade e o acesso. |

A escolha do algoritmo e do mecanismo de entrada e as decisões técnicas sobre persistência pertencem ao planejamento, após a clarificação do comportamento.

**Possíveis evoluções após a primeira versão.** Avaliar o uso de códigos EAN confiáveis para identificação de produtos e o uso de IA para extração e enriquecimento de atributos. Para distinguir vendedores homônimos, recomenda-se que a origem forneça um `SellerId` externo estável em uma versão futura do contrato. Enriquecer ou atualizar produtos já cadastrados requer regras próprias de autoridade da fonte e resolução de conflitos.
