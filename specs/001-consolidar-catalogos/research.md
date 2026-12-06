# Pesquisa — evidência usada no planejamento

## Inspeção em 2026-12-05

Os dois arquivos locais foram lidos integralmente. O JSON foi decodificado como uma lista e o SQLite aberto com URI `mode=ro`. As contagens abaixo descrevem estas cópias. Servem para dimensionar e construir casos de teste. O arquivo de ofertas não traz rótulos de equivalência.

| Insumo | Bytes | SHA-256 |
|---|---:|---|
| `data/reference/ProductEntry.json` | 50.822 | `008b2b512e214db11835a8db9c4ad18ba1a828f7314770d20a8ed7ec6d5a502f` |
| `data/reference/catalog.db` | 61.440 | `733ff1d9cc20253da48a9f8b33d7241503e4a06e7c68f65f7fa00ef14466c404` |

### Ofertas

O array tem 269 objetos. Todos contêm exatamente os cinco campos abaixo. Os valores presentes são strings, salvo três nulos em `Brand`. Nenhum campo contém string vazia ou só espaços. Campos omitidos, valores de tipo incorreto e entradas malformadas exigem fixtures sintéticas.

| Campo | Valores textuais distintos | Observação |
|---|---:|---|
| Id | 255 | 14 valores aparecem duas vezes. Repetem-se até dentro de um vendedor em um par. |
| SellerName | 20 | Três vendedores enviam 15 registros cada. |
| Name | 265 | 60 nomes mudam ao aparar e condensar espaços. “Camera Canon EOS R6” aparece três vezes. |
| Brand | 156 | Além dos 156 textos, há três nulos. Apple aparece 11 vezes e Samsung, 10. |
| Category | 28 | Sports 30, Furniture 27, Garden 25, Footwear 23. |

Há 269 objetos distintos considerando os cinco campos, 269 combinações distintas de vendedor/nome/marca/categoria e 266 triplas distintas de nome/marca/categoria. Assim, a amostra exercita repetições entre vendedores, mas não basta para CA-02. Um valor textual com aparência de comando também reforça o uso de parâmetros nas escritas e a filtragem dos logs.
A inspeção local confirmou a oferta “Security Test Product” com conteúdo incompatível com uma marca comercial. CA-25 usa a referência local para verificar rejeição parcial e sanitização dos logs. A validação deve avaliar a estrutura comercial do campo como um todo, com testes de pontuação legítima. A proteção contra SQL Injection depende de consultas parametrizadas, independentemente do resultado dessa validação. Aceitar marcas com apóstrofos, aspas ou caracteres especiais em contexto comercial e evitar listas de palavras SQL como regra principal.

#### Identificadores da origem

A recontagem por Id encontrou 14 grupos com dois registros cada. Em 13 grupos, os vendedores e os produtos descritos são distintos. O grupo restante é de GardenStore e reúne “Camera Canon EOS R6” e “Câmera Canon EOS R6”, descrições aparentemente equivalentes.

Ao agrupar por vendedor, nome, marca e categoria comparáveis, aparecem dez grupos de dois registros com Ids diferentes. Para reproduzir essa contagem, aplicar trim e comparação de caixa independente de locale a SellerName, preservando espaços internos e acentos. Para os demais campos, condensar espaços e comparar a caixa, preservando os nulos. Retirar diacríticos desses três campos também produziu os mesmos dez pares. Este agrupamento serve à inspeção da amostra.

A repetição e a variação observadas impedem assumir estabilidade ou unicidade global ou por vendedor. Id serve como referência complementar da origem. A referência inequívoca de uma ocorrência é o par `importId` e `recordIndex`. Identidade e idempotência seguem as evidências de produto e a identidade comercial do vendedor.

### Catálogo preexistente

| Estrutura observada | Chaves, restrições e população |
|---|---|
| Product | 975 linhas. `Id INTEGER PRIMARY KEY AUTOINCREMENT`, `Name TEXT NOT NULL`, `Brand TEXT`, `Category TEXT`. Há 119 marcas nulas e 34 categorias nulas. Categorias mais frequentes: Kitchen (133) e Sports (105). |
| SellerProduct | Vazia. `Id INTEGER PRIMARY KEY AUTOINCREMENT`, `SellerName TEXT NOT NULL`, `ProductId INTEGER NOT NULL`, `SellerProductId INTEGER NOT NULL`. A FK nomeada `FK_Product_Id` referencia `Product.Id`, com `NO ACTION` em exclusão e atualização. |
| sqlite_sequence | Estrutura interna do AUTOINCREMENT. Há a sequência de Product com valor 975. |

A leitura de `sqlite_schema`, `PRAGMA table_info`, `index_list` e `foreign_key_list` identifica as duas PKs inteiras, nenhum índice secundário, nenhuma unicidade comercial, CHECK, valor default, trigger ou view. `integrity_check` retornou `ok` e `foreign_key_check` retornou zero violações. O banco vazio de vínculos não revela a semântica de `SellerProductId`. Conservar seu conteúdo legado é distinto de fabricar um valor para novos vínculos.

O catálogo contém “Smartphone Galaxy S23” da Samsung, sem capacidade na descrição ou em atributo separado. Os exemplos de 128 GB e 256 GB são fixtures sintéticas para testar diferenciação de variantes. A granularidade da base é a do produto comercial descrito.

### Comparação entre arquivo e catálogo

Cada ocorrência de entrada foi contada uma vez se sua chave apareceu em algum produto do catálogo. A comparação descritiva trata nulo como nulo e preserva pontuação, acentos e unidades. A forma simplificada aplica `casefold` e junta os segmentos separados por whitespace com um espaço.

| Comparação | Igualdade literal | Caixa e espaços normalizados |
|---|---:|---:|
| Nome encontrado entre os nomes do catálogo | 202/269 | 262/269 |
| Tripla (nome, marca, categoria) encontrada | 200/269 | 260/269 |
| Nomes distintos no catálogo | 975 | 975 |

As sete ocorrências sem nome correspondente após essa transformação incluem duas grafias de iPad Pro 12.9, uma TV de 55 com unidade omitida, nomes traduzidos de roteador e processador, uma grafia acentuada de câmera e “Security Test Product”. Uma diferença entre Photo e Photography aparece na família Canon EOS R6. O catálogo contém tanto “iPhone 15 Pro” quanto “Phone Case iPhone 15 Pro”. Conter o nome do celular é compatível com descrever uma capa. Unidades, variantes e tipos de produto precisam sobreviver à preparação do texto. As 262 coincidências medem sobreposição lexical, e não precisão nem quantidade prevista de MATCH.

**Reprodução da análise.** Conferir SHA-256 com `Get-FileHash`. Para o JSON, agrupar registros por conjunto de chaves, tipo, nulidade e tuplas dos campos descritos. Para o SQLite, abrir a cópia em leitura e consultar `SELECT type,name,sql FROM sqlite_schema`, os PRAGMAs acima e `COUNT(*)` por tabela e categoria. Projetar as duas coleções de nomes e triplas e contar pertinência antes e depois da transformação descrita.

## Decisões resultantes

| Decisão proposta | Justificativa | Alternativa considerada e consequência |
|---|---|---|
| Comparação conservadora em memória com evidência do lote inteiro | 269 × 975 = 262.275 pares oferta–catálogo são viáveis como ponto de partida para medição. A análise conjunta revela atributos omitidos antes de gravar. | Pesquisa por similaridade com corte exigiria calibração e gabarito. Igualdade textual isolada ignora acessórios e variantes. |
| Uma instância escritora, SQLite local e transação curta por registro | Permite reusar os 975 produtos e desfazer a criação do produto se o vínculo falhar. A medição do banco não prova garantias de unicidade futuras. | Uma única transação por lote altera a aceitação parcial e amplia o impacto de falhas. Com múltiplos escritores seriam necessárias coordenação e revalidação adicionais. |
| HTTP síncrono e resultado na mesma resposta | Atende à integração de origem sem criar histórico de resultados ou serviço de consulta. | Uma fila com consulta posterior exigiria guarda do proprietário, autorização na leitura, expiração e recuperação de jobs. |
| Métricas agregadas e eventos correlacionados | A investigação exige localizar a ocorrência mesmo sem Id. Usar identificadores como rótulos multiplicaria as séries. | Medir apenas códigos HTTP esconderia falhas por registro em respostas de sucesso do lote. |

As escolhas significativas sobre identidade e persistência estão nos ADRs da funcionalidade. Limites de volume, throughput e latência de produção não foram fornecidos. A implementação deve medir a amostra e cenários ampliados antes de propor limites operacionais definitivos.
