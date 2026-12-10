
# Processo de desenvolvimento da Sprint 4

> **Projeto:** ClinicalStudyPB  
> **Release:** Release 2  
> **Período planejado:** 24/11/2026 a 07/12/2026  
> **Período efetivo registrado no burndown:** 24/11/2026 a 10/12/2026  
> **Task relacionada:** T165 — acompanhamento das passagens de bastão e checkpoint

## 1. Objetivo da Sprint

Concluir as funcionalidades restantes da Release 2, contemplando a confirmação de presença e o pedido de reagendamento (RF19), a retirada voluntária (RF20), o painel do estudo (RF21), o relatório de recrutamento e acompanhamento (RF22), além das atividades de qualidade, regressão, documentação e preparação da entrega.

## 2. Backlog e tarefas planejadas

O planejamento da Sprint 4 registra 7 PBIs, 49 tasks e 146 horas. A execução foi organizada em janelas sequenciais de aproximadamente dois dias, com um PBI por integrante.

| PBI | Entrega | Requisito | Responsável planejado | Janela planejada | Tasks |
|---|---|---|---|---|---|
| PBI-26 | Confirmação de presença e pedido de reagendamento no app | RF19 (mobile) | I7 — Julio | 24/11 a 25/11 | T122–T128 |
| PBI-27 | Atendimento dos pedidos de reagendamento e confirmações na web | RF19 (web) | I4 — João Roberto | 26/11 a 27/11 | T129–T135 |
| PBI-28 | Pedido de retirada no app e efetivação pelo coordenador | RF20 | I5 — Johnattan | 28/11 a 29/11 | T136–T142 |
| PBI-29 | Painel do estudo e visão geral dos estudos | RF21 | I6 — Paulo | 30/11 a 01/12 | T143–T149 |
| PBI-30 | Relatório de recrutamento e acompanhamento, CSV e impressão | RF22 | I3 — Carlos | 02/12 a 03/12 | T150–T156 |
| PBI-31 | Qualidade, regressão e preparação da Release 2 | Qualidade/CI | I1 — João Victor | 04/12 a 05/12 | T157–T163 |
| PBI-32 | Planning, acompanhamento e entrega da Release 2 | Release 2 | I2 — Neto | 24/11, 02/12 e 06/12 a 07/12 | T164–T170 |
| **Total** | | | | | **49 tasks · 146 h** |

A tabela representa as atribuições previstas no planejamento. Ela não deve ser interpretada como comprovação da autoria efetiva de cada tarefa. Para confirmar as contribuições individuais, devem ser consultados os históricos do GitHub e do Azure Boards.

## 3. Organização da equipe

A organização planejada foi trabalhar com um PBI por vez, em sequência, realizando a passagem de bastão ao próximo responsável.

| Prática | Organização planejada |
|---|---|
| Sequência | PBI-26 → PBI-27 → PBI-28 → PBI-29 → PBI-30 → PBI-31 → PBI-32 |
| Passagem de bastão | Ao final de cada janela, o responsável apresenta o que foi integrado, informa pendências e orienta o próximo integrante. |
| Revisão | O próximo responsável revisa o Pull Request do PBI anterior. |
| Checkpoint | Reunião de 15 minutos prevista para 02/12. |
| Qualidade | Testes da funcionalidade, CI, dados fictícios, documentação e integração antes da passagem. |
| Margem | O planejamento previa 22 horas de margem para absorver possíveis atrasos. |

## 4. Burndown

| Indicador exibido no gráfico do Azure DevOps | Registro |
|---|---|
| Período exibido | 24/11/2026 a 10/12/2026 |
| Average burndown | 9 |
| Remaining Work no início | Aproximadamente 140 |
| Remaining Work no encerramento | 0 |
| Items not estimated | 0 |
| Total Scope Increase exibido | -140 |
| Referência do planejamento | 146 horas em 49 tasks |

**Análise do burndown:** o trabalho restante diminuiu ao longo do período e chegou a zero em 10/12/2026. O valor inicial de aproximadamente 140 foi obtido pela leitura visual do primeiro ponto do gráfico e não substitui as 146 horas registradas no planejamento.

O painel também exibe "Completed 0%", embora o Remaining Work termine em zero. Os dois valores são registrados conforme apresentados, sem interpretar o percentual como taxa efetiva de conclusão.

**Prorrogação da Sprint:** o planejamento original previa o encerramento da Sprint 4 em 07/12/2026. Entretanto, a sprint foi prorrogada, e o gráfico final do Azure DevOps registra o período até 10/12/2026. Assim, 07/12 representa o prazo originalmente planejado, enquanto 10/12 representa o encerramento efetivo considerado nesta documentação.

**Evidência visual:** gráfico final do burndown da Sprint 4, referente ao período de 24/11/2026 a 10/12/2026. A imagem pode ser armazenada em `docs/imagens/sprint4/burndown-final.png`.

## 5. Planejado contra realizado

O gráfico comprova que o Remaining Work chegou a zero no encerramento efetivo registrado em 10/12/2026. Entretanto, esse indicador isoladamente não comprova que todos os critérios de aceite foram satisfeitos. A conclusão das tarefas também deve ser conferida nos registros do Azure Boards, nos Pull Requests e nos resultados do CI.

As evidências técnicas disponíveis para a Release 2 incluem:

- 1.700 testes de backend aprovados em H2.
- 1.700 testes de backend aprovados em PostgreSQL. Essa é a mesma suíte executada em outro banco de dados, portanto não deve ser somada novamente.
- 467 testes web aprovados.
- 397 testes mobile aprovados.
- 53 cenários E2E Web aprovados e 1 reprovado.
- 99,6% de cobertura de linhas no backend (1.889/1.896).

A contagem consolidada é de 2.618 casos únicos, sendo 2.617 aprovados e 1 reprovado. O fluxo E2E Mobile com Maestro não foi contabilizado como aprovado, pois não chegou a executar corretamente.

Esses resultados estão documentados em `docs/testes/release2.md`.

## 6. Revisão da Sprint e retrospectiva

| Item | Registro |
|---|---|
| Resultado do burndown | Remaining Work chegou a zero em 10/12/2026; Average burndown 9. |
| Entregas técnicas | Funcionalidades RF19 a RF22, painel, relatório e atividades de preparação da Release 2, conforme documentação e relatório de testes. |
| Impedimento E2E Web | Um cenário de RF13 falhou com resposta `409 VISITA_DIA_DUPLICADO`. |
| Impedimento E2E Mobile | O Maestro não executou o fluxo devido a erro na resolução do caminho do arquivo. |
| Ações técnicas pendentes | Corrigir os dados do cenário RF13 e ajustar a chamada do fluxo Maestro para executar novamente o teste. |
| Resultado da retrospectiva | A complementar com o registro oficial da reunião. |
| Ações de melhoria acordadas | A complementar com as decisões registradas pela equipe. |

## 7. Riscos e aprendizados

O planejamento identificou como riscos principais o atraso em cadeia entre PBIs, a indisponibilidade dos responsáveis em janelas de fim de semana, divergências nas regras de negócio, inconsistências entre painel e relatório, instabilidade do E2E mobile e problemas na instalação em um clone limpo do projeto.

A passagem de bastão e o checkpoint foram previstos para acompanhar a integração e reduzir os efeitos de atrasos na sequência de desenvolvimento.

Os resultados dos testes também demonstram que a aprovação de testes unitários e de componentes não substitui a validação dos fluxos E2E integrados. Por isso, os problemas encontrados nos testes E2E devem permanecer registrados como pontos de atenção da Release 2.

A prorrogação da Sprint 4 até 10/12/2026 também deve ser considerada na avaliação do planejamento, pois o prazo efetivo foi diferente do prazo originalmente previsto.

## 8. Referências

- [Planejamento da Sprint 4](Planejamento_Sprint_4_ClinicalStudyPB.md)
- [Passagem de bastão PBI-31 para PBI-32](bastao-pbi-31.md)
- [Relatório consolidado de testes da Release 2](../testes/release2.md)
- [Conteúdo do relatório RF22](conteudo-do-relatorio.md)
- [Indicadores do painel RF21](indicadores-do-painel.md)