# Verificação da entrega

## Dependências e qualidade

O ciclo de verificação passou com 26 testes unitários e 39 de integração. O JaCoCo confirmou o mínimo de 90% de linhas. O perfil `lint` executou a verificação de estilo.

O Maven Wrapper resolveu Tomcat Core, WebSocket e EL em 11.0.29 usando a propriedade comum `tomcat.version` do Spring Boot. Core e WebSocket vinham do starter Tomcat em escopo de compilação. A versão 11.0.29 contém as correções publicadas para 11.0.27, entre elas CVE-2026-116561, CVE-2026-116600 e CVE-2026-116830. A aplicação usa o conector HTTP embutido e não configura cluster TLS-PSK. O boletim também registra CVE-2026-133325, cuja correção está prevista para 11.0.30. [Boletim Apache Tomcat 11](https://tomcat.apache.org/security-11.html)

Objenesis 3.3 vinha de Mockito no escopo de testes. CVE-2026-116486 afeta versões anteriores à 3.6. Android JSON 0.0.20131108.vaadin1 vinha de JSONassert no mesmo escopo. O registro CVE-2026-110974 indica essa versão como afetada e não lista versão corrigida para a coordenada. A suíte usa asserções Kotlin e Jackson. As exclusões removeram os dois artefatos da árvore resolvida. A análise foi dirigida aos alertas informados e combina a árvore Maven com os boletins. Ela não substitui um scanner com base de advisories atualizada. [Objenesis](https://nvd.nist.gov/vuln/detail/CVE-2026-116486) · [Android JSON](https://www.cve.org/CVERecord?id=CVE-2026-110974)

## Checklist

- [x] Maven Wrapper com unitários e integração HTTP e SQLite.
- [x] JaCoCo com cobertura mínima de 90% de linhas e relatório de linhas e ramos.
- [x] Revisão da árvore de dependências e dos módulos Tomcat.
- [x] Exemplos de execução, importação e inspeção de banco no README.
- [x] ktlint pelo perfil Maven `lint`. A regra de nome de pacote tem uma exceção para preservar a estrutura aprovada.
- [x] Build multi-stage, health check, execução como UID 10001 e publicação somente em loopback.
- [x] Volume preservado após recriação. Backup restaurado em outro arquivo com as contagens esperadas e verificação dos dois PRAGMAs.
- [x] Importações, reenvios e conferência dos hashes das referências.
- [ ] CA-24 com a autenticação e a autorização da borda externa prevista no ADR 003.

Os arquivos originais em `data/reference` são ignorados pelo Git e excluídos do contexto Docker. A inspeção do índice também encontrou duas inclusões preexistentes em `data/ProductEntry.json` e `data/catalog.db`, já ausentes da árvore de trabalho. Revise o índice antes de versionar a entrega. Bancos de trabalho, backups, logs e arquivos locais de ambiente agora têm padrões de exclusão.

## Ensaio com Docker Compose

Na rodada de correções, o build e o smoke test foram repetidos em um volume isolado. A indisponibilidade do arquivo SQLite após a inicialização fez `/actuator/health` retornar 503. A restauração do arquivo permitiu os quatro envios com as mesmas classificações e contagens da tabela. A recriação do container e o backup restaurado preservaram o estado final de 976 produtos e 253 vínculos. As verificações dos dois PRAGMAs e dos hashes das referências passaram.

O Wrapper executou 29 testes unitários e 41 de integração, sem falhas. O gate e o ktlint passaram. O JaCoCo registrou 96,50% de linhas e 81,92% de ramos. CA-24 continua dependente da borda externa.

O build final passou e o container respondeu como saudável em `127.0.0.1:18087`. A escrita no volume e o backup foram executados pelo usuário de runtime, UID 10001. A recriação manteve os dados.

| Envio | MATCH | NEW | INCONCLUSIVO | INVALID | PROCESSING_ERROR | Produtos totais | Vínculos totais |
|---|---:|---:|---:|---:|---:|---:|---:|
| Original, 269 registros | 263 | 0 | 5 | 1 | 0 | 975 | 251 |
| Reenvio original | 263 | 0 | 5 | 1 | 0 | 975 | 251 |
| Original e duas ofertas do mesmo produto sintético | 264 | 1 | 5 | 1 | 0 | 976 | 253 |
| Reenvio ampliado | 265 | 0 | 5 | 1 | 0 | 976 | 253 |

O volume começou com 975 produtos e zero vínculos. As duas ofertas sintéticas adicionaram um produto com dois vínculos. As duas reimportações preservaram integralmente as linhas da etapa anterior. Os atributos dos 975 produtos originais foram preservados. `integrity_check` retornou `ok` e `foreign_key_check` retornou zero linhas na cópia de trabalho e na restaurada. Os dois SHA-256 coincidiram com os valores da pesquisa.

| Registros enviados | Duração HTTP observada | Memória do container logo após o envio |
|---:|---:|---:|
| 269 | 2,530 s | 463,3 MiB |
| 538 | 4,036 s | 479,1 MiB |
| 1.076 | 15,064 s | 679,3 MiB |

As amostras de memória vêm de `docker compose stats --no-stream`. O ensaio repetiu os registros de referência para aumentar o tamanho do lote. No lote de 1.076, o prazo de processamento resultou em 193 `PROCESSING_ERROR`, com 859 MATCH, 20 inconclusivos e quatro inválidos. O banco permaneceu idêntico após ambos os testes de carga. Um envio interrompido após o primeiro byte recebeu HTTP 408 em 10,06 s e preservou o estado do banco.
