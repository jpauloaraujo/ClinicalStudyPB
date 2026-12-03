# Passagem de bastão · PBI-27 (RF19 na web) → PBI-28 (I5)

> De I4 para I5 · 03/12/2026 · Tasks T129 a T135 · Situação: backend, web, testes unitários/integração/concorrência e E2E Playwright **verdes**

## 1. O que entrou

| Item | Onde | Observação |
|---|---|---|
| Contrato OpenAPI (operações 4 a 7 + presença) | `docs/api/openapi-sprint4.yaml`, `docs/api/openapi-sprint3.yaml`, `web/ClinicalStudyPB/src/api/schema-sprint3.d.ts`, `schema-sprint4.d.ts` | Operações 4 (`GET /api/estudos/{estudoId}/solicitacoes`), 5 (`GET /api/estudos/{estudoId}/solicitacoes/pendentes`), 6 (`POST /api/solicitacoes/{solicitacaoId}/atendimento`) e 7 (`POST /api/solicitacoes/{solicitacaoId}/recusa`); `presencaConfirmadaEm`, filtro `somenteConfirmadas` na agenda e `solicitacoes` em cada visita do histórico. Validado por `ContratoOpenApiSprint4Test` |
| Consulta e contagem de solicitações (T129) | `SolicitacaoConsultaService`, `SolicitacaoParticipanteRepository`, `SolicitacaoResponse`, `ContagemPendentesResponse` | Listagem paginada (`pagina` base 0, `tamanho` 1 a 100) com filtros opcionais `tipo` e `situacao`, ordenada com `PENDENTE` primeiro (`criadoEm ASC`), respondidas depois (`criadoEm DESC`) e desempate por `id`; contagem de pendentes separada por `reagendamento`, `retirada` e `total` |
| Regras de atendimento, recusa e fechamento automático (T130) | `RegraSolicitacao`, `AtendimentoSolicitacaoService`, `FechamentoDeSolicitacoes` | `atender` reagenda a visita na mesma transação seguindo o RF12 e limpa `presencaConfirmadaEm` (ajuste 5); `recusar` exige resposta de 5 a 500 caracteres após trim e rejeita `RETIRADA` com `409 RETIRADA_NAO_PODE_SER_RECUSADA` (regra 5). Bloqueio `PESSIMISTIC_WRITE` na ordem participação → visita → solicitação. `FechamentoDeSolicitacoes` já fecha reagendamentos pendentes no desfecho/cancelamento da visita (`DesfechoVisitaService`) e no encerramento do estudo (`EstudoTransicaoService`), e já expõe `recusarReagendamentosDaParticipacao` pronto para a T138 |
| Endpoints e Swagger (T131) | `SolicitacaoController`, `AtendimentoRequest`, `RecusaRequest` | Leitura para `COORDENADOR` e `PESQUISADOR` (`Permissoes.LEITURA`); escrita exclusiva de `COORDENADOR` (`Permissoes.ESCRITA_RECRUTAMENTO`). `403` para demais perfis |
| Aba Solicitações na web (T132) | `web/ClinicalStudyPB/src/api/solicitacoes.ts`, `src/pages/estudos/detalhe/solicitacoes/` (`AbaSolicitacoes.tsx`, `DialogoAtender.tsx`, `DialogoRecusar.tsx`, `mensagensSolicitacao.ts`), `EstudoDetalhePage.tsx` | Contador `"Solicitações (N)"` na aba (omite `(0)`); filtros `tipo` e `situacao` (padrão `PENDENTE`) sincronizados na URL; `DialogoAtender` reutiliza `FormularioDataHora` e pré-preenche `dataPreferida` quando dentro da janela; `DialogoRecusar` em duas etapas com contador de caracteres; pesquisador em modo somente leitura; `acoesDaSolicitacao` como ponto de encaixe único para `RETIRADA` |
| Presença confirmada na agenda e no histórico (T133) | `AgendaService`, `AgendaController`, `HistoricoParticipanteService`, `AgendaEstudoPage.tsx`, `VisitaAgendadaPage.tsx`, `FichaParticipantePage.tsx` | Selo `"Presença confirmada"` com data/hora na Agenda, detalhe da visita e histórico; filtro `"Somente confirmadas"` na Agenda (`?somenteConfirmadas=true`); histórico carrega todas as solicitações da participação em uma única consulta (`listarDaParticipacaoEmOrdemCronologica`, sem N+1) e exibe os pedidos de cada visita |
| Testes de backend e web (T134) | `AtendimentoSolicitacaoTest`, `FechamentoDeSolicitacoesTest`, `SolicitacaoEndpointTest`, `SolicitacaoConsultaTest`, `AgendaEndpointTest`, `HistoricoParticipanteEndpointTest`, `AbaSolicitacoes.test.tsx`, `DialogoAtender.test.tsx`, `DialogoRecusar.test.tsx`, `AgendaEstudoPage.test.tsx`, `FichaParticipantePage.test.tsx`, `VisitaAgendadaPage.test.tsx` | Backend: **1364 testes** (0 falhas), JaCoCo aprovado (`AtendimentoSolicitacaoService`: 100% linhas / 50% ramos; `FechamentoDeSolicitacoes`: 100% linhas / 100% ramos; `SolicitacaoConsultaService`: 100% linhas / 94,4% ramos), incluindo concorrência com `DisparoSimultaneo`. Web: **31 arquivos / 384 testes Vitest**, lint e build verdes |
| E2E Playwright e capturas (T135) | `web/ClinicalStudyPB/e2e/tests/solicitacoes-reagendamento.spec.ts`, `e2e/pages/SolicitacoesPage.ts`, `e2e/fixtures/index.ts`, `e2e/support/api.ts`, `docs/imagens/sprint4/rf19-*.png` | Coordenador atende um pedido e recusa outro, com verificação em `GET /api/me/pedidos` como cada participante; erro de data fora da janela mantendo `PENDENTE`; pesquisador em modo somente leitura. Provado com `--repeat-each=3` (11/11) e suíte completa (40/40) |

## 2. Como testar

### Suíte E2E web (sem depender do perfil `demo`)

Com o backend na porta `8081` (sem MSW na web) e a web construída servida na porta `5173`, em `web/ClinicalStudyPB`:

```bash
cp .env.e2e.example .env.e2e
npx playwright test e2e/tests/solicitacoes-reagendamento.spec.ts --repeat-each=3
```

> Na validação local da T135 (sem Docker Desktop ativo no momento), o backend real Spring Boot rodou na porta `8081` com as mesmas migrations Flyway (`V1` a `V7_26_1`) via `-Dspring-boot.run.useTestClasspath=true` (H2 em modo PostgreSQL) contra a build real do Vite (`vite preview`, MSW desligado): `11 passed` em `--repeat-each=3` e `40 passed` na suíte completa. No CI (`.github/workflows/ci.yml`), o job `e2e` executa a mesma suíte contra PostgreSQL 16.

### Demonstração manual com o perfil `demo`

1. Subir o ambiente demo (`docker compose down -v && docker compose up --build -d --wait`).
2. Entrar na web como coordenador (`demo.coordenador@clinicalstudy.test` / `senha-de-teste`) e abrir o estudo **"Demo - Solicitações do participante"**.
3. A aba exibe **Solicitações (2)** com os dois pedidos de reagendamento pendentes criados pelo `R__demo_26_solicitacoes.sql` (`CAND-002` com data preferida dentro da janela e `CAND-003` sem data preferida).

## 3. O que o PBI-28 (I5) reaproveita

| Item | Onde | Como usar no PBI-28 (T136 a T142) |
|---|---|---|
| Ponto de encaixe da aba Solicitações | `web/ClinicalStudyPB/src/pages/estudos/detalhe/solicitacoes/mensagensSolicitacao.ts` (`acoesDaSolicitacao`) e `AbaSolicitacoes.tsx` | `acoesDaSolicitacao` hoje retorna `['ATENDER', 'RECUSAR']` apenas para `REAGENDAMENTO` pendente e `COORDENADOR`, retornando `[]` para `RETIRADA`. Na **T140**, inclua o tipo de ação de retirada (ex.: `'RETIRAR'`) só para `solicitacao.tipo === 'RETIRADA'` (nunca `'RECUSAR'`) e renderize o botão **Registrar retirada** abrindo o `DialogoRetirada` existente (T104) preenchido. O filtro **Tipo** na `AbaSolicitacoes` já inclui `Retirada` (`RETIRADA`) |
| Cliente HTTP de solicitações | `web/ClinicalStudyPB/src/api/solicitacoes.ts` | Acrescentar `efetivarRetirada(solicitacaoId, dados)` chamando a operação 9 (`POST /api/solicitacoes/{solicitacaoId}/retirada`) na **T140** |
| Fechamento de reagendamentos na retirada | `backend/.../service/FechamentoDeSolicitacoes.java` (`recusarReagendamentosDaParticipacao`) | Já implementado com `@Transactional(propagation = Propagation.MANDATORY)` e `PESSIMISTIC_WRITE`, gravando exatamente `"participante retirado"` (`RESPOSTA_RETIRADA`) nos reagendamentos pendentes da participação sem alterar pedidos de retirada. Na **T138**, acrescente `atenderPedidoDeRetirada(...)` nesta mesma classe e chame ambos em `RetiradaService.registrar` |
| Serviço e controller de atendimento | `AtendimentoSolicitacaoService.java` e `SolicitacaoController.java` | Na **T138**, acrescente `efetivarRetirada(solicitacaoId, motivo, dataRetirada, usuarioId)` e o endpoint `POST /api/solicitacoes/{solicitacaoId}/retirada` (operação 9, `201` com `RetiradaResponse` e `Location` para `/api/participacoes/{id}/retirada`), reaproveitando o padrão de projeção inicial + bloqueio |
| Consulta única de solicitações no histórico | `HistoricoParticipanteService.java` (`solicitacoes.listarDaParticipacaoEmOrdemCronologica(participacaoId)`) | Na **T133**, o histórico passou a carregar **todas** as solicitações da participação (reagendamento e retirada) em uma única consulta. Na **T140** (`RQ-T140-05`), derive `pedidoRetirada` (e eventual contagem de reagendamentos pendentes) a partir dessa mesma lista já em memória, sem adicionar consulta ao banco |
| Helpers E2E de participante e Page Object | `web/ClinicalStudyPB/e2e/support/api.ts` (`participanteComConta`, `comoParticipante`, `pedirReagendamento`, `meusPedidos`) e `e2e/pages/SolicitacoesPage.ts` | Reutilize na **T142** para montar participantes com conta vinculada, enviar pedidos de retirada via `/api/me` e validar o atendimento na aba Solicitações e na ficha |

## 4. Atenção

- **Ordem de bloqueio contra deadlock (`RQ-T138-05`):** manter sempre **participação → visita → solicitação**. Em `RetiradaService.registrar`, cancele as visitas futuras primeiro (como já faz o RF16) e **depois** chame o `FechamentoDeSolicitacoes` (atender o pedido de retirada pendente e recusar reagendamentos pendentes com `"participante retirado"`).
- **Retirada nunca pode ser recusada (regra 5):** `AtendimentoSolicitacaoService.recusar` já responde `409 RETIRADA_NAO_PODE_SER_RECUSADA` para pedidos de retirada, e `FechamentoDeSolicitacoes.recusarReagendamentosDoEstudo` nunca toca pedidos de `RETIRADA`. Não adicione botão **Recusar** para `RETIRADA` na `AbaSolicitacoes`.
- **Não duplicar `DialogoRetirada` nem o cancelamento em cascata:** na T138, `efetivarRetirada` delega para `RetiradaService.registrar` com `solicitante = PARTICIPANTE` definido no servidor; na T140, parametrize o `DialogoRetirada` (T104) com valores iniciais, solicitante fixo e envio injetável, mantendo o RF16 direto funcionando igual.
- **Fixtures de teste na web (`RQ-T140-11`):** ao incluir `pedidoRetirada` em `HistoricoParticipanteResponse` e regenerar os tipos do `openapi-sprint3.yaml`, lembre de atualizar `historicoFixture` e demais fixtures de histórico para manter os testes existentes verdes.
- **Teste unitário de `RetiradaService` e revisão com I4 (`RQ-T138-10`):** ao injetar `FechamentoDeSolicitacoes` em `RetiradaService`, atualize `RetiradaServiceTest` e registre a revisão de I4 (dono da T102) no Pull Request da T138.
