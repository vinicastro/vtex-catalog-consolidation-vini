# Consolidação de catálogos

O serviço recebe ofertas de múltiplos vendedores, identifica produtos equivalentes no catálogo e cria os vínculos em SQLite. Cada ocorrência recebe um resultado. A implementação usa Kotlin, Java 21, Spring Boot e Maven.

## Pré-requisitos e arquivos originais

- Para Docker, use Docker com Compose v2 e o daemon em execução.
- Para execução local, use JDK 21 no `PATH`. O Maven Wrapper baixa o Maven e as dependências na primeira execução quando o cache estiver vazio.
- Para os exemplos no Windows, use PowerShell e `curl.exe`. A collection pode ser usada no Postman Desktop.

Na raiz do clone, provisione `data/reference/catalog.db` e `data/reference/ProductEntry.json` a partir dos insumos fornecidos separadamente. O repositório e a imagem Docker não incluem esses arquivos. Mantenha-os intactos e trabalhe com uma cópia do banco.

## Executar com Docker Compose

A montagem do banco de referência é necessária em cada recriação. O UID 10001 do container deve conseguir lê-lo para inicializar o volume. Com Docker em execução, rode na raiz do projeto.

```powershell
docker compose up --build -d --wait
docker compose ps
curl.exe -fsS http://127.0.0.1:8080/actuator/health
```

O container usa Java 21 e UID 10001. A referência é montada em leitura e copiada para o volume `catalog-work` na primeira inicialização. A recriação do container reutiliza esse banco. Configure `CATALOG_HOST_PORT` e `CATALOG_REFERENCE_PATH` se precisar mudar a porta do host ou o caminho da referência. A aplicação escuta nas interfaces do container e o Compose publica a porta em loopback. A implantação pública depende da borda autenticada descrita no ADR 003.

## Executar localmente

Em um terminal na raiz do projeto, empacote a aplicação e inicie o serviço com uma cópia isolada do catálogo fechado. Os comandos de importação vão em outro terminal.

```powershell
.\mvnw.cmd -B -ntp clean verify
$work = New-Item -ItemType Directory -Path (Join-Path ([IO.Path]::GetTempPath()) ([guid]::NewGuid().ToString()))
$db = Join-Path $work.FullName 'catalog.db'
Copy-Item -LiteralPath 'data/reference/catalog.db' -Destination $db
java -jar target/catalog-consolidation-0.0.1-SNAPSHOT.jar "--catalog.db-path=$db"
```

## Resetar o banco de trabalho

**Atenção.** O reset descarta produtos e vínculos gravados no banco de trabalho. Preserve um backup antes de continuar se precisar desses dados.

- **Docker Compose.** Na raiz do projeto, execute os comandos abaixo. O primeiro remove o volume de trabalho do projeto Compose. A nova inicialização copia o banco de referência montado em leitura.
- **Local.** Pare a aplicação com Ctrl+C e repita os comandos a partir de `$work = New-Item ...` da seção anterior. A nova execução usa outra cópia em um diretório temporário. A cópia anterior permanece disponível no diretório antigo.

```powershell
docker compose down --volumes
docker compose up --build -d --wait
```

## Importar e conferir

Execute os exemplos na ordem abaixo, na raiz do projeto, com um banco de trabalho novo. Ajuste a porta de `$baseUrl` se a tiver alterado. No Windows, os JSONs sintéticos são enviados por arquivo temporário para evitar que o PowerShell remova as aspas na passagem de argumentos para `curl.exe`.

```powershell
$baseUrl = 'http://127.0.0.1:8080'
curl.exe -fsS -w '\n' "$baseUrl/actuator/health"

# Lote original e reimportação do mesmo arquivo.
curl.exe -fsS -w '\n' -H 'Content-Type: application/json' --data-binary '@data/reference/ProductEntry.json' "$baseUrl/imports"
curl.exe -fsS -w '\n' -H 'Content-Type: application/json' --data-binary '@data/reference/ProductEntry.json' "$baseUrl/imports?view=summary"

$offerPath = [IO.Path]::GetTempFileName()
try {
    # NEW, com um produto e um vínculo criados.
    '[{"Name":"Camera Boreal Horizonte Lunar","Brand":"Boreal","SellerName":"Loja A","Id":"ensaio-01"}]' |
        Set-Content -LiteralPath $offerPath -Encoding ascii
    curl.exe -fsS -w '\n' -H 'Content-Type: application/json' --data-binary "@$offerPath" "$baseUrl/imports"

    # MATCH, com um vínculo criado e nenhum produto criado.
    '[{"Name":"Camera Boreal Horizonte Lunar","Brand":"Boreal","SellerName":"Loja B","Id":"ensaio-01"}]' |
        Set-Content -LiteralPath $offerPath -Encoding ascii
    curl.exe -fsS -w '\n' -H 'Content-Type: application/json' --data-binary "@$offerPath" "$baseUrl/imports"

    # MATCH, com um vínculo reaproveitado e nenhuma criação.
    curl.exe -fsS -w '\n' -H 'Content-Type: application/json' --data-binary "@$offerPath" "$baseUrl/imports?view=summary"
} finally {
    Remove-Item -LiteralPath $offerPath
}
```

A resposta HTTP 200 inclui `importId` e um `summary` com contagens por estado e efeitos confirmados em commit. A visão padrão retorna também `results` em ordem de entrada. A visão `?view=summary` retorna `issues` com as ocorrências `INCONCLUSIVO`, `INVALID` e `PROCESSING_ERROR`. Por exemplo, o último comando devolve uma resposta neste formato.

```json
{
  "importId": "00000000-0000-4000-8000-000000000001",
  "summary": {
    "totalRecords": 1,
    "matched": 1,
    "new": 0,
    "inconclusive": 0,
    "invalid": 0,
    "processingErrors": 0,
    "productsCreated": 0,
    "sellerLinksCreated": 0,
    "sellerLinksReused": 1
  },
  "issues": []
}
```

No Docker, confira as contagens e a integridade com o cliente SQLite do container. Na execução local, abra o arquivo temporário `$db` em um cliente SQLite.

```powershell
docker compose exec -T catalog sqlite3 -readonly /var/lib/catalog/catalog.db "SELECT count(*) FROM Product; SELECT count(*) FROM SellerProduct; PRAGMA integrity_check; PRAGMA foreign_key_check;"
```

### Postman Desktop

Use **Import → File** e selecione o arquivo da collection no clone. Na aba **Variables**, use `baseUrl=http://127.0.0.1:8080` ou a porta publicada. Execute as requisições na ordem da collection em um banco de trabalho novo. Se já executou a criação sintética por curl, faça o reset antes de repetir o roteiro. Em **Arquivo original**, selecione `data/reference/ProductEntry.json` em **Body → binary**. Os exemplos sintéticos usam **Body → raw → JSON**. [Collection Postman](docs/postman/catalog-consolidation.postman_collection.json)

Lote ilegível recebe 400, inatividade no envio recebe 408 quando a conexão permite resposta, corpo acima do limite recebe 413, mídia incompatível recebe 415 e indisponibilidade ou saturação recebe 503. [Contrato HTTP](specs/001-consolidar-catalogos/contracts/importacao.md)

## Testes, lint e cobertura

```powershell
.\mvnw.cmd -B -ntp -Plint clean verify
```

Surefire roda os unitários e Failsafe roda os testes HTTP e SQLite em arquivos temporários. O JaCoCo exige 90% de linhas no `verify` e gera o relatório de linhas e ramos em `target/site/jacoco/index.html`. O perfil `lint` executa ktlint no Maven.

## Arquitetura e matching

```mermaid
flowchart LR
    B[Borda autorizada] --> H[Adaptador HTTP]
    H --> S[Serviço de consolidação]
    S --> D[Domínio de identidade]
    S --> P[Porta de catálogo]
    P --> J[Adaptador JDBC]
    J --> Q[(SQLite)]
    H --> O[Logs e métricas]
    S --> O
```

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

### Como a importação decide o destino de cada oferta

1. **Preparar o catálogo e as ofertas.** Depois de validar o lote, o serviço lê todos os produtos cadastrados em uma fotografia do catálogo. O matcher normaliza o `Name` dos produtos dessa fotografia e das ofertas válidas. Para comparar, ajusta caixa, acentos e espaços e padroniza grafias conhecidas de termos e unidades explícitas. Por exemplo, `15.6"` e `15.6 polegadas` representam a mesma medida. Os valores originais ficam disponíveis para cadastro e apresentação.
2. **Buscar pelo nome normalizado (`ExactMatchHandler`).** O índice do catálogo permite localizar descrições iguais pelo campo `Name`. O matcher confirma um produto existente quando há um único candidato com evidência suficiente, sem conflito relevante ou variante concorrente plausível no catálogo ou no lote. Uma descrição com marca, tipo e medida explícita pode confirmar a identidade mesmo sem código de modelo.
3. **Comparar evidências adicionais (`EvidenceMatchHandler`).** Se a busca exata não decidir, o matcher procura candidatos por termos da família, fragmentos da descrição e designações de modelo. `Brand` e `Category` complementam as evidências. Por exemplo, uma troca de posição entre a marca declarada e o código de modelo pode preservar a identidade quando o restante da descrição, os qualificadores e as medidas são compatíveis. Semelhança de texto ajuda a encontrar candidatos, mas a confirmação exige evidência de que se trata do mesmo produto.
4. **Tratar incertezas e decidir sobre cadastro (`AmbiguityHandler` e `NewProductHandler`).** Se houver candidatos plausíveis sem confirmação, variantes que os dados não permitem distinguir ou uma descrição genérica demais, a oferta fica `INCONCLUSIVO` e não gera escrita. Por exemplo, “Fone de ouvido sem fio” não identifica um produto específico. A criação só é proposta quando a oferta ou seu grupo fornece evidência positiva de identidade comercial e nenhum candidato plausível permanece. Antes de gravar, o matcher confere se as decisões das ofertas equivalentes são coerentes entre si. Confirmações divergentes ficam inconclusivas. [ADR 001](specs/001-consolidar-catalogos/adr/001-identidade.md)

### Quando um vínculo é criado

Com a identidade resolvida, a importação verifica o par **produto + vendedor** na gravação. O vendedor é identificado pelo `SellerName`, com diferenças de caixa e espaços nas extremidades ignoradas. O `Id` da origem serve para rastreabilidade.

| Situação | Resultado após confirmação da gravação |
|---|---|
| Primeira oferta que cria um produto identificado como novo | `NEW`. Cria o produto e seu primeiro vínculo na mesma transação. |
| Produto já cadastrado, inclusive se foi criado antes no mesmo lote, oferecido por outro vendedor | `MATCH`. Cria o novo vínculo e preserva os atributos do produto. |
| Mesmo produto e vendedor já vinculados | `MATCH`. Reaproveita o vínculo e preserva a primeira grafia do vendedor, mesmo que a oferta seja reenviada com outro `Id`. |

A migração com versão preserva os produtos preexistentes e cria a restrição única para produto e vendedor. O reenvio reavalia o catálogo persistido. O identificador de origem serve para rastreio complementar. Cada ocorrência usa uma transação para gravar produto e vínculo, e MATCH conserva os atributos canônicos. [ADR 002](specs/001-consolidar-catalogos/adr/002-persistencia.md)

```mermaid
sequenceDiagram
    participant C as Integração
    participant H as HTTP
    participant S as Consolidação
    participant D as SQLite
    C->>H: POST /imports
    H->>H: Admitir e validar lote
    H->>S: Ofertas e rejeições por posição
    S->>D: Ler catálogo sob exclusividade
    S->>S: Resolver identidades do lote
    loop Ocorrências com destino confirmado
        S->>D: Transação de produto e vínculo
        D-->>S: Resultado da transação
    end
    S-->>H: Classificações e motivos
    H-->>C: Resultados em ordem de entrada
```

```mermaid
erDiagram
    Product ||--o{ SellerProduct : "tem ofertas"
    Product {
        int Id PK
        string Name
        string Brand
        string Category
    }
    SellerProduct {
        int Id PK
        int ProductId FK
        string SellerName
        string SellerKey
        int SellerProductId
    }
```

`SellerProductId` é legado e pode ser nulo em novos vínculos. A unicidade do vínculo usa a chave composta `(ProductId, SellerKey)`.

Para copiar um banco de trabalho por snapshot consistente e verificar a restauração em arquivo separado:

```powershell
docker compose exec -T catalog sqlite3 -readonly /var/lib/catalog/catalog.db ".backup /tmp/catalog-backup.db"
docker compose exec -T catalog sqlite3 /tmp/catalog-restore.db ".restore /tmp/catalog-backup.db"
docker compose exec -T catalog sqlite3 -readonly /tmp/catalog-restore.db "PRAGMA integrity_check; PRAGMA foreign_key_check;"
docker compose cp catalog:/tmp/catalog-backup.db ./catalog-backup.db
docker compose down
```

## Segurança, resiliência e observabilidade

Os padrões abaixo servem à execução local. Ajuste-os conforme o volume, o prazo da borda e ensaios de carga.

| Propriedade | Padrão | Efeito |
|---|---:|---|
| `catalog.import.max-admitted` | 4 | Admissões simultâneas, incluindo leitura do corpo |
| `catalog.import.max-bytes` | 1.048.576 | Limite do corpo lido, com HTTP 413 no excesso |
| `catalog.import.max-depth` | 32 | Limite de profundidade JSON, com HTTP 400 no excesso |
| `catalog.import.writer-wait-ms` | 1.500 | Espera pelo escritor, com HTTP 503 no excesso |
| `catalog.busy-timeout-ms` | 3.000 | Espera de bloqueio do SQLite por conexão |
| `CATALOG_CONNECTION_TIMEOUT` | 10 s | Inatividade de leitura no Tomcat |
| `catalog.import.processing-ms` | 15.000 | Prazo após obter o escritor, verificado antes de cada gravação e retry |
| `catalog.import.retry-count` | 1 | Novas tentativas após rollback confirmado de SQLITE_BUSY |
| `catalog.import.retry-window-ms` | 3.500 | Janela para iniciar retry por ocorrência, com pausa de 25 ms |

O semáforo admite quatro requisições por padrão. Esse limite é configurável e o valor inicial não foi dimensionado por testes de capacidade. O writer lock coordena leitura e escrita dentro de uma única instância. A coordenação distribuída entre processos ou réplicas fica fora dessa garantia. Um commit indeterminado interrompe as escritas do lote. A importação seguinte lê o estado persistido antes de resolver identidades. A janela de retry regula o início de outra tentativa. O bloqueio dentro de cada tentativa segue o limite do SQLite.

O Micrometer registra latência e tráfego em `catalog.import.requests`, espera em `catalog.import.writer.wait`, ocupação e rejeições em `catalog.import.active` e `catalog.import.saturation.rejected`, e efeitos em `catalog.import.records.received`, `catalog.import.records`, `catalog.import.products.created`, `catalog.import.links` e `catalog.import.retries`. As tags têm cardinalidade limitada a status e efeito. Logs JSON incluem importId, recordIndex quando aplicável, status, motivo e campo permitido. O Actuator expõe health no HTTP por padrão.

A política de conteúdo suspeito é uma camada adicional. As consultas parametrizadas e os controles da borda continuam necessários. A resposta de uma ocorrência suspeita informa o campo e um motivo seguro.

**CA-24 permanece pendente** da autenticação e da autorização na borda externa. A verificação local cobre resposta síncrona, `Cache-Control: no-store`, campos permitidos e ausência de consulta posterior. O ensaio da borda deve usar a integração responsável, outra integração, um solicitante sem acesso e uma tentativa de acesso direto. A borda também deve limitar a duração total do upload. O prazo de processamento impede iniciar novas escritas depois de expirar. [ADR 003](specs/001-consolidar-catalogos/adr/003-entrega-do-resultado.md)

## Resultados e limitações

A verificação final passou com 40 testes unitários e 42 de integração, sem falhas ou testes ignorados. O ktlint e o quality gate passaram. A cobertura foi de 96,64% das linhas e 82,97% dos ramos.

Os ensaios HTTP da versão final usaram uma cópia isolada do SQLite com 975 produtos e zero vínculos no início. O ampliado acrescenta duas ofertas sintéticas do mesmo produto de vendedores distintos. Houve zero `PROCESSING_ERROR` nos quatro envios.

| Envio | MATCH | NEW | INCONCLUSIVO | INVALID | Produtos | Vínculos |
|---|---:|---:|---:|---:|---:|---:|
| Original, 269 registros | 264 | 0 | 4 | 1 | 975 | 252 |
| Reenvio original | 264 | 0 | 4 | 1 | 975 | 252 |
| Ampliado, 271 registros | 265 | 1 | 4 | 1 | 976 | 254 |
| Reenvio ampliado | 266 | 0 | 4 | 1 | 976 | 254 |

As reimportações preservaram as linhas de produtos e vínculos. Os atributos originais, a integridade SQLite, as chaves estrangeiras e os hashes dos insumos foram verificados. O relatório também registra o smoke test Docker de uma rodada anterior. [Verificação da entrega](docs/verificacao-entrega.md) · [Relatório de matching](docs/revisao-matching.md)

A recuperação pode percorrer os produtos do catálogo, e as comparações entre ofertas e grupos de equivalência aumentam com o tamanho do lote. A varredura do catálogo cresce com o produto dos tamanhos do catálogo e do lote. As comparações entre ofertas podem crescer quadraticamente, com verificações adicionais par a par nos grupos de equivalência. A busca pode deixar escapar grafias muito divergentes. A amostra carece de um gabarito rotulado para medir acurácia. Os ensaios também não demonstraram alta disponibilidade, escalabilidade horizontal ou atendimento a SLOs de produção.

Uma evolução possível é recuperar candidatos por embeddings e classificar pares com modelos supervisionados ou LLMs. Uma base rotulada permitiria avaliar falsos positivos, falsos negativos e abstenções na granularidade comercial esperada. O fluxo entregue usa regras determinísticas.

## Desenvolvimento assistido por IA

`AGENTS.md` registra convenções e limites para o Codex. As skills do Spec Kit orientaram constituição, especificação, clarificação, planejamento, tarefas, análise e implementação. A especificação define os comportamentos esperados, o Plan estabelece a arquitetura e as verificações, as tarefas rastreiam a execução e os ADRs registram alternativas e decisões. A revisão humana aprovou as regras funcionais e as etapas de implementação. [Especificação](specs/001-consolidar-catalogos/spec.md) · [Plan](specs/001-consolidar-catalogos/plan.md) · [Tarefas](specs/001-consolidar-catalogos/tasks.md)
