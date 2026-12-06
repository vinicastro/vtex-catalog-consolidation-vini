# ADR 003 — Resultado na resposta à integração de origem

**Estado** HTTP síncrono aprovado para a primeira versão. **Escopo** RF-08, RF-13, RF-14, CA-22 a CA-24.

## Contexto

Uma importação pode trazer vários vendedores. A integração autorizada que reuniu o arquivo é a única destinatária do resultado. O identificador da importação permite correlacionar ocorrências; seu conhecimento não concede autorização para consultar dados.

## Alternativas e decisão

Responder na mesma requisição HTTP privada associa o resultado ao canal autenticado pela borda. Esta opção exige um único contrato e permite descartar o resultado em memória após a resposta. Uma operação assíncrona com consulta posterior aliviaria o limite de duração da chamada, mas exigiria registrar a integração proprietária, verificar autorização a cada leitura e definir retenção, retomada e expiração. Um callback exigiria ainda destinos autorizados e tratamento de novas tentativas de entrega.

A revisão aprovou a resposta síncrona para a primeira versão, com tamanho e concorrência limitados. A borda deve autenticar e autorizar antes do encaminhamento, proteger a conexão e impedir acesso direto à aplicação. O retorno inclui apenas os campos definidos no contrato. O acesso administrativo às métricas também depende de um canal restrito.

## Alternativa futura — Asynchronous Request-Reply Pattern

Após autenticar, autorizar e aceitar a entrada, o serviço gravaria um job durável com dono, estado e referência à entrada, e garantiria seu encaminhamento à fila, por exemplo, via outbox. Responderia HTTP 202 com `Location` para a consulta e, quando aplicável, `Retry-After`. Consumidores retomariam jobs após reinício, publicariam estado e resultado e só confirmariam a entrega após progresso durável. A consulta de estado e de resultado verificaria a propriedade do job a cada acesso, com retenção e expiração estabelecidas. [Asynchronous Request-Reply Pattern](https://learn.microsoft.com/en-us/azure/architecture/patterns/async-request-reply)

O 202 libera a conexão de envio, mas acrescenta polling, estado persistido, tratamento de entregas duplicadas e recuperação de jobs interrompidos. Limites de admissão, tamanho e idade do backlog aplicariam backpressure. Após tentativas limitadas de falhas recuperáveis, jobs tecnicamente irrecuperáveis poderiam seguir para DLQ. Redrive exige diagnóstico, correção da causa, autorização da operação, trilha de auditoria e garantia de repetição segura. INVALID e INCONCLUSIVO são resultados funcionais. Identidade de job não substitui a idempotência de produto e vínculo.

Profundidade e idade da fila podem orientar a quantidade de consumidores. Com SQLite, consumidores adicionais podem paralelizar etapas independentes, mas a escrita e a coordenação de decisões sobre a mesma identidade continuam limitadas. Dar a vários consumidores autonomia para ler uma fotografia e criar produtos permitiria decisões concorrentes sobre estado desatualizado.

| Componente futuro | Condição de adoção |
|---|---|
| Mensageria | Picos mensurados ou duração de lotes excedem a janela HTTP e há necessidade de admissão durável, retomada ou desacoplamento. |
| Circuit Breaker | Há uma dependência remota com falhas sustentadas que provocam chamadas inúteis ou saturação. Prazo, classificação de erro e capacidade de recuperação devem estar definidos. |
| DLQ e redrive | Jobs assíncronos podem esgotar tentativas e precisam ser isolados para recuperação operacional com replay seguro. |
| Banco para múltiplos escritores | Escritor único ou manutenção exclusiva impedem atingir disponibilidade ou capacidade medidas. Definir coordenação transacional de identidade antes da migração. |
| Processamento distribuído | O volume medido excede a capacidade de um processo e a divisão do trabalho pode preservar evidências do lote e coordenar registros de uma mesma identidade. |

## Consequências e limitação

O cliente aguarda a análise do lote e seus commits. Um timeout ou desconexão pode ocorrer após alguma gravação confirmada. O cliente pode reenviar o arquivo; receberá outro importId e resultados referentes ao estado atual. A idempotência protege os produtos e vínculos. Ela não reproduz necessariamente os mesmos rótulos por registro.

Verificar em teste integrado que outro solicitante, mesmo conhecendo o importId, não tem rota para recuperar o resultado, que o cache não o compartilha e que um chamador sem permissão não consegue iniciar a importação. O smoke test local usa dados de teste em loopback. Disponibilidade e eficácia da autenticação/autorização externa permanecem pré-condições para exposição em ambiente integrado. [Contrato](../contracts/importacao.md)
