# Consolidação de catálogos

O serviço recebe ofertas de múltiplos vendedores, identifica produtos equivalentes no catálogo e cria os vínculos em SQLite. Cada ocorrência recebe um resultado. A implementação usa Kotlin, Java 21, Spring Boot e Maven.

## Executar com Docker Compose

Provisione `data/reference/catalog.db` e `data/reference/ProductEntry.json` com os insumos fornecidos separadamente. O Compose precisa manter a montagem do seed em cada recriação e o UID 10001 deve poder lê-lo ao inicializar o volume. Em Linux, confira essa permissão antes do primeiro start. Com Docker em execução, rode na raiz:

```powershell
docker compose up --build -d --wait
docker compose ps
curl.exe -fsS http://127.0.0.1:8080/actuator/health
```

O container usa Java 21 e UID 10001. A referência é montada em leitura e copiada para o volume `catalog-work` na primeira inicialização. A recriação do container reutiliza esse banco. Configure `CATALOG_HOST_PORT` e `CATALOG_REFERENCE_PATH` se precisar mudar a porta do host ou o caminho da referência. A aplicação escuta nas interfaces do container e o Compose publica a porta em loopback. A implantação pública depende da borda autenticada descrita no ADR 003.

## Executar localmente

Com JDK 21, empacote a aplicação e use uma cópia nova e consistente do catálogo fechado.

```powershell
.\mvnw.cmd -B -ntp clean verify
$work = New-Item -ItemType Directory -Path (Join-Path ([IO.Path]::GetTempPath()) ([guid]::NewGuid().ToString()))
$db = Join-Path $work.FullName 'catalog.db'
Copy-Item -LiteralPath 'data/reference/catalog.db' -Destination $db
java -jar target/catalog-consolidation-0.0.1-SNAPSHOT.jar "--catalog.db-path=$db"
```

## Importar e conferir

```powershell
curl.exe -fsS -H "Content-Type: application/json" --data-binary "@data/reference/ProductEntry.json" http://127.0.0.1:8080/imports
docker compose exec -T catalog sqlite3 -readonly /var/lib/catalog/catalog.db "SELECT count(*) FROM Product; SELECT count(*) FROM SellerProduct; PRAGMA integrity_check; PRAGMA foreign_key_check;"
```

Repita o POST para conferir a idempotência. Para execução local, consulte a cópia `$db` com o seu cliente SQLite. A resposta HTTP 200 contém um `importId` e resultados na ordem de entrada, inclusive para registros inválidos. Os estados são `MATCH`, `NEW`, `INCONCLUSIVO`, `INVALID` e `PROCESSING_ERROR`.

```json
{"importId":"00000000-0000-4000-8000-000000000001","results":[{"recordIndex":0,"status":"MATCH"},{"recordIndex":1,"status":"INCONCLUSIVO","reason":{"code":"AMBIGUOUS_VARIANT","message":"Complemente os dados que distinguem o modelo ou a variante."}}]}
```

Lote ilegível recebe 400, inatividade no envio recebe 408 quando a conexão permite resposta, corpo acima do limite recebe 413, mídia incompatível recebe 415 e indisponibilidade ou saturação recebe 503. [Contrato HTTP](specs/001-consolidar-catalogos/contracts/importacao.md)

## Testes, lint e cobertura

```powershell
.\mvnw.cmd -B -ntp test
.\mvnw.cmd -B -ntp clean verify
.\mvnw.cmd -B -ntp -Plint verify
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
    N[Normalizar catálogo e lote] --> A{Evidência específica e lote coerente?}
    A -->|Não| I[INCONCLUSIVO]
    A -->|Sim| E{Exato único e sem conflito conhecido?}
    E -->|Sim| M[MATCH]
    E -->|Não| C[Recuperar candidatos e comparar evidências]
    C --> D{Resultado}
    D -->|Identidade única| M
    D -->|Incerteza| I
    D -->|Identidade nova consistente| P[NEW após commit]
```

O nome orienta a identidade. Marca e categoria corroboram as evidências. O matching determinístico é a referência inicial por permitir rastrear cada decisão e verificar exemplos com testes. Ele conserva os textos originais para gravação e trata similaridade como indício para encontrar candidatos. [ADR 001](specs/001-consolidar-catalogos/adr/001-identidade.md)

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

A escrita é serializada em uma instância. Um commit indeterminado interrompe as escritas do lote. A importação seguinte lê o estado persistido antes de resolver identidades. A janela de retry regula o início de outra tentativa. O bloqueio dentro de cada tentativa segue o limite do SQLite.

O Micrometer registra latência e tráfego em `catalog.import.requests`, espera em `catalog.import.writer.wait`, ocupação e rejeições em `catalog.import.active` e `catalog.import.saturation.rejected`, e efeitos em `catalog.import.records.received`, `catalog.import.records`, `catalog.import.products.created`, `catalog.import.links` e `catalog.import.retries`. As tags têm cardinalidade limitada a status e efeito. Logs JSON incluem importId, recordIndex quando aplicável, status, motivo e campo permitido. O Actuator expõe health no HTTP por padrão.

A política de conteúdo suspeito é uma camada adicional. As consultas parametrizadas e os controles da borda continuam necessários. A resposta de uma ocorrência suspeita informa o campo e um motivo seguro.

O aceite externo CA-24 depende da borda prevista no ADR 003. O ensaio deve verificar a integração autorizada, outra integração, um solicitante sem acesso e uma tentativa de acesso direto. Localmente, foram verificados resposta síncrona, `Cache-Control: no-store`, campos permitidos e ausência de consulta posterior.

Uma transação já iniciada conclui ou é revertida pelo SQLite. O prazo de processamento impede novas escritas após expirar. A janela de retry governa o início de outra tentativa por ocorrência. Para limitar a duração total de um envio que continua transmitindo dados, configure um prazo de upload na borda. CA-24 depende de testar a autorização na borda externa. [ADR 003](specs/001-consolidar-catalogos/adr/003-entrega-do-resultado.md)

## Resultados e limitações

O ensaio com Docker Compose iniciou com 975 produtos e zero vínculos. O lote de 269 registros retornou 263 MATCH, cinco inconclusivos e um inválido, criando 251 vínculos. Duas ofertas sintéticas do mesmo produto acrescentaram um produto e dois vínculos. As reimportações preservaram as contagens e o SQLite passou nas verificações de integridade e chaves estrangeiras. A recriação do container preservou o volume e o backup foi restaurado em um arquivo separado.

Consulte contagens por estado, motivos de inconclusão, reimportações e verificações do SQLite no relatório. A amostra real não tem gabarito rotulado para calcular acurácia. O tratamento de unidades e aliases depende de evidência disponível e a escrita pressupõe uma única instância. [Relatório de matching](docs/revisao-matching.md) · [Verificação da entrega](docs/verificacao-entrega.md)

Uma abordagem híbrida futura pode recuperar candidatos com embeddings e classificar pares com modelos supervisionados ou LLMs. Ela exigiria dados rotulados, critérios de abstenção, avaliação de falsos positivos e controle de custo. GTIN/EAN confiável, enriquecimento de atributos, inferência contextual de unidades e aliases sustentados por evidência são evoluções possíveis. O fluxo entregue executa regras determinísticas.

## Desenvolvimento assistido por IA

`AGENTS.md` registra convenções e limites para o Codex. As skills do Spec Kit orientaram constituição, especificação, clarificação, planejamento, tarefas, análise e implementação. A especificação define os comportamentos esperados, o Plan estabelece a arquitetura e as verificações, as tarefas rastreiam a execução e os ADRs registram alternativas e decisões. A revisão humana aprovou as regras funcionais e as etapas de implementação. [Especificação](specs/001-consolidar-catalogos/spec.md) · [Plan](specs/001-consolidar-catalogos/plan.md) · [Tarefas](specs/001-consolidar-catalogos/tasks.md)
