# Consolidação de catálogos

## Resiliência e observabilidade

Os padrões abaixo servem à execução local. Ajuste-os conforme o volume, o prazo da borda e ensaios de carga.

| Propriedade | Padrão | Efeito |
|---|---:|---|
| `catalog.import.max-admitted` | 4 | Admissões simultâneas, incluindo leitura do corpo |
| `catalog.import.max-bytes` | 1.048.576 | Limite do corpo lido, com HTTP 413 no excesso |
| `catalog.import.max-depth` | 32 | Limite de profundidade JSON, com HTTP 400 no excesso |
| `catalog.import.writer-wait-ms` | 1.500 | Espera pelo escritor, com HTTP 503 no excesso |
| `catalog.busy-timeout-ms` | 3.000 | Espera de bloqueio do SQLite por conexão |
| `catalog.import.retry-count` | 1 | Novas tentativas após rollback confirmado de SQLITE_BUSY |
| `catalog.import.retry-window-ms` | 3.500 | Janela para iniciar retry por ocorrência, com pausa de 25 ms |

A escrita é serializada em uma instância. Um commit indeterminado interrompe as escritas do lote. A importação seguinte lê o estado persistido antes de resolver identidades. A janela de retry regula o início de outra tentativa. O bloqueio dentro de cada tentativa segue o limite do SQLite.

O Micrometer registra latência e tráfego em `catalog.import.requests`, espera em `catalog.import.writer.wait`, ocupação e rejeições em `catalog.import.active` e `catalog.import.saturation.rejected`, e efeitos em `catalog.import.records.received`, `catalog.import.records`, `catalog.import.products.created`, `catalog.import.links` e `catalog.import.retries`. As tags têm cardinalidade limitada a status e efeito. Logs JSON incluem importId, recordIndex quando aplicável, status, motivo e campo permitido. O Actuator expõe health no HTTP por padrão.

A política de conteúdo suspeito é uma camada adicional. As consultas parametrizadas e os controles da borda continuam necessários. A resposta de uma ocorrência suspeita informa o campo e um motivo seguro.

O aceite externo CA-24 depende da borda prevista no ADR 003. O ensaio deve verificar a integração autorizada, outra integração, um solicitante sem acesso e uma tentativa de acesso direto. Localmente, foram verificados resposta síncrona, `Cache-Control: no-store`, campos permitidos e ausência de consulta posterior.

## Evoluções possíveis

Recuperação por embeddings, classificação supervisionada de pares, GTIN/EAN confiáveis, extração e enriquecimento de atributos, inferência contextual de unidades, aliases de fabricantes sustentados por evidências e serviço separado de qualidade e atualização cadastral. Avaliar Chain of Responsibility se o número de estratégias justificar a abstração.

O primeiro incremento disponibiliza `POST /imports` em loopback, com resposta na mesma chamada. Cada resultado identifica a posição original da oferta. O serviço usa uma instância escritora por arquivo SQLite. A autorização da integração e a proteção de acesso em um ambiente integrado dependem da borda externa descrita no [contrato](specs/001-consolidar-catalogos/contracts/importacao.md).

## Executar o incremento localmente

Na raiz do projeto, com JDK 21 e PowerShell, execute os testes e empacote a aplicação.

```powershell
.\mvnw.cmd clean verify
```

O Surefire executa os testes de domínio. O Failsafe executa os testes integrados, inclusive `ImportContractIT` e `ImportVerticalIT`, com SQLite temporário. Para rodar apenas os unitários, use `.\mvnw.cmd test`. Abra o relatório de cobertura em `target/site/jacoco/index.html`.

Prepare uma cópia nova da referência fechada e consistente. O exemplo pressupõe a referência original sem journal ou WAL pendente. Execute em um terminal e guarde o caminho exibido para a conferência posterior.

```powershell
$ensaio = New-Item -ItemType Directory -Path (Join-Path ([IO.Path]::GetTempPath()) ([guid]::NewGuid().ToString()))
$banco = Join-Path $ensaio.FullName 'catalog.db'
Copy-Item -LiteralPath 'data/reference/catalog.db' -Destination $banco
$banco
java -jar target/catalog-consolidation-0.0.1-SNAPSHOT.jar "--catalog.db-path=$banco" --server.address=127.0.0.1 --server.port=8080
```

Em outro terminal, envie a oferta sintética e altere apenas o identificador da origem no segundo envio.

```powershell
$oferta = @{ Name='Celular Boreal ZX904 128 GB'; Brand='Boreal'; Category='Celulares'; SellerName='Loja do Ensaio' }
foreach ($id in 'origem-1','origem-2') {
    $oferta.Id = $id
    $json = ConvertTo-Json -InputObject @($oferta) -Compress
    Invoke-RestMethod -Uri 'http://127.0.0.1:8080/imports' -Method Post -ContentType 'application/json' -Body ([Text.Encoding]::UTF8.GetBytes($json)) | ConvertTo-Json -Depth 4
}
```

Na validação com uma cópia inicialmente contendo 975 produtos e zero vínculos, o modelo ZX904 estava ausente. A primeira resposta trouxe `NEW` na posição 0 e a segunda trouxe `MATCH` na mesma posição, com outro `importId`. Após cada envio havia 976 produtos, um vínculo e os mesmos dados nos 975 cadastros originais. O teste integrado de rollback também verificou que a falha ao inserir o vínculo desfaz a criação do produto.

Para conferir em cada etapa, abra **a cópia de trabalho** em um leitor SQLite e execute estas consultas. Encerre o processo local com Ctrl+C no primeiro terminal.

```sql
SELECT COUNT(*) FROM Product;
SELECT COUNT(*) FROM SellerProduct;
SELECT p.Id, p.Name, s.SellerName
FROM Product p JOIN SellerProduct s ON s.ProductId = p.Id
WHERE p.Name = 'Celular Boreal ZX904 128 GB';
PRAGMA foreign_key_check;
PRAGMA integrity_check;
```

O matching deste incremento cobre descrições específicas com tipo e modelo comercial reconhecíveis e o cenário de capacidade explícita de CA-01. Descrições genéricas e alternativas ainda plausíveis geram abstenção. A ampliação da análise de famílias, aliases e unidades pertence aos incrementos posteriores.
