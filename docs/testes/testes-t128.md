# Testes da T128 · E2E mobile, dados de demonstração e passagem de bastão (RF19)

> Executados em 02/12/2026, na branch `feat/task128-e2e-demo-rf19` (a partir de `feat/task127-backend-testes-rf19`, com a `develop` incorporada para trazer as telas da T126). Plano: [T128-plano-de-implementacao.md](../design/sprint4/T128-plano-de-implementacao.md). Sem commit e sem Pull Request.

## 1. Resultado

| Execução | Testes | Falhas | Observação |
|---|---|---|---|
| Backend H2: `DemoSolicitacoesTest`, `DemoDataIntegrationTest`, `DemoContaParticipanteTest` | 25 | 0 | 7 novos + 12 e 6 existentes |
| Backend H2: `Demo*` (todos), `AgendamentoEndpointTest`, `HistoricoParticipanteEndpointTest`, `ResultadoAtividadeEndpointTest`, `RetiradaEndpointTest` | 76 | 1 → 0 | a falha era do teste novo (D-T128-03), corrigida e confirmada na rodada de 25 acima; as demais classes passaram na primeira rodada |
| Backend H2: `DemoSolicitacoesEndpointTest` | 4 | 0 | roteiro do Maestro pela API |
| Backend **PostgreSQL 16** descartável (porta 55433): `DemoSolicitacoesEndpointTest` + `DemoContaParticipanteTest` | 10 | 0 | o script 26 roda no PostgreSQL real, dentro da transação do teste |
| App: `identificadores-solicitacoes-e2e.test.tsx` | 12 | 0 | lê o YAML do fluxo |
| App: `npm run typecheck` | — | 0 erros | depois de tirar `fs`, `path` e `__dirname` do teste (o app não tem tipos do Node) |
| **Maestro em emulador** | — | — | **Não executado** (sem `adb`, emulador nem `maestro` na máquina) |

**Não rodado nesta task:** suíte completa do backend com JaCoCo e suíte completa do app (a T128 não altera código de produção; o CI roda as duas). `scripts/verificar-*.py` não foram executados; foram **lidos**: usam só estudos criados por eles mesmos e o estudo de recrutamento `…0102`, e as contagens que fazem (`totalElementos` 6, 5 e 3) são de candidatos desse estudo, que o script 26 não toca.

## 2. O que cada arquivo cobre

| Arquivo | Requisitos | O que prova |
|---|---|---|
| `DemoSolicitacoesTest` (backend) | RQ-01 a 04 | CT-01 estudo `EXECUCAO`, limite 8, critério, 3 visitas previstas, atividades, 3 candidatos incluídos com avaliação aprovada, consentimento e participação em D-5. CT-02 as 6 visitas agendadas nas datas e horas da seção 7 das convenções e a janela do Retorno A. CT-03 conta `PARTICIPANTE`, senha de teste, vínculo com `CAND-001` e as outras duas contas intactas. CT-04 exatamente dois pedidos `PENDENTE` de reagendamento (um com data preferida D+9 e outro sem). CT-05 duas execuções não duplicam e preservam alteração do usuário. CT-06 o escopo da Sprint 3 não muda. CT-07 sem os usuários demo o script não insere nada |
| `DemoSolicitacoesEndpointTest` (backend) | RQ-06, 07 | Roteiro do fluxo Maestro pela API sobre os dados reais: próximas (A antes de B), confirmar o A (200, selo, 409 `PRESENCA_JA_CONFIRMADA` na repetição), motivo curto (400 `MOTIVO_OBRIGATORIO`), pedido do B (201, `PENDENTE`, 409 `PEDIDO_REAGENDAMENTO_PENDENTE` na repetição), "Meus pedidos"; os pedidos de `CAND-002` e `CAND-003` não aparecem para a conta e dão 404 se ela tentar agir nas visitas deles |
| `DemoDataIntegrationTest` (alterado) | RQ-05, 06 | Mesmos valores esperados, agora com escopo por estudo |
| `identificadores-solicitacoes-e2e.test.tsx` (app) | RQ-07 a 09 | Todo `id:` e todo texto citado em `fluxo-solicitacoes.yaml` e nos subfluxos existe em alguma tela renderizada (login, Visitas, detalhe nos três estados, formulário com motivo curto e data no passado, Meus pedidos, Perfil) |

## 3. Testes antigos alterados (registro)

| Arquivo | Mudança | Motivo |
|---|---|---|
| `DemoDataIntegrationTest` | `contagens` passou a delegar para `BancoDemo.contagens(jdbc, ESTUDOS_DA_SPRINT3)`; filtro de estudo em `where c.codigo = 'CAND-005'`, `'CAND-004'` e `<= 'CAND-003'`; perfis `demo.%` sem `demo.solicitante`; situações e visitas do coordenador só do estudo de acompanhamento; vínculos de conta contados só nos estudos da Sprint 3 (2); a constante local `TABELAS` foi para o `BancoDemo` | O estudo novo repete os códigos `CAND-001` a `CAND-003` e acrescenta uma conta e 6 visitas (D-T128-02) |

**Nenhum valor esperado mudou e nenhuma asserção foi removida ou enfraquecida.** Os testes `Demo*` antigos e os de endpoint que carregam `db/demo` passaram sem outra alteração.

## 4. Defeitos e falhas durante a implementação

Registrados em [registro-de-defeitos.md](registro-de-defeitos.md) antes da correção:

| ID | Resumo | Origem |
|---|---|---|
| D-T128-01 | O botão "Enviar pedido" fica desabilitado com motivo curto, então `rf19-erro-motivo` não pode ser capturado; a captura do erro passou a ser `rf19-erro-data-preferida` | Plano (suposição sobre a tela); código do app está certo |
| D-T128-02 | Consultas globais do `DemoDataIntegrationTest` (3 falhas) e escopo com 3 estudos em vez de 5 (os dois do seed da V2 também contam) | Teste |
| D-T128-03 | O banco migrado no perfil demo já aplica o script 26; não existe estado "antes" no mesmo banco | Teste |

## 5. Desvios do plano

| # | Desvio | Motivo |
|---|---|---|
| 1 | Captura `rf19-erro-data-preferida` no lugar de `rf19-erro-motivo` | D-T128-01 |
| 2 | `ESTUDOS_DA_SPRINT3` tem 5 estudos (seed da V2 + 3 demo) | D-T128-02; o P0 do plano pedia listar os estudos e foi feito só depois da falha |
| 3 | Não foi escrito o CT-08 do plano (retirada), nem foram removidos os testes: é da T142 | Fora do escopo |
| 4 | Execução do script no PostgreSQL feita pelo `DemoSolicitacoesEndpointTest` (que usa o banco configurado) e não por `psql` com duas cargas; a idempotência em duas cargas é do `DemoSolicitacoesTest` (H2). O job `Backend (testes no PostgreSQL)` do CI roda o mesmo teste | Os testes `Demo*` de carga usam H2 fixo; o de endpoint aceita PostgreSQL |
| 5 | O teste Jest lê o arquivo com `jest.requireActual('fs')` e `process.cwd()` | O app não tem os tipos do Node (o `typecheck` falhou com `fs` e `__dirname`) |
| 6 | Branch criada a partir da T127 com a `develop` incorporada (conflito de uma linha no README da sprint, resolvido mantendo T126 🟡 e T127 🟡) | O PR #66 (T127) ainda estava aberto |

## 6. Pendências

- **RQ-T128-10:** executar `fluxo-solicitacoes.yaml` em emulador, copiar as quatro capturas `rf19-*` para `docs/imagens/sprint4/` e atualizar [e2e-mobile-evidencia.md](../sprint4/e2e-mobile-evidencia.md) e o README. O fluxo não foi validado pelo Maestro; pode precisar de ajuste de sintaxe (por exemplo `enabled: false` no `assertVisible`) ou de texto na primeira execução.
- CI do Pull Request (backend em H2 e PostgreSQL, app).
