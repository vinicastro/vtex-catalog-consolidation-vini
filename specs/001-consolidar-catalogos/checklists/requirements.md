# Checklist de qualidade — Consolidação de Catálogos de Produtos

**Finalidade** Verificar a especificação antes do planejamento.
**Data** 2026-12-05 · **Documento avaliado** [Especificação funcional](../spec.md)

## Qualidade do conteúdo

- [x] Os cenários descrevem comportamentos observáveis e deixam as escolhas técnicas para o planejamento.
- [x] As histórias explicam o valor para quem mantém o catálogo, envia os arquivos ou investiga uma falha.
- [x] A linguagem e os exemplos permitem revisão por quem conhece o negócio.
- [x] As seções obrigatórias do modelo estão preenchidas.

## Completude dos requisitos

- [x] As decisões funcionais estão registradas e as questões reservadas ao planejamento estão identificadas.
- [x] Os requisitos definem como classificar as entradas nos cenários aprovados, inclusive quando a evidência é insuficiente.
- [x] Os critérios de sucesso permitem comparar contagens, vínculos ou diagnósticos.
- [x] Os resultados esperados independem da tecnologia adotada.
- [x] Todos os cenários de aceite descrevem um resultado observável.
- [x] Há casos de borda para ambiguidade, falha parcial e alteração legítima do catálogo.
- [x] O escopo funcional e as decisões reservadas ao planejamento estão delimitados.
- [x] As hipóteses e dependências estão identificadas.

## Prontidão da funcionalidade

- [x] Cada requisito confirmado aponta para ao menos um cenário que verifica sua garantia.
- [x] As histórias cobrem cadastro, reaproveitamento, duplicação, reprocessamento e falhas.
- [x] Os critérios de sucesso traduzem os resultados das histórias em verificações de aceite.
- [x] A especificação preserva a liberdade de implementação.

## Notas da revisão

Segunda rodada concluída com 16 de 16 itens documentais atendidos. CA-06 e CA-07 definem os efeitos da incerteza e da rejeição parcial. CA-16 a CA-21 cobrem variantes, validação e reimportação após correções. CA-22 a CA-24 cobrem rastreabilidade, conteúdo do retorno e acesso exclusivo pela integração responsável.
A revisão final mantém os 16 itens documentais atendidos. RF-15, CA-25 e CS-08 rastreiam a rejeição de conteúdo comercial incompatível, a continuidade do lote, a integridade do SQLite e a proteção dos logs. A execução do aceite pertence à implementação.

O planejamento deve detalhar a avaliação das evidências, a análise do lote, a consistência por registro e a disponibilização dos resultados. A verificação do isolamento entre integrações depende dos controles externos de autenticação e autorização.
