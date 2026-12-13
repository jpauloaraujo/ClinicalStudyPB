# Matriz de regressão da Release 2 (T158)

Situação em 12/12/2026, commit `a7b5936`: a regressão E2E Web (54 cenários, todos com `@regressao`) e o fluxo Maestro passaram no CI ([E2E Web](https://github.com/jpauloaraujo/ClinicalStudyPB/actions/runs/49022388077), [E2E Mobile](https://github.com/jpauloaraujo/ClinicalStudyPB/actions/runs/49022388105)). A matriz por área de teste, com a situação de 10/12, está na seção 4 do [relatório](release2.md).

| Requisitos | E2E |
|---|---|
| RF01, RF02, RF04 | [`regressao-sprint1`](../../web/ClinicalStudyPB/e2e/tests/regressao-sprint1.spec.ts) |
| RF03 | [`acesso-por-perfil`](../../web/ClinicalStudyPB/e2e/tests/acesso-por-perfil.spec.ts), [`login`](../../web/ClinicalStudyPB/e2e/tests/login.spec.ts), [`sessao`](../../web/ClinicalStudyPB/e2e/tests/sessao.spec.ts) |
| RF05 a RF10 | [`fluxo-completo`](../../web/ClinicalStudyPB/e2e/tests/fluxo-completo.spec.ts), [`regras-recrutamento`](../../web/ClinicalStudyPB/e2e/tests/regras-recrutamento.spec.ts) |
| RF11 | [`vagas-esgotadas`](../../web/ClinicalStudyPB/e2e/tests/vagas-esgotadas.spec.ts), [`fluxo-completo`](../../web/ClinicalStudyPB/e2e/tests/fluxo-completo.spec.ts) |
| RF12 | [`agendamento`](../../web/ClinicalStudyPB/e2e/tests/agendamento.spec.ts), [`fluxo-acompanhamento`](../../web/ClinicalStudyPB/e2e/tests/fluxo-acompanhamento.spec.ts) |
| RF13 | [`desfecho-visita`](../../web/ClinicalStudyPB/e2e/tests/desfecho-visita.spec.ts) |
| RF14 | [`resultados-visita`](../../web/ClinicalStudyPB/e2e/tests/resultados-visita.spec.ts) |
| RF15 | [`fluxo-acompanhamento`](../../web/ClinicalStudyPB/e2e/tests/fluxo-acompanhamento.spec.ts) |
| RF16 | [`retirada`](../../web/ClinicalStudyPB/e2e/tests/retirada.spec.ts) |
| RF17, RF18 | Maestro `e2e-release2.yaml` (app) |
| RF19 | [`solicitacoes-reagendamento`](../../web/ClinicalStudyPB/e2e/tests/solicitacoes-reagendamento.spec.ts), [`retirada-voluntaria`](../../web/ClinicalStudyPB/e2e/tests/retirada-voluntaria.spec.ts) e Maestro (estados semeados no app) |
| RF20 | [`retirada-voluntaria`](../../web/ClinicalStudyPB/e2e/tests/retirada-voluntaria.spec.ts) e Maestro (pedido no app) |
| RF21 | [`painel`](../../web/ClinicalStudyPB/e2e/tests/painel.spec.ts) |
| RF22 | [`relatorio`](../../web/ClinicalStudyPB/e2e/tests/relatorio.spec.ts) |

Como rodar, em `web/ClinicalStudyPB`: `npm run test:e2e:regressao` (tudo) ou `npm run test:e2e:smoke` (subconjunto rápido). Fluxo do app: ver o [README do app](../../mobile/ClinicalStudyPB/README.md).
