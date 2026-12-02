# Testes da T127 (backend) · RF19

> Executados em 01/12/2026, na branch `feat/task127-backend-testes-rf19`, criada a partir de `feat/task125-endpoints-me-rf19` (`8baa227`). Plano e casos: [plano da T127 (backend)](../design/sprint4/T127-backend-plano-de-implementacao.md). Máquina local com JDK 23 (o CI usa Java 21).
> Os testes de componente do app (RQ-T127-07) **não** fazem parte deste registro: dependem das telas da T126 e ficam para a T127-app.

## 1. Resultado

| Execução | Banco | Testes | Falhas | Erros | Ignorados |
|---|---|---|---|---|---|
| `mvnw verify -Djacoco.haltOnFailure=true` | H2 | 1233 | 0 | 0 | 0 |
| `mvnw test` | PostgreSQL 16 descartável (`postgres:16-alpine`, porta 5437; o CI usa `postgres:16`) | 1233 | 0 | 0 | 0 |

- **19 testes novos** sobre os 1214 da T125: `SolicitacaoConcorrenciaEndpointTest` 4, `SolicitacaoIsolamentoEndpointTest` 7 (com as execuções parametrizadas) e 8 casos de `SolicitacaoMeEndpointTest` (de 38 para 46: a matriz de impedimentos por HTTP, `impedimentoDevolve409PorCodigo`).
- **Nenhuma falha** durante a implementação; nenhum defeito `D-T127-NN` aberto. Nenhum teste foi excluído nem enfraquecido.
- Resultados locais. O do CI (inclusive o job `Backend (testes no PostgreSQL)`) fica registrado no Pull Request.

## 2. Cobertura (RQ-T127-08)

JaCoCo, `target/site/jacoco/jacoco.csv`:

| Classe | Linhas | Ramos |
|---|---|---|
| `RegraSolicitacao` | 45 de 45 (100%) | 30 de 30 |
| `SolicitacaoParticipanteService` | 56 de 56 (100%) | 2 de 2 |

Meta da fatia (90%) e mínimo do projeto (80%) atendidos; o portão `-Djacoco.haltOnFailure=true` passou.

## 3. Matriz de rastreabilidade

| RQ | Onde está coberto | Estado |
|---|---|---|
| RQ-T127-01 Matriz das regras | `RegraSolicitacaoTest` (T124): cada situação da visita diferente de `AGENDADA`, visita passada e fronteira, estudo fora de recrutamento/execução, retirado, retirada pendente, já confirmada, pedido pendente, ordem dos códigos. "De outro participante" não é regra pura: é o 404 de `AcessoParticipante`, em `SolicitacaoParticipanteServiceTest` (CT-13) e no CT-06 abaixo | ✅ (existente, conferido) |
| RQ-T127-02 Endpoints | `SolicitacaoMeEndpointTest`: 200, 201, 400, 401, 403 (três perfis), 404 e 409 por código; agora com o formato único conferido por `FormatoDeErro` em 400, 403, 404 e 409, e sem vazamento no 401 | ✅ |
| RQ-T127-03 Isolamento | `SolicitacaoIsolamentoEndpointTest` CT-06 a CT-10 | ✅ |
| RQ-T127-04 Concorrência | `SolicitacaoConcorrenciaEndpointTest` CT-01 a CT-04 (por HTTP) | ✅ |
| RQ-T127-05 Consultas | `SolicitacaoMeEndpointTest.consultasNaoCrescemComAsVisitas`: igual com 1, 10 e 12 visitas | ✅ |
| RQ-T127-06 PostgreSQL | Os mesmos 1233 testes no PostgreSQL 16; no CI, job `Backend (testes no PostgreSQL)` | ✅ local; CI pendente |
| RQ-T127-07 Componentes do app | Fora deste registro (T127-app, depende da T126) | ⬜ |
| RQ-T127-08 JaCoCo | Seção 2 | ✅ |

## 4. O que cada classe nova prova

| Classe | Casos | O que prova |
|---|---|---|
| `SolicitacaoConcorrenciaEndpointTest` (sem `@Transactional`) | CT-01 a CT-05 | Quatro confirmações simultâneas: status `[200,409,409,409]`, todos os 409 com `PRESENCA_JA_CONFIRMADA`, nenhum 5xx, `versao` = 1. Quatro pedidos: `[201,409,409,409]`, 409 com `PEDIDO_REAGENDAMENTO_PENDENTE`, **uma** linha, e o 201 devolve o motivo que ficou gravado. Três rodadas de cada (CT-05). Oito chamadas misturadas: as duas ações não se impedem. A e B juntos na visita de A: A é atendido, B sempre recebe 404 |
| `SolicitacaoIsolamentoEndpointTest` | CT-06 a CT-10 | B recebe o mesmo 404 do id inexistente (a mensagem, sem o id, é igual) nas duas ações, e nada de A muda; B não lista pedidos de A nem vê visitas, selos ou histórico de A; A e B agindo juntos, cada um na sua visita, não se bloqueiam; id de A no corpo e na consulta com o token de B é ignorado |

Apoios reaproveitáveis em `src/test/.../support`: `AcaoDoParticipante` (enum; uma ação nova é uma constante), `DisparoSimultaneo` (largada simultânea, só resultados) e `FormatoDeErro` (formato único e ausência de vazamento).

## 5. Limites e desvios

- **`participanteComConta` não foi criado em `CenarioRecrutamento`** (a task lista). `CenarioSolicitacao` (T124/T125) já faz esse papel, direto no banco e com o relógio da aplicação (decisão D2 do plano).
- `SolicitacaoConcorrenciaTest` (T124, no serviço) não foi alterado nem migrado para `DisparoSimultaneo` (D3).
- Os testes de concorrência só afirmam resultados, nunca tempos. A passagem na primeira execução não foi acompanhada de mutação do código; a garantia vem de `containsExactly(200, 409, 409, 409)`, que falharia sem o bloqueio.
- O working tree tinha, ao começar, alterações em `mobile/` (mocks e utilitários de datas) que **não** são desta task e não entram neste trabalho.
- Pendências: CI do Pull Request e revisão.
