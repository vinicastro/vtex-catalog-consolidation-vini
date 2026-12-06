# Modelo de dados — catálogo e importação

## Estruturas persistidas

| Estrutura | Estado observado e alteração proposta |
|---|---|
| Product | Preservar as 975 linhas, PK inteira autoincremental, Name obrigatório e Brand/Category opcionais. NEW insere atributos validados de um representante confirmado. MATCH conserva todos os atributos, inclusive nulos. Sem chave única por nome ou Id de origem. |
| SellerProduct | Uma linha por produto e identidade comercial. Preservar Id, SellerName original da primeira associação bem-sucedida, ProductId e valores legados de SellerProductId. Manter FK para Product.Id e sua política NO ACTION. |
| SellerKey (coluna proposta de SellerProduct) | Texto obrigatório calculado ao aparar espaços extremos e comparar a caixa de modo estável, independente de locale. Aplicar a mesma função na migração e nas inserções. Preservar espaços internos, acentos e erros de grafia. Usar comparação binária sobre a chave materializada. |
| Restrição composta proposta | UNIQUE(ProductId, SellerKey). Usar inserção condicional atômica com alvo `(ProductId, SellerKey)`. Demais erros de integridade provocam falha da unidade. Um vendedor oferece vários produtos; um produto pode ter vários vendedores. |
| SellerProductId (coluna legada) | A migração aprovada preserva os valores inteiros legados e permite NULL para vínculos criados pela aplicação. O contrato de origem admite Id textual, ausente ou repetido. A semântica do campo e a compatibilidade completa com consumidores legados permanecem sem comprovação. Novos vínculos usam NULL nesse campo. |

## Migração e preservação

1. Abrir somente o caminho de trabalho configurado. Exigir uma base existente ou uma fixture explicitamente preparada. Validar o esquema e a versão conhecidos antes de escrever. Evitar que um erro no caminho crie silenciosamente um catálogo vazio.
2. Com o escritor parado, obter backup consistente, inclusive conteúdo de journal/WAL se aplicável, por meio da API de backup do SQLite ou cópia offline consistente. Ensaiar o procedimento em uma cópia e testar também com vínculos sintéticos preexistentes.
3. Dentro de uma migração versionada transacional, inventariar chaves, relações, objetos dependentes, contagens e sequências. Verificar órfãos, nomes inválidos e colisões da futura chave normalizada. Se houver colisão, dependência desconhecida ou divergência de esquema, abortar preservando as linhas e encaminhar o diagnóstico para revisão. Evitar deduplicação automática de dados legados.
4. Reconstruir SellerProduct preservando IDs, referências e campos antigos; popular SellerKey com a regra da aplicação, criar a restrição composta e manter o maior valor histórico da sequência AUTOINCREMENT. Registrar a versão da migração. Product permanece íntegra. Verificar contagens, conteúdo legado em ambos os sentidos, chaves, sequências, unicidade, `foreign_key_check` e `integrity_check` antes de aceitar a base. A inicialização seguinte reconhece a versão e verifica o esquema.
5. Em erro, reverter a transação. Validar restauração do backup com o serviço parado; após novos commits, restaurar um snapshot anterior exige reconciliação das importações posteriores. Conservar o arquivo de referência original. [ADR de persistência](adr/002-persistencia.md)

A chave única garante a unicidade do vínculo. Para produtos, a prevenção de duplicatas depende da decisão de identidade aplicada sobre catálogo atualizado, do escritor exclusivo e da publicação de um destino novo somente após commit. O volume de trabalho do container guarda a base migrada. As cópias iniciais e restaurações ocorrem com o escritor parado.

## Estado por requisição

- **Importação** possui importId novo gerado no serviço, contexto confiável da integração e lista ordenada de ocorrências da requisição. O resultado é entregue na mesma chamada. Não há necessidade de manter uma tabela de resultados para consulta posterior nesta versão.
- **Ocorrência** tem recordIndex original a partir de zero, os valores fornecidos e, opcionalmente, o Id textual da origem. Posição e importId compõem a referência tanto para resultado quanto para diagnóstico. Um novo envio tem outro importId.
- **Validação** exige objeto com SellerName e Name textuais preenchidos. Brand, Category e Id aceitam ausência, nulo ou branco como informação ausente. Tipo incompatível gera INVALID antes do matching. A validação lê o tipo JSON original, sem coerção automática.
- **Decisão** conserva em memória as evidências, os candidatos plausíveis, o motivo e um destino interno aprovado ou provisório. A saída externa é restrita aos campos do contrato.
- **Transições**. JSON ilegível gera rejeição de arquivo. Em lote legível, entrada inválida termina em INVALID. As válidas participam da avaliação global. Uma abstenção termina em INCONCLUSIVO. Decisões confirmadas chegam a NEW ou MATCH após commit; erros operacionais chegam a PROCESSING_ERROR. Um grupo cujo primeiro commit falhou continua sem produto materializado até uma gravação bem-sucedida. Cada ocorrência preserva seu resultado individual.

Os detalhes técnicos de seleção do representante e de materialização de um grupo novo estão no [ADR de identidade](adr/001-identidade.md). O identificador interno de Product, SellerKey e a lista de candidatos ficam fora da resposta.
