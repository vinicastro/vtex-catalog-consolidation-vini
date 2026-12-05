# Checklist de qualidade — Consolidação de Catálogos de Produtos

**Finalidade** Verificar a especificação antes do planejamento.
**Data** 2026-12-05 · **Documento avaliado** [Especificação funcional](../spec.md)

## Qualidade do conteúdo

- [x] Os cenários descrevem comportamentos observáveis e deixam as escolhas técnicas para o planejamento.
- [x] As histórias explicam o valor para quem mantém o catálogo, envia os arquivos ou investiga uma falha.
- [x] A linguagem e os exemplos permitem revisão por quem conhece o negócio.
- [x] As seções obrigatórias do modelo estão preenchidas.

## Completude dos requisitos

- [x] As dúvidas estão formuladas na seção de decisões para Clarify, sem marcadores provisórios.
- [ ] Os requisitos têm interpretação suficiente para classificar entradas reais. Faltam as decisões D-01 a D-04.
- [x] Os critérios de sucesso permitem comparar contagens, vínculos ou diagnósticos.
- [x] Os resultados esperados independem da tecnologia adotada.
- [ ] Todos os cenários têm resultado final definido. CA-06 e CA-07 especificam apenas as garantias já confirmadas.
- [x] Há casos de borda para ambiguidade, falha parcial e alteração legítima do catálogo.
- [x] O escopo funcional e as decisões reservadas ao planejamento estão delimitados.
- [x] As hipóteses e dependências estão identificadas.

## Prontidão da funcionalidade

- [x] Cada requisito confirmado aponta para ao menos um cenário que verifica sua garantia.
- [x] As histórias cobrem cadastro, reaproveitamento, duplicação, reprocessamento e falhas.
- [x] Os critérios de sucesso traduzem os resultados das histórias em verificações de aceite.
- [x] A especificação preserva a liberdade de implementação.

## Notas da revisão

Em CA-06, “O destino do registro depende de D-02”. Em CA-07, “O efeito sobre o registro válido depende de D-03”. As perguntas sobre identidade e contrato também exigem decisão do negócio. A especificação está pronta para Clarify. Os dois itens em aberto devem ser reavaliados com as decisões aprovadas antes do planejamento.
