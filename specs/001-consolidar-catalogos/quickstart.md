# Guia de validação após a implementação

Os comandos descrevem o comportamento a entregar. Usar PowerShell na raiz do projeto, JDK 21, Maven Wrapper e um arquivo SQLite local disponível para cópia. O perfil local proposto é exclusivo de teste e acessível apenas em loopback. A aceitação de segurança do ambiente integrado é separada.

## Preparar e iniciar

1. Executar a verificação completa. Esperar testes unitários, testes com SQLite temporário em arquivo, testes de contrato e relatório de cobertura em `target/site/jacoco/index.html`.

   ```powershell
   .\mvnw.cmd verify
   ```

2. Criar uma cópia nova da base de referência fechada para o ensaio. Usar diretório temporário único também nas repetições que precisem do mesmo estado inicial. O serviço deverá migrar apenas a cópia.

   ```powershell
   $ensaio = New-Item -ItemType Directory -Path (Join-Path ([IO.Path]::GetTempPath()) ([guid]::NewGuid().ToString()))
   $dbEnsaio = Join-Path $ensaio.FullName 'catalog.db'
   Copy-Item -LiteralPath 'data/reference/catalog.db' -Destination $dbEnsaio
   $env:CATALOG_DB_PATH = $dbEnsaio
   $env:SERVER_ADDRESS = '127.0.0.1'
   .\mvnw.cmd spring-boot:run
   ```

3. Em outro terminal local, enviar um lote pequeno para o serviço de teste. O banco inicial tem “Headphones Sony WH-1000XM5” da Sony; a oferta identifica um fone com esse modelo comercial. A segunda entrada viola a regra de nome obrigatório e a terceira é genérica.

   ```powershell
   $itens = @(
       @{ SellerName = 'Loja de Ensaio'; Name = 'Headphones Sony WH-1000XM5'; Brand = 'Sony' }
       @{ SellerName = 'Loja de Ensaio'; Name = ' ' }
       @{ SellerName = 'Loja de Ensaio'; Name = 'acessório eletrônico' }
   )
   $lote = ConvertTo-Json -InputObject $itens
   $chamada = @{ Uri = 'http://127.0.0.1:8080/imports'; Method = 'Post'; ContentType = 'application/json; charset=utf-8'; Body = [Text.Encoding]::UTF8.GetBytes($lote) }
   $primeiro = Invoke-RestMethod @chamada
   $segundo = Invoke-RestMethod @chamada
   $primeiro | ConvertTo-Json -Depth 5
   $segundo | ConvertTo-Json -Depth 5
   ```

   Esperar status MATCH, INVALID e INCONCLUSIVO nas posições 0, 1 e 2. Os importId devem diferir. No estado persistido, esperar 975 produtos e um vínculo ao final das duas chamadas. Conferir com um leitor SQLite em outra conexão à cópia usando `SELECT count(*) FROM Product`, `SELECT count(*) FROM SellerProduct` e `PRAGMA foreign_key_check`. Esperar zero violações.

## Execução containerizada prevista

Após a entrega, preparar o volume com uma cópia da base pelo procedimento documentado no README. Executar `docker compose up --build -d` e conferir `docker compose ps`. Esperar uma instância saudável e processo não root. Recriar o container e verificar que o volume retém os dados. Conferir que a imagem não contém a base original e rever os hashes dos arquivos de referência.

Enviar o conteúdo do arquivo à rota local com `curl.exe -H "Content-Type: application/json" --data-binary "@data/reference/ProductEntry.json" http://127.0.0.1:8080/imports`. Inspecionar o SQLite do volume em leitura ou a partir de cópia consistente. Repetir o lote e conferir contagens e integridade. Usar dados sintéticos nos exemplos publicados.

Rodar `.\mvnw.cmd test` para testes unitários e `.\mvnw.cmd verify` para a verificação completa, incluindo testes integrados e relatório JaCoCo. A implementação deve configurar essa separação no Maven. O README deve documentar os comandos e refletir o desenho efetivamente entregue.

## Ensaios de aceite

- **NEW e MATCH.** A suíte deve partir também de uma fixture com um produto e uma variante nova (CA-01), verificar os vínculos e repetir o envio. Testar campos opcionais nulos sem alteração dos atributos existentes. A amostra real serve para medir e revisar evidências; não fornece classificações esperadas para todos os registros.
- **Inversão de ordem.** Executar CA-16 e CA-17 em cópias independentes do mesmo estado inicial. Comparar identidades e pares produto–vendedor, ignorando IDs internos gerados. Verificar também CA-12, em que a primeira grafia de apresentação depende da importação que criou o vínculo.
- **Falha e concorrência.** Provocar falha de inserção do vínculo em uma base temporária. Após o retorno, abrir outra conexão e verificar zero produto parcial. Enviar lotes equivalentes em paralelo e repetir após reiniciar o serviço. Comparar contagens, conteúdo canônico e vínculos, inclusive quando o primeiro registro de um grupo novo falhar. Testar esgotamento da admissão e da espera do SQLite, retry limitado após rollback confirmado e ausência de repetição automática em commit indeterminado.
- **Limite do contrato.** Exercitar JSON ilegível após um primeiro objeto válido, arquivo acima do limite e lotes com Id ausente ou duplicado. Esperar zero gravações para o arquivo rejeitado e referência distinta por ocorrência no lote legível. Comparar respostas com o [contrato](contracts/importacao.md).
- **Operação e segurança.** Verificar contadores contra os resultados de um lote misto, incluindo erros por registro dentro de HTTP 200. Em um grupo novo com ofertas de dois vendedores, esperar um NEW, um MATCH, um produto e dois vínculos criados. No reenvio, esperar dois MATCH, zero criações e dois vínculos reaproveitados. Buscar importId e recordIndex nos logs. Conferir ausência de corpos, tokens, vendedores e candidatos nos logs e respostas indevidas. No ambiente integrado, executar CA-24 pela borda com a origem autorizada, uma identidade sem permissão e tentativa de acesso direto ao serviço. O teste local em loopback não comprova o controle externo.
- **Conteúdo comercial e unidades.** Executar CA-25 em cópia isolada, comparar esquema e dados, verificar os dois PRAGMAs de integridade e conferir a omissão do conteúdo rejeitado nos logs. Usar fixture sintética para testar pontuação legítima e testes parametrizados para grafias de polegadas, decimais e unidade ausente. [ADR de identidade](adr/001-identidade.md)
- **Registro das evidências.** Anotar comando, revisão, resultado do Wrapper, cobertura de linhas e ramos, contagens SQL antes/depois e limitações. Comparar os hashes dos originais com [a inspeção inicial](research.md).
