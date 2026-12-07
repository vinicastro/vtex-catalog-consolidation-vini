# Verificação da entrega

## Verificação final

O comando `.\mvnw.cmd -B -ntp -Plint clean verify` passou com 40 testes unitários e 42 de integração, sem falhas, erros ou testes ignorados. O ktlint passou. O JaCoCo registrou 949/982 linhas (96,64%) e 609/734 ramos (82,97%), acima do mínimo exigido de 90% de linhas.

Os ensaios HTTP da versão final rodaram em loopback sobre uma cópia temporária do SQLite, inicialmente com 975 produtos e zero vínculos. As duas ofertas sintéticas foram acrescentadas ao lote usado no terceiro e no quarto envios.

| Envio | MATCH | NEW | INCONCLUSIVO | INVALID | PROCESSING_ERROR | Produtos | Vínculos |
|---|---:|---:|---:|---:|---:|---:|---:|
| Original, 269 registros | 264 | 0 | 4 | 1 | 0 | 975 | 252 |
| Reenvio original | 264 | 0 | 4 | 1 | 0 | 975 | 252 |
| Ampliado, 271 registros | 265 | 1 | 4 | 1 | 0 | 976 | 254 |
| Reenvio ampliado | 266 | 0 | 4 | 1 | 0 | 976 | 254 |

Em cada envio, três registros retornaram `AMBIGUOUS_VARIANT`, um retornou `GENERIC_DESCRIPTION` e um retornou `SUSPICIOUS_CONTENT`. A comparação com a versão aprovada antes da Chain of Responsibility confirmou igualdade dos resultados HTTP por ocorrência e de todas as linhas de produtos e vínculos. O resumo registrou 252 e dois vínculos criados, respectivamente, no primeiro e no terceiro envios, com zero criações nos reenvios. Os atributos dos 975 produtos originais foram preservados. `integrity_check` retornou `ok` e `foreign_key_check` retornou zero violações após cada envio. Os SHA-256 de ambas as referências permaneceram iguais.

As classificações descrevem o comportamento na amostra sem gabarito rotulado. O ensaio não mede acurácia nem demonstra alta disponibilidade, escalabilidade horizontal ou SLOs de produção. O valor inicial de quatro admissões simultâneas é configurável e não foi dimensionado por testes de capacidade.

## Dependências revisadas anteriormente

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

Os arquivos originais são provisionados separadamente em `data/reference`, ignorado pelo Git e excluído do contexto Docker. Bancos de trabalho, backups SQLite, logs, arquivos locais de ambiente e o diretório `target` ficam fora da entrega.

## Histórico do ensaio com Docker Compose

Os números desta seção registram a rodada anterior à confirmação por marca, tipo e medida explícita. As contagens finais estão na primeira seção.

Na rodada de correções, o build e o smoke test foram repetidos em um volume isolado. A indisponibilidade do arquivo SQLite após a inicialização fez `/actuator/health` retornar 503. A restauração do arquivo permitiu os quatro envios com as mesmas classificações e contagens da tabela. A recriação do container e o backup restaurado preservaram o estado final de 976 produtos e 253 vínculos. As verificações dos dois PRAGMAs e dos hashes das referências passaram.

O Wrapper executou 29 testes unitários e 41 de integração, sem falhas. O gate e o ktlint passaram. O JaCoCo registrou 96,50% de linhas e 81,92% de ramos. CA-24 continua dependente da borda externa.

O build daquela rodada passou e o container respondeu como saudável em `127.0.0.1:18087`. A escrita no volume e o backup foram executados pelo usuário de runtime, UID 10001. A recriação manteve os dados.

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
