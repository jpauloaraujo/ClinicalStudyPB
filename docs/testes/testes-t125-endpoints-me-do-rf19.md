# Testes da T125 · Endpoints /me do RF19 e Swagger

> Executados em 01/12/2026, na branch `feat/task125-endpoints-me-rf19`, criada a partir da branch da T124 (`feat/task124-regras-confirmacao-reagendamento`, PR #63 ainda aberto, sobre `origin/develop` `dd5723e`). Casos e matriz de requisitos: [plano da T125](../design/sprint4/T125-plano-de-implementacao.md). Máquina local com JDK 23 (o CI e o Docker usam Java 21).

## 1. Resultado

| Execução | Banco | Testes | Falhas | Erros | Ignorados |
|---|---|---|---|---|---|
| Suíte completa (`mvnw verify -Djacoco.haltOnFailure=true`) | H2 | 1214 | 0 | 0 | 0 |
| Suíte completa (`mvnw test`) | PostgreSQL 16 descartável (`postgres:16-alpine`, porta 5436; o CI usa `postgres:16`) | 1214 | 0 | 0 | 0 |
| App: `npm run typecheck` e `npm test` | — | 211 (18 suítes) | 0 | 0 | 0 |
| Web: `npm run build` | — | build concluído | — | — | — |

- **60 testes novos** no backend (1154 da T124 → 1214): `SolicitacaoMeEndpointTest` 38, `SwaggerSprint4Test` 12 e 10 em `MinhasVisitasServiceTest` (de 11 para 21). Os 1154 da T124 incluíam 1 ignorado, o `@Disabled("T125")` do contrato da Sprint 4; ele foi ativado (RQ-T125-11), por isso a suíte agora tem **0 ignorados**.
- **Cobertura de linhas** (JaCoCo): `MeController` 16/16, `MinhasVisitasService` 70/70 (ramos 29/30), `SelosDaVisita` 2/2. Código de negócio (`domain` + `service`): **99,6%** (1364 de 1370 linhas), acima do mínimo de 80% e da meta da fatia (90%). Os DTOs novos ficam fora do cálculo do CI, mas são exercitados pelos testes de endpoint.
- **Duas falhas de teste durante a implementação**, registradas antes de corrigidas, ambas **fechadas** (as rodadas seguintes passaram nos dois bancos): [D-T125-01](registro-de-defeitos.md#d-t125-01--minhasvisitasendpointtestsemnmaisum-esperava-no-máximo-8-consultas-e-a-listagem-passou-a-fazer-9) (teto desatualizado de um teste da Sprint 3) e [D-T125-02](registro-de-defeitos.md#d-t125-02--a-resposta-da-confirmação-trazia-presencaconfirmadaem-com-precisão-que-o-banco-não-guarda) (defeito do código: precisão de data e hora). Nenhum teste foi excluído.
- Uma primeira execução da suíte completa foi **encerrada pelo sistema por falta de memória**, antes de terminar; nada falhou. Foi refeita, inteira, nos dois bancos.
- Estes resultados são locais. O resultado do CI fica registrado no Pull Request.

## 2. O que cada classe cobre

| Classe | Casos do plano | O que prova |
|---|---|---|
| `SolicitacaoMeEndpointTest` (novo, banco e tokens reais, sem `@Transactional`) | CT-01 a CT-17 | Os três endpoints; 401; 403 de administrador, pesquisador e coordenador nas três operações; 404 igual para visita alheia e inexistente; 409 de presença e de pedido duplicados; 400 de motivo, data e corpo; id de participante ignorado; resposta só com os campos do contrato; selos nas próximas; histórico sem ações; consultas que não crescem; pendentes duplicadas |
| `SwaggerSprint4Test` (novo) | CT-20 | Para cada operação do catálogo: as respostas do Swagger são as do contrato, o schema de sucesso é o mesmo, os códigos de regra aparecem na descrição na ordem do contrato e nenhuma operação recebe id de participante |
| `MinhasVisitasServiceTest` (alterado, Mockito) | CT-14 a CT-19 | Os selos por visita (livre, pedido pendente, retirada pendente só da participação certa, presença confirmada com fuso, regra que nega); uma única consulta de pendentes; duplicata; histórico com `false`; `detalhar` igual ao item da lista; conta sem participação não consulta pedidos |
| `ContratoOpenApiSprint4Test` (alterado) | — | `pendenteAte` das três operações virou `null` e o `@Disabled` saiu: o contrato **não promete endpoint inexistente** e todo endpoint da Sprint 4 publicado está no YAML |
| `ContratoOpenApiSprint3Test` (alterado) | — | `MinhaVisitaResponse` com os cinco campos novos, no final, e os três booleanos obrigatórios |
| `MinhasVisitasEndpointTest` (alterado) | — | O teto de consultas passou de 8 para 10 (D-T125-01); a igualdade entre 3 e 15 visitas, a prova contra N+1, ficou igual |
| `support/CenarioSolicitacao` (alterado) | — | `novaConta(senhaCodificada)`: conta que entra de verdade pela API |

Mapa dos casos do plano (seção 6 do plano):

| CT | Cenário | Onde |
|---|---|---|
| CT-01, CT-19 | Confirmar devolve 200, igual ao item de próximas | `confirmaPresenca`; `detalharIgualAoItemDaLista` |
| CT-02 | Pedir devolve 201, visita inalterada; data opcional; motivo aparado | `pedeReagendamentoComDataPreferida`, `pedeReagendamentoSemDataPreferida` |
| CT-03, CT-04 | Lista ordenada; vazia; retirada sem visita | `listaOsPedidosDaConta`, `listaVazia`, `retiradaNaListaSemVisita` |
| CT-05, CT-06 | 401 e 403 (3 + 9 combinações) | `semTokenDevolve401`, `outrosPerfisDevolve403` |
| CT-07 | 404 igual para visita alheia e inexistente | `visitaAlheiaOuInexistenteDevolve404` |
| CT-08, CT-09 | 409 com a mensagem do YAML | `confirmarDuasVezes`, `pedirDuasVezes` |
| CT-10, CT-11 | 400 de motivo (6 valores), 501 caracteres antes do 409, data de ontem e de hoje, corpo ausente e data fora do formato | `motivoAusenteOuCurto`, `motivoLongoDemais`, `dataPreferidaNoPassado`, `corpoInvalido` |
| CT-12, CT-13 | Id de participante ignorado; campos da resposta | `idDeParticipanteNaoEAceito`, `respostaSemDadoDeOutrem` |
| CT-14, CT-15 | Selos nas próximas e no histórico | `selosNasProximas`, `retiradaPendenteEscondeAsAcoes`, `historicoSemAcoes` e os do serviço |
| CT-16 | Consultas não crescem (1 contra 12 visitas, com pedidos) | `consultasNaoCrescemComAsVisitas`; `umaConsultaDePendentesParaTodasAsVisitas` |
| CT-17, CT-18 | Duplicata; sem participação | `pendentesDuplicadasUsamAMaisRecente`, `semParticipacaoNaoConsultaPedidos` |
| CT-20 | Swagger × contrato | `SwaggerSprint4Test` |

## 3. Matriz de rastreabilidade

| RQ | Resumo | Arquivo · símbolo | Testes | Estado |
|---|---|---|---|---|
| RQ-T125-01 | Confirmação devolve 200 com a visita | `MeController.confirmarPresenca`, `MinhasVisitasService.detalhar` | CT-01, 19 | ✅ |
| RQ-T125-02 | Pedido devolve 201 | `MeController.pedirReagendamento`, `MinhaSolicitacaoResponse` | CT-02, 11 | ✅ |
| RQ-T125-03 | Lista do participante | `MeController.pedidos` | CT-03, 04 | ✅ |
| RQ-T125-04 | `@Size(max = 500)` sem `@NotBlank` | `PedidoReagendamentoRequest` | CT-10 | ✅ |
| RQ-T125-05 | Cinco campos novos na visita | `MinhaVisitaResponse`, `SelosDaVisita` | CT-01, 14, 19; contrato da Sprint 3 | ✅ |
| RQ-T125-06 | Mocks e fixtures do app | `api/mocks/dados.ts` e três fixtures de teste | `typecheck`, `npm test` | ✅ |
| RQ-T125-07 | Consultas não crescem com as visitas | `pendentesDasParticipacoes`, `MinhasVisitasService.converter` | CT-16, 17, 18 | ✅ |
| RQ-T125-08 | Histórico com os dois booleanos `false` | `MinhasVisitasService.historico` | CT-15 | ✅ |
| RQ-T125-09 | 401, 403, 404 e 409 | `MeController`, `ApiExceptionHandler` | CT-05 a 09 | ✅ |
| RQ-T125-10 | `@Operation` e Swagger × YAML | `@ApiResponses`, `openapi-sprint3.yaml` | CT-20 | ✅ (conferência manual no Swagger UI não feita; ver seção 4) |
| RQ-T125-11 | `@Disabled` removido e tipos regenerados | `ContratoOpenApiSprint4Test`, `schema-*.d.ts` | contratos das três sprints; `typecheck`; `build` | ✅ |
| RQ-T125-12 | Acesso pelo `AcessoParticipante` | serviço da T124 (`idsDaVisita`) | CT-07, 12 | ✅ |

## 4. Limites e pontos para a revisão

- **Conferência manual do Swagger UI** (passo 3 da seção 6.4 do plano) **não foi feita**. O `SwaggerSprint4Test` cobre respostas, schema de sucesso e ordem dos códigos; texto e exemplos de erro do UI não foram lidos a olho.
- **O backend em Docker não foi reconstruído** com este código. Os testes rodaram no Maven; antes de usar o app no emulador, `docker compose up --build -d`.
- **Depende do PR #63 (T124).** Se ele mudar antes do merge, rebasear esta branch.
- **Tipos gerados do app:** `schema-sprint3.d.ts` mudou em cerca de 470 linhas, porque estava desatualizado em relação ao YAML antes desta task; a parte da T125 são os campos novos de `MinhaVisitaResponse` e `PedidoPendenteResponse`.
- **Mocks do app:** foi mantida **uma** próxima visita no mock, para não alterar os testes existentes; a T126 acrescenta as variações (confirmada, com pedido) de que precisar.
- **Concorrência por HTTP e matriz completa dos códigos** são da T127; aqui há fumaça, permissões e dois 409.
- O app ainda não mostra os selos nem os botões: são da T126.
