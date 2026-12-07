# ADR 002 — Escritor único e persistência atômica por registro

**Status** Migração e estratégia de escrita aprovadas na revisão humana.

**Data** 2026-12-05 (reorganização documental)

**Referências** RF-02 a RF-05, RF-07 e RF-10. [Especificação](../spec.md) · [Modelo e migração](../data-model.md) · [Tarefas](../tasks.md)

## Contexto

O catálogo recebido tem IDs inteiros existentes, ausência de unicidade para vínculos e uma coluna obrigatória de significado desconhecido. A aceitação parcial exige que a falha ao vincular uma oferta nova desfaça seu produto. Consultar o vínculo e inseri-lo sem restrição permite duplicação. Uma chave única por nome de produto confundiria variantes. Uma transação única por lote com rollback global descartaria registros válidos. Salvar pontos intermediários numa longa transação permitiria isolar erros, mas manteria a confirmação do lote inteiro dependente do último commit.

## Direcionadores da decisão

Preservar a base legada, incluir apenas vínculos únicos e garantir que produto e vínculo confirmem juntos. Manter aceitação parcial e coordenar decisões sobre uma fotografia atual do catálogo.

## Alternativas consideradas

Consulta seguida de inserção sem restrição, unicidade por nome de produto, transação global com rollback, transação longa com pontos de salvamento e transação curta por ocorrência com escritor único.

## Análise de trade-offs

| Alternativa | Benefícios | Desvantagens | Riscos | Adequação ao contexto |
|---|---|---|---|---|
| Consulta e inserção sem restrição | Escrita simples | Unicidade depende da aplicação | Vínculos duplicados | Insuficiente |
| Chave única por nome | Restrição direta no banco | Nome não representa toda a identidade | Fusão de variantes | Incompatível com o matching |
| Rollback global | Atomicidade do lote | Perde registros válidos junto com a falha | Contraria a aceitação parcial | Inadequada |
| Transação com pontos de salvamento | Isola etapas dentro do lote | Todos os resultados aguardam o commit final | Falha no commit afeta o lote | Inadequada para confirmação por ocorrência |
| Escritor único e transação por ocorrência | Confirmação isolada e vínculo único | Serializa decisões e escritas | Saturação do escritor | Escolhida |

## Decisão e justificativa

A migração programática concentra uma única transformação conhecida do legado, o cálculo de SellerKey pela mesma função do domínio e as verificações de preservação na transação. Flyway é uma alternativa para histórico e execução de migrações, inclusive com suporte ao SQLite. Sua adoção exigiria integrar essas verificações e acrescentar uma dependência operacional ao escopo atual. Reavaliar a escolha quando o histórico de versões crescer.

- Usar JDBC com parâmetros vinculados e SQLite em arquivo de trabalho local. Migrar em cópia, preservar os IDs e armazenar a identidade comercial do vendedor em uma coluna separada do nome de apresentação. Impor unicidade do par produto/vendedor no banco. Tornar o campo legado `SellerProductId` opcional para registros novos. Preencher essa coluna com o Id da oferta ou com um número inventado atribuiria uma semântica ausente no contrato.
- O SQLite permite múltiplas conexões capazes de escrever, com uma transação de escrita simultânea por banco. Essa serialização física ainda permite que duas conexões decidam sobre a mesma fotografia desatualizada. Operar uma única instância escritora sobre esse arquivo para coordenar a decisão de identidade e a escrita. Serializar no processo desde a leitura da fotografia até o último commit do lote. Admitir apenas escrita pela aplicação durante importações; correções externas ocorrem em janela exclusiva, e o lote seguinte lê a fotografia atual. Esse limite de implantação é necessário: um mutex local não coordena dois processos. Uma segunda réplica ou outro escritor ativo exige redesenho.
- Para cada ocorrência confirmada, usar a mesma conexão e uma transação curta para criar o produto, se necessário, e assegurar seu vínculo. Garantir o vínculo com uma única escrita condicional atômica e alvo de conflito explícito, `ON CONFLICT(ProductId, SellerKey) DO NOTHING`. Esse conflito preserva a grafia e a linha existentes. Propagar demais violações de integridade como falhas. Atualizar o mapa de destinos criados e emitir sucesso só após confirmação do commit. Em falha com rollback confirmado, registrar PROCESSING_ERROR para a ocorrência e prosseguir se a conexão e o banco estiverem utilizáveis.
- Em indisponibilidade persistente que impeça prosseguir, indicar falha de processamento para as ocorrências válidas não executadas, mantendo resultados confirmados. Se uma falha deixar o commit indeterminado, invalidar a conexão e reconstruir a fotografia antes de qualquer nova escrita. Retornar motivo seguro de resultado não confirmado. Reenvio usa o estado efetivamente persistido. Queda do processo pode perder a resposta, preservando os commits concluídos.
- Habilitar e verificar a aplicação de FKs em **cada conexão**, antes das transações. A restrição existe no esquema original e sua efetividade depende da conexão. [Documentação do SQLite](https://www.sqlite.org/foreignkeys.html)

### Espera, saturação e recuperação

A escrita usa uma conexão JDBC dedicada por ocorrência. Falha de abertura gera `TRANSACTION_UNAVAILABLE`. Após falha no commit, a conexão tenta desfazer a transação e é fechada sem restaurar `autoCommit`, operação que poderia provocar outro commit no Xerial. Apenas falhas transitórias do comando com rollback confirmado permitem retry.

O serviço combina admissão limitada, espera pelo escritor, espera de bloqueio por conexão e prazo de processamento medido a partir da aquisição do escritor. O prazo é verificado antes de cada nova escrita e retry. Uma transação em andamento conclui dentro das garantias do SQLite. A janela de retry é por ocorrência. A borda deve limitar a duração total do upload e da requisição. O Tomcat aplica timeout de inatividade durante a leitura do corpo.

`PERSISTENCE_FAILURE` sinaliza falha de escrita com rollback confirmado. `COMMIT_UNCONFIRMED` identifica uma gravação indeterminada. As demais gravações do lote são interrompidas com `PROCESSING_INTERRUPTED`. A confirmação devolvida pelo adaptador é a fonte para contadores de escrita. Falhas da telemetria ficam isoladas da resposta e da liberação dos recursos.

Configurar um tempo máximo de espera por bloqueio do SQLite em cada conexão. Limitar tanto as importações admitidas quanto a espera pelo escritor, antes de iniciar escritas. O padrão de quatro admissões simultâneas é configurável e ainda precisa ser dimensionado por testes de capacidade antes de uso em produção. Respeitar o prazo HTTP. Em saturação ou indisponibilidade antes da avaliação, devolver HTTP 503 com motivo seguro. Durante um lote, esgotar o prazo ou o orçamento de tentativas resulta em PROCESSING_ERROR nas ocorrências afetadas, preservando os commits anteriores. Medir espera, rejeições e bloqueios. [SQLite busy timeout](https://www.sqlite.org/c3ref/busy_timeout.html)

Permitir retry limitado apenas para falhas transitórias classificadas, como banco ocupado antes de iniciar a transação ou após rollback confirmado, com atraso curto e dentro do prazo restante. Manter a identidade e o estado da unidade consistentes entre tentativas. Commit indeterminado exige interromper as escritas do lote, descartar a conexão e reler o estado persistido antes de novas escritas. A ocorrência recebe motivo de resultado não confirmado. FKs, erros de validação e violações de integridade ficam fora do retry.

## Consequências

### Positivas

A serialização protege também a criação de produtos, cuja identidade depende de evidência e não tem chave natural universal. O índice protege os vínculos mesmo em reenvios. A migração aprovada mantém os valores existentes de `SellerProductId` e permite nulo em novos vínculos.

### Negativas

A contrapartida é a saturação de um único escritor. A compatibilidade completa com consumidores legados permanece sem comprovação, pois a amostra não fornece consumidores nem contrato para SellerProductId.

## Riscos e mitigações

A proteção de produtos depende da avaliação de identidade e da exclusividade do escritor entre leitura e escrita. A proteção de vínculos tem a garantia adicional da chave única composta. Medir espera e taxa de erros de bloqueio e documentar os pressupostos operacionais. Aplicar os limites e as regras de recuperação descritos na decisão.

## Validação

Conferir migração e restauração da cópia. Testar lotes concorrentes, rollback após criar o produto e antes do vínculo, e reenvios com Id ausente, repetido ou alterado. T008 verifica o rollback por outra conexão e T021 cobre as falhas e a concorrência.

## Critérios para reavaliação

Um banco para vários escritores passa a fazer sentido quando a serialização se tornar gargalo medido ou a operação exigir várias réplicas escritoras. A evolução exige também coordenação de identidade, revalidação transacional e recuperação de conflitos. Um banco distribuído, por si só, resolve apenas parte do problema.
