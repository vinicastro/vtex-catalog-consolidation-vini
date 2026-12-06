# Consolidação de catálogos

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
