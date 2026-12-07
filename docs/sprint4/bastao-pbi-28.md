# Passagem de bastão · PBI-28 (RF20 retirada voluntária pelo app) → PBI-29 (I6)

> De I5 para I6 · 07/12/2026 · Tasks T136 a T142 · Situação: backend, app, web, testes e E2E Playwright **verdes**; fluxo Maestro em emulador **não executado** ([evidência](e2e-mobile-evidencia.md))

## 1. O que entrou

| Item | Onde | Observação |
|---|---|---|
| Retirada voluntária no backend (T136 a T138) | `SolicitacaoParticipanteService.pedirRetirada`, `AtendimentoSolicitacaoService.efetivarRetirada`, `RetiradaService.registrar`, `FechamentoDeSolicitacoes` | Operação 8 (`POST /api/me/estudos/{estudoId}/pedido-retirada`) e operação 9 (`POST /api/solicitacoes/{id}/retirada`). A efetivação e a retirada direta do RF16 fecham tudo na mesma transação: pedido `ATENDIDA`, participação `RETIRADO`, visitas futuras canceladas e reagendamentos pendentes recusados com "participante retirado" |
| Tela de retirada no app (T139) | `mobile/ClinicalStudyPB/src/app/estudos/retirada.tsx` e `[estudoId].tsx` | Efeitos, ciência obrigatória, motivo opcional, confirmação em dois passos, "Retirada solicitada em ..." e ações do RF19 ocultas |
| Pedidos de retirada na web (T140) | `AbaSolicitacoes`, `DialogoRetirada`, `FichaParticipantePage`, `pedidoRetirada` em `HistoricoParticipanteResponse` | Só "Registrar retirada" (nunca Recusar); diálogo preenchido com solicitante fixo |
| Testes (T141) | `PedidoRetiradaConcorrenciaTest` e demais | Corridas sem 500 nem impasse. O teste de corrida achou e corrigiu um 500 na retirada contra desfecho (`VisitaAgendadaRepository.listarFuturasPorSituacao` agora bloqueia as linhas) |
| Dados de demonstração (T142) | `backend/ClinicalStudyPB/src/main/resources/db/demo/R__demo_28_pedidos_retirada.sql`, `DemoSolicitacoesTest` | Idempotente; `CAND-004` com pedido `PENDENTE` e `CAND-005` retirado com pedido `ATENDIDA`, retirada registrada e visita cancelada |
| E2E web e capturas (T142) | `web/ClinicalStudyPB/e2e/tests/retirada-voluntaria.spec.ts`, `e2e/pages/SolicitacoesPage.ts`, `e2e/support/api.ts`, `docs/imagens/sprint4/rf20-*.png` | Provado com `--repeat-each=3` (6/6) e suíte completa (42/42) |
| Fluxo Maestro (T142) | `mobile/ClinicalStudyPB/.maestro/fluxo-solicitacoes.yaml` (passos 8 e 9) | Escrito e conferido pelos testes de identificadores; **não rodado** (sem `adb`, `emulator` e `maestro` na máquina) |

## 2. Dados de demonstração para o painel (RQ-T142-02 e RQ-T142-08)

Com os scripts `R__demo_26` e `R__demo_28` carregados em banco novo, o estudo **"Demo - Solicitações do participante"** (`d7300000-0000-4000-8000-000000002601`, `EXECUCAO`, limite 8) tem todas as situações que o painel conta:

| Situação | Onde | Quantidade |
|---|---|---|
| Visita realizada | `CAND-001`, Triagem | 1 |
| Visita atrasada (agendada no passado) | `CAND-002`, Triagem | 1 |
| Visita pendente (agendada de hoje em diante) | `CAND-001` (Retorno A e B), `CAND-002`, `CAND-003` e `CAND-004` (Retorno A) | 5 |
| Visita cancelada | `CAND-005`, Retorno A (motivo "retirada do estudo") | 1 |
| Visita não agendada (participante ativo sem a visita) | `CAND-002` sem o Retorno B (1), `CAND-003` e `CAND-004` sem a Triagem e o Retorno B (2 cada) | 5 |
| Ausente | nenhuma neste estudo | 0 |
| Pedido de reagendamento pendente | `CAND-002` e `CAND-003` | 2 |
| Pedido de retirada pendente | `CAND-004` | 1 |
| Pedido de retirada atendido | `CAND-005` | 1 |
| Participantes | 4 ativos, 1 retirado, limite 8, 3 vagas restantes | |

Valores esperados do `PainelEstudoResponse` (convenções, seção 3.1), **antes** de qualquer fluxo que mude os dados: `candidatos.incluido = 5`; `participantes = { ativos: 4, retirados: 1, limite: 8, vagasRestantes: 3 }`; `visitas = { realizadas: 1, pendentes: 5, atrasadas: 1, naoAgendadas: 5, ausentes: 0, canceladas: 1, presencasConfirmadasProximos7Dias: 0 }`; `pedidos = { reagendamentoPendentes: 2, retiradaPendentes: 1 }`.

> Atenção: o fluxo Maestro do RF19/RF20 e os E2E mudam os dados (confirmam presença, criam pedidos). Para conferir os números acima, recarregue o banco antes: `docker compose down -v && docker compose up --build -d --wait`. Os dados também envelhecem: depois de alguns dias as visitas "futuras" viram atrasadas.

## 3. Como testar

```bash
# backend (H2): inclui DemoSolicitacoesTest e as corridas
cd backend/ClinicalStudyPB && ./mvnw verify
# E2E web: backend na 8081 (sem MSW na web) e a web construída na 5173
cd web/ClinicalStudyPB && npx playwright test e2e/tests/retirada-voluntaria.spec.ts --repeat-each=3
```

Na validação local da T142 (sem Docker Desktop ativo) o backend rodou com as mesmas migrations Flyway em H2 modo PostgreSQL, pelas variáveis `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` e `SPRING_DATASOURCE_DRIVER_CLASS_NAME` e `-Dspring-boot.run.useTestClasspath=true`. No CI o job `e2e` roda a mesma suíte contra PostgreSQL 16, que é quem confirma o bloqueio de linhas fora do H2.

## 4. O que o PBI-29 (I6) reaproveita

| Item | Onde | Como usar |
|---|---|---|
| Contagem de pedidos | `ContagemPendentesResponse` e `SolicitacaoConsultaService` (operação 5) | O painel pode reaproveitar a contagem de pendentes por tipo |
| Dados de demonstração | seção 2 | Conferir os números do painel contra a tabela acima, em banco novo |
| Atrasadas, pendentes e não agendadas | `AgendaService`, `HistoricoParticipanteService` | As mesmas definições de atraso e de "não agendada" da agenda e do histórico |
| Page Objects e helpers E2E | `SolicitacoesPage`, `ApiE2E` | `participanteComConta`, `pedirRetirada` e `meuEstudo` servem para montar cenários do painel |

## 5. Atenção

- **Cobertura e PostgreSQL:** o bloqueio de linhas da retirada (`PESSIMISTIC_WRITE` em `listarFuturasPorSituacao`) só foi exercitado no H2 localmente; confira o job do CI.
- **Maestro:** rodar o fluxo em emulador, salvar `rf20-pedido-app` e `rf20-ciencia-obrigatoria` e atualizar o README (instruções na [evidência](e2e-mobile-evidencia.md)).
