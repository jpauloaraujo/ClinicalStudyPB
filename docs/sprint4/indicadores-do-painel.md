# Indicadores do painel do estudo (RF21)

> **Sprint 4** · PBI-29 · T143 · Responsável: I6
> **Situação:** definições **confirmadas pelo PO** em 07/12/2026 (seção 8) e implementadas no `PainelService` (T144, seção 9).
> Contrato: operações 10 e 11 do [`openapi-sprint4.yaml`](../api/openapi-sprint4.yaml) · DTOs `PainelEstudoResponse` e `ResumoDoEstudoResponse` · base: [regra 6 do planejamento](Planejamento_Sprint_4_ClinicalStudyPB.md) e [convenções da Sprint 4](../design/sprint4/00-convencoes-e-contrato-compartilhado.md) (ajustes 9, 12, 17 e 18).

Este documento é a fonte única das definições. O painel (T144 a T146), a visão geral da página inicial (T147), os testes (T148) e o relatório do PBI-30 (T150 a T155) usam estas fórmulas sem reescrevê-las.

## 1. Regras comuns a todos os indicadores

| # | Regra | Por quê |
|---|---|---|
| C1 | **Um único "agora".** O serviço lê `LocalDateTime.now(clock)` **uma vez** por resposta, com o `Clock` da aplicação (`app.fuso-horario`, padrão `America/Recife`), e usa esse valor em todas as contagens. Ele sai no campo `geradoEm`. "Hoje" é `agora.toLocalDate()` | O banco guarda `data_hora_agendada` como hora local do centro, sem fuso. Ler o relógio duas vezes poderia contar a mesma visita como pendente e como atrasada |
| C2 | **Escopo:** tudo é do estudo pedido (`candidatos.estudo_id`, `participacoes.estudo_id`) | — |
| C3 | **Ativos × histórico.** O que é **trabalho a fazer** (pendentes, atrasadas, não agendadas, confirmações) conta só participações `ATIVO`. O que é **fato passado** (realizadas, ausentes, canceladas) conta todas as participações, inclusive `RETIRADO` | Regra 6: "participantes retirados não entram nas pendências". Uma visita realizada antes da retirada continua tendo acontecido |
| C4 | Contagens são inteiros ≥ 0; estudo sem dados devolve zeros, nunca `null` | RQ-T144-05 |
| C5 | Estudo inexistente: 404 `RECURSO_NAO_ENCONTRADO` | Igual às outras operações do estudo |

## 2. Candidatos (`candidatos`)

| Campo | Definição | Fórmula | Demo | Leva a |
|---|---|---|---|---|
| `total` | Candidatos cadastrados no estudo | `count(*)` de `candidatos` do estudo | 5 | `/estudos/{id}/candidatos` |
| `cadastrado` | Situação `CADASTRADO` | `count(*) ... where situacao = 'CADASTRADO'` | 0 | `candidatos?situacao=CADASTRADO` |
| `emAvaliacao` | Situação `EM_AVALIACAO` | idem | 0 | `candidatos?situacao=EM_AVALIACAO` |
| `elegivel` | Situação `ELEGIVEL` | idem | 0 | `candidatos?situacao=ELEGIVEL` |
| `naoElegivel` | Situação `NAO_ELEGIVEL` | idem | 0 | `candidatos?situacao=NAO_ELEGIVEL` |
| `consentido` | Situação `CONSENTIDO` | idem | 0 | `candidatos?situacao=CONSENTIDO` |
| `incluido` | Situação `INCLUIDO` | idem | 5 | `candidatos?situacao=INCLUIDO` |

- Uma consulta `GROUP BY situacao`; `PainelEstudoResponse.CandidatosDoPainel.de(Map)` preenche com zero o que não vier e calcula `total` **como a soma das seis**.
- São seis situações, não as quatro do texto da T143 (ajuste 9): com quatro, a soma não bateria com o total.
- O candidato retirado continua `INCLUIDO` (a retirada muda a participação, não o candidato).
- Para o **pesquisador**, os números de candidatos aparecem sem link: ele não acessa a aba Candidatos (RQ-T146-06).

## 3. Participantes (`participantes`)

| Campo | Definição | Fórmula | Demo | Leva a |
|---|---|---|---|---|
| `ativos` | Participações `ATIVO` | `count(*)` de `participacoes` do estudo `where situacao = 'ATIVO'` | 4 | `participantes?situacao=ATIVO` |
| `retirados` | Participações `RETIRADO` | idem com `'RETIRADO'` | 1 | `participantes?situacao=RETIRADO` |
| `limite` | Limite de participantes do estudo | `estudos.limite_participantes` | 8 | — |
| `vagasRestantes` | Vagas ainda livres | `max(0, limite − (ativos + retirados))` | 3 | — |

- A vaga de quem foi retirado **continua ocupada** (RF16, igual ao `VagasResponse`). Por isso a barra de vagas da T146 mostra `ativos + retirados` de `limite`.
- O `max(0, …)` protege o caso de dados antigos acima do limite; a inclusão (RF11) já impede isso.
- Invariante (T148): `ativos + retirados + vagasRestantes = limite` sempre que `ativos + retirados ≤ limite`.

## 4. Visitas (`visitas`)

`agora` é o da regra C1. "Visita prevista" é uma linha de `visitas_planejadas` do estudo; "agendamento" é uma linha de `visitas_agendadas` (no máximo uma por participante e visita prevista, pela restrição `uk_visitas_agendadas_participacao_visita`).

| Campo | Definição | Fórmula | Participações | Demo | Leva a |
|---|---|---|---|---|---|
| `realizadas` | Visitas com desfecho realizado | `situacao = 'REALIZADA'` | todas | 1 | `agenda?situacao=REALIZADA` |
| `pendentes` | Agendadas, ainda por acontecer | `situacao = 'AGENDADA' and data_hora_agendada >= agora` | só `ATIVO` | 5 | `agenda?atrasada=false` |
| `atrasadas` | Agendadas cujo horário já passou, sem desfecho | `situacao = 'AGENDADA' and data_hora_agendada < agora` | só `ATIVO` | 1 | `agenda?atrasada=true` |
| `naoAgendadas` | Visitas previstas que o participante ativo ainda não tem agendadas | `ativos × previstas − agendamentos de ativos (qualquer situação)` | só `ATIVO` | 5 | `participantes?situacao=ATIVO` |
| `ausentes` | Visitas com desfecho ausência | `situacao = 'AUSENTE'` | todas | 0 | `agenda?situacao=AUSENTE` |
| `canceladas` | Visitas canceladas, inclusive pela retirada | `situacao = 'CANCELADA'` | todas | 1 | `agenda?situacao=CANCELADA` |
| `presencasConfirmadasProximos7Dias` | Pendentes com presença confirmada até o fim do 7º dia | pendentes `and presenca_confirmada_em is not null and data_hora_agendada < (hoje + 8 dias) 00:00` | só `ATIVO` | 0 | `agenda?confirmada=true&atrasada=false&ate=<hoje+7>` |

Detalhes que fixam cada número:

- **Pendente × atrasada.** O corte é o instante `agora`, não o dia: uma visita de hoje às 08:00 consultada às 10:00 já é atrasada (é assim que o E2E da T149 cria uma atrasada, ajuste 17). `pendentes + atrasadas` = todas as `AGENDADA` de ativos.
- **Não agendadas.** Para cada participante ativo, cada visita prevista sem nenhum agendamento conta 1. Um agendamento em **qualquer** situação (inclusive `CANCELADA`) conta como "agendada": a visita cancelada já aparece em `canceladas` e não pode ser contada duas vezes. O resultado nunca é negativo (a restrição de unicidade garante, e a consulta aplica `max(0, …)` por segurança). É a mesma regra do histórico do participante (`SituacaoNoHistorico.NAO_AGENDADA`).
- **Retirado.** As visitas futuras de quem sai são canceladas pela retirada (RF16) e entram em `canceladas`; as que ele não tinha agendado **não** entram em `naoAgendadas`.
- **Próximos 7 dias.** O intervalo vai de `agora` (inclusive) até o fim do dia `hoje + 7` (inclusive), igual ao filtro `ate=<hoje+7>` da agenda (que usa `ate.atTime(LocalTime.MAX)`). Como só conta pendentes, nunca inclui atrasadas.
- **Não confundir com o histórico.** No `HistoricoParticipanteResponse.ResumoDoHistorico`, `pendentes = agendadas + naoAgendadas` e não separa atrasadas. No painel, `pendentes` são só as agendadas de agora em diante. Os nomes ficam como estão para não quebrar a Sprint 3; a tela do painel usa os rótulos "Pendentes (agendadas)" e "Atrasadas".
- **Links e números iguais.** Os links da agenda dependem do parâmetro `atrasada` (ajuste 18, criado na T146), que precisa usar o mesmo corte e o mesmo filtro de participantes ativos. A T148 confere que o total de `agenda?atrasada=true` é igual a `visitas.atrasadas` (RQ-T148-04).

## 5. Pedidos (`pedidos`)

| Campo | Definição | Fórmula | Demo | Leva a |
|---|---|---|---|---|
| `reagendamentoPendentes` | Pedidos de reagendamento sem resposta | `solicitacoes_participante` do estudo com `tipo = 'REAGENDAMENTO' and situacao = 'PENDENTE'` | 2 | `solicitacoes?situacao=PENDENTE&tipo=REAGENDAMENTO` |
| `retiradaPendentes` | Pedidos de retirada sem resposta | idem com `tipo = 'RETIRADA'` | 1 | `solicitacoes?situacao=PENDENTE&tipo=RETIRADA` |

- Os mesmos números da operação 5 (`ContagemPendentesResponse`, T129): a T144 pode reaproveitar a consulta.
- Um pedido de retirada pendente em estudo encerrado continua contando (ajuste 7): ele ainda está sem resposta.

## 6. Resumo dos estudos (operação 11, `ResumoDoEstudoResponse`)

Uma linha para **cada estudo cadastrado** (pesquisador e coordenador leem todos, como em `GET /api/estudos`).

| Campo | Definição | Igual a, no painel do estudo |
|---|---|---|
| `incluidos` | Participações do estudo (ativos + retirados) | `participantes.ativos + participantes.retirados` |
| `limite` | Limite de participantes | `participantes.limite` |
| `visitasAtrasadas` | Visitas atrasadas de ativos | `visitas.atrasadas` |
| `pedidosPendentes` | Pedidos pendentes de reagendamento e de retirada | `pedidos.reagendamentoPendentes + pedidos.retiradaPendentes` |

- **Ordem:** `visitasAtrasadas + pedidosPendentes` decrescente e, no empate, `titulo` crescente. A web mantém a ordem do servidor (RQ-T147-03).
- Cada linha leva ao painel do estudo, `/estudos/{id}/resumo`.
- Sem estudos, lista vazia. Estudo sem participantes aparece com zeros.
- Demo ("Demo - Solicitações do participante"): `incluidos 5, limite 8, visitasAtrasadas 1, pedidosPendentes 3`.

## 7. Exemplo completo com os dados de demonstração

Banco novo com os scripts `R__demo_26_solicitacoes.sql` e `R__demo_28_pedidos_retirada.sql` (D = dia da carga; todos incluídos em D-5; visitas previstas Triagem, Retorno A e Retorno B):

| Participante | Situação | Triagem | Retorno A | Retorno B | Pedido pendente |
|---|---|---|---|---|---|
| CAND-001 | ATIVO | `REALIZADA` D-5 | `AGENDADA` D+5 09:00 | `AGENDADA` D+25 09:00 | — |
| CAND-002 | ATIVO | `AGENDADA` D-5 14:00 → **atrasada** | `AGENDADA` D+6 10:00 | não agendada | reagendamento |
| CAND-003 | ATIVO | não agendada | `AGENDADA` D+4 11:00 | não agendada | reagendamento |
| CAND-004 | ATIVO | não agendada | `AGENDADA` D+7 15:00 | não agendada | retirada |
| CAND-005 | RETIRADO | — | `CANCELADA` (retirada) | — | — (retirada atendida) |

Conta, indicador por indicador:

- `realizadas` = 1 (CAND-001 Triagem) · `ausentes` = 0 · `canceladas` = 1 (CAND-005, conta mesmo retirado).
- `pendentes` = 5 (CAND-001 ×2, CAND-002, CAND-003, CAND-004; a de CAND-004 em D+7 15:00 é futura).
- `atrasadas` = 1 (CAND-002 Triagem).
- `naoAgendadas` = 4 ativos × 3 previstas − 7 agendamentos de ativos (3 + 2 + 1 + 1) = **5**.
- `presencasConfirmadasProximos7Dias` = 0 (nenhuma confirmação nos scripts; depois do fluxo Maestro do RF19 o número muda).
- `participantes` = 4 ativos, 1 retirado, limite 8, `vagasRestantes` = 8 − 5 = 3.
- `candidatos` = 5, todos `INCLUIDO`.
- `pedidos` = 2 reagendamentos e 1 retirada pendentes.

```json
{ "candidatos": { "total": 5, "cadastrado": 0, "emAvaliacao": 0, "elegivel": 0, "naoElegivel": 0, "consentido": 0, "incluido": 5 },
  "participantes": { "ativos": 4, "retirados": 1, "limite": 8, "vagasRestantes": 3 },
  "visitas": { "realizadas": 1, "pendentes": 5, "atrasadas": 1, "naoAgendadas": 5, "ausentes": 0, "canceladas": 1,
               "presencasConfirmadasProximos7Dias": 0 },
  "pedidos": { "reagendamentoPendentes": 2, "retiradaPendentes": 1 } }
```

Os números valem **no dia da carga**: depois de alguns dias as visitas futuras viram atrasadas, e os E2E e o fluxo Maestro mudam os dados. Para conferir, recrie o banco (`docker compose down -v && docker compose up --build -d --wait`).

## 8. Confirmação do PO (RQ-T143-08)

**Situação: confirmada.** O PO (I2) deixou as definições a critério do responsável pelo PBI-29 (I6), que adotou as propostas deste documento sem mudança. Decisões registradas:

| # | Pergunta | Decisão |
|---|---|---|
| 1 | Visitas realizadas, ausentes e canceladas contam também os participantes retirados? | **Sim.** São histórico: o que aconteceu antes da retirada continua tendo acontecido |
| 2 | Uma visita de hoje cujo horário já passou, sem desfecho, é atrasada? | **Sim.** O corte é o horário (`agora`), não o dia, igual ao filtro `atrasada` da agenda |
| 3 | Uma visita prevista cujo agendamento foi cancelado conta como "não agendada"? | **Não.** Ela já está em canceladas; contar nas duas somaria a mesma visita duas vezes |
| 4 | As vagas restantes descontam os retirados? | **Sim.** A vaga do retirado continua ocupada (RF16) |
| 5 | O painel mostra as seis situações de candidato? | **Sim** (ajuste 9): com quatro, a soma não bate com o total |
| 6 | A visão geral ordena por `visitasAtrasadas + pedidosPendentes` e depois pelo título? | **Sim**, título sem diferenciar maiúsculas e minúsculas |

| Data | Quem | Resposta | Mudou alguma definição? |
|---|---|---|---|
| 07/12/2026 | I2 (PO) | Delegou a decisão a I6; as seis propostas acima foram adotadas | Não |

Uma mudança futura em qualquer definição entra **neste arquivo, no contrato e no `PainelService` no mesmo Pull Request**, junto com os testes.

## 9. Implementação (T144)

`PainelService` (`service/PainelService.java`) faz todas as contagens no banco, com `GROUP BY` e `CASE`, sem carregar entidades e em número fixo de consultas:

| Bloco | Consulta | Painel | Visão geral |
|---|---|---|---|
| Estudo | `EstudoRepository.buscarDadosDoPainel` / `listarDadosDoPainel` (projeção) | 1 | 1 |
| Candidatos | `CandidatoRepository.contarPorSituacaoNoEstudo` | 1 | — |
| Participantes | `ParticipacaoRepository.contarPorEstudoESituacao` | 1 | 1 |
| Visitas previstas | `VisitaPlanejadaRepository.contarDoEstudo` | 1 | — |
| Visitas | `VisitaAgendadaRepository.contarParaOPainel` (um `SUM(CASE …)` por indicador, agrupado por estudo) | 1 | 1 |
| Pedidos | `SolicitacaoParticipanteRepository.contarPorEstudoETipo` | 1 | 1 |
| **Total** | | **6** | **4** |

- O painel e a visão geral usam **as mesmas consultas** (filtradas por uma lista de estudos): cada fórmula existe uma vez só.
- `naoAgendadas = max(0, ativos × previstas − agendamentosDeAtivos)` é calculado no serviço, com os três números vindos do banco.
- A janela das presenças confirmadas é `agora ≤ data < (hoje + 8 dias) 00:00`.
- **Para o relatório (T151):** use `doEstudo(estudoId, agora)` ou os métodos por bloco `candidatos`, `participantes`, `visitas(estudoId, agora)` e `pedidos`, que devolvem os mesmos números do painel. Os métodos por bloco não conferem se o estudo existe.
- Testes: `PainelServiceTest` (valores conhecidos, fronteiras de tempo, retirados, estudo vazio, isolamento, ordem e número de consultas) e `PainelDemoTest` (os números da seção 7 sobre a carga do perfil `demo`).
