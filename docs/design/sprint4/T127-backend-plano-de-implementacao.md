# T127 (backend) · Plano de implementação: testes de backend do RF19

> **Sprint 4** · PBI-26 · RF19 · **Estimativa da task:** 3h (o backend é cerca de 2h30; os componentes do app ficam para a T127-app)
> **Plano escrito em:** 01/12/2026 · **Situação:** implementado e testado em 01/12/2026 (resultados em [testes-t127-backend.md](../../testes/testes-t127-backend.md)); sem commit, sem PR
> **Fontes:** [documento da task](T127-testes-de-backend-e-de-componente-do-rf19-no-app.md), [convenções](00-convencoes-e-contrato-compartilhado.md), [plano da T124](T124-plano-de-implementacao.md), [plano da T125](T125-plano-de-implementacao.md) e os testes que já existem na branch `feat/task125-endpoints-me-rf19` (`8baa227`).

## 1. Escopo

**Entra (RQ-T127-01 a 06 e 08):** fechar o que falta da cobertura de backend do RF19: concorrência **por HTTP**, isolamento entre participantes, formato único de erro em todos os status, contagem de consultas com 1 e 10 visitas, execução no PostgreSQL e números do JaCoCo.

**Não entra:** testes de componente e do módulo de API do app (RQ-T127-07 e os dois arquivos `solicitacoes.test.*`). Dependem das telas da T126, que ainda não existem no app (não há `solicitacoes` em `mobile/.../src`). Ficam como **T127-app**, depois da T126. Também não entra código de produção: se um teste novo achar defeito, ele é registrado e corrigido como `D-T127-NN`.

## 2. O que já existe (não refazer)

A T124 e a T125 já escreveram boa parte do que a T127 pede. Isto muda o trabalho de "escrever a matriz" para "conferir e fechar lacunas".

| RQ | Já coberto por | Estado |
|---|---|---|
| 01 Matriz das regras | `RegraSolicitacaoTest` (566 linhas): todo `SituacaoVisita` ≠ `AGENDADA`, visita passada e fronteira do minuto, estudo `PLANEJAMENTO`/`ENCERRADO`/nulo, retirado, retirada pendente, já confirmada, pedido pendente, ordem dos códigos, `pode...` ⇔ `validar...`. `SolicitacaoParticipanteServiceTest`: 404 de visita de outra conta | Completo. "De outro participante" **não é regra pura** (é do `AcessoParticipante`): a rastreabilidade da seção 7 aponta onde está |
| 02 Endpoints | `SolicitacaoMeEndpointTest` (38 testes): 200, 201, 400 (motivo, data, corpo), 401, 403 dos três perfis nas três rotas, 404, 409 por código (oito impedimentos) | Falta só provar o **formato único** nos 400, 401, 403 e 404 (lacuna L3) |
| 03 Isolamento | CT-03 (lista só da conta) e CT-07 (404 de visita alheia) | Falta um teste que junte os quatro canais com **dois participantes reais** (L2) |
| 04 Concorrência | `SolicitacaoConcorrenciaTest` (T124): quatro e quatro simultâneos, mas **chamando o serviço**, não o HTTP | **Falta por HTTP** (L1) |
| 05 Consultas | CT-16 compara 1 e 12 visitas | Falta o par exato 1 e 10 do critério (L4) |
| 06 PostgreSQL | CI roda `./mvnw -B test` no job `Backend (testes no PostgreSQL)` | Falta rodar os testes **novos** no PostgreSQL (L5) |
| 08 JaCoCo | 99,6% em `domain` + `service` (T125) | Falta o número **por classe** (L6) |

## 3. Lacunas e decisões

| # | Lacuna | Decisão |
|---|---|---|
| L1 | Concorrência só no serviço. O RQ pede 200/409 e `201`/`409` com **nenhum 500**, e isso só se vê pela camada HTTP (tratador de exceções, `@Transactional`, pool de conexões) | Classe nova `SolicitacaoConcorrenciaEndpointTest`. Não alterar `SolicitacaoConcorrenciaTest` da T124: ela testa a ordem dos bloqueios no serviço, outro assunto |
| L2 | Isolamento testado em partes | Classe nova `SolicitacaoIsolamentoEndpointTest` com A e B (duas contas, dois tokens, mesmo estudo) |
| L3 | Só o 409 confere o corpo inteiro do erro | Auxiliar `support/FormatoDeErro` e uma linha por status nos testes existentes que já fazem a chamada |
| L4 | CT-16 compara 1 com 12 | Parametrizar com `{10}` e manter `{12}`; mesma igualdade |
| L5 | Concorrência é onde H2 e PostgreSQL mais diferem (bloqueio de linha, tempo limite) | Rodar os testes novos em PostgreSQL 16 descartável, **em outra porta** (nunca a 5433) |
| L6 | JaCoCo agregado esconde uma classe fraca | Ler o `jacoco.csv` e registrar `RegraSolicitacao` e `SolicitacaoParticipanteService` |
| L7 | A task manda criar `participanteComConta(...)` em `CenarioRecrutamento` | **Não criar.** `CenarioSolicitacao` (T124/T125) já monta estudo, conta, participação, visita e solicitação direto no banco; `CenarioRecrutamento` monta tudo pela API, mais lento e sem controle do relógio. Registrar o desvio no documento de testes |

## 4. Desenho e extensibilidade

O objetivo é que a T130 (atendimento), a T137 (retirada) e a T141 reaproveitem estes testes sem copiá-los.

### 4.1 `support/AcaoDoParticipante` (enum)

Uma ação do participante sobre a visita, com um método que a envia e outro que diz o status de sucesso.

```java
enum AcaoDoParticipante {
    CONFIRMAR_PRESENCA(200), PEDIR_REAGENDAMENTO(201);
    ResultActions enviar(MockMvc mvc, String token, UUID visitaId);   // corpo válido para o pedido
    int statusDeSucesso();
}
```

Os testes de isolamento, de concorrência e de formato de erro **parametrizam por ele** (`@EnumSource`). Uma ação nova entra como uma constante; nenhum teste muda. A retirada (T137) não é por visita, então entra como outra interface, e não nesta (limite proposital, sem `interface` até haver o segundo uso).

### 4.2 `support/DisparoSimultaneo`

Executa N chamadas ao mesmo tempo (`CountDownLatch` de largada, `ExecutorService`, limite de 30 s) e devolve a lista de resultados, **sem repetir** o `dispararJuntas` privado de `SolicitacaoConcorrenciaTest`. Genérico no resultado (`<T>`), para servir a HTTP agora e ao serviço depois. A T124 **não é migrada** neste PR (tocar teste verde sem necessidade); fica como sugestão no PR.

```java
static <T> List<T> juntas(int n, IntFunction<Callable<T>> chamada)
record RespostaHttp(int status, String codigo) { }   // lida do MockMvc, nunca lança por causa do status
```

### 4.3 `support/FormatoDeErro`

`conferir(ResultActions, int status, String codigo)` verifica `status`, `codigo`, `mensagem` e `erro` não vazios e que **não** vazam `trace`, nome de classe nem SQL. Antes de escrever, ler `ApiExceptionHandler` e o YAML da Sprint 2 para fixar a lista de campos certa (o 400 de validação traz também os campos). Substitui as cinco linhas repetidas de `jsonPath` do teste de 409.

### 4.4 Dados

Tudo por `CenarioSolicitacao`, sem `@Transactional`, com `cenario.limpar()` no `@AfterEach` (seção 8 da task) e sem depender dos dados de demonstração. Contas com `novaConta(codificador.encode(SENHA))`, como o `SolicitacaoMeEndpointTest`; token obtido **antes** do disparo, para a largada medir só as duas ações.

## 5. Testes novos

### 5.1 `SolicitacaoConcorrenciaEndpointTest` (L1 · RQ-04)

`@SpringBootTest` + MockMvc, sem `@Transactional`.

| CT | Cenário | Esperado |
|---|---|---|
| CT-01 | 4 `POST .../confirmacao` ao mesmo tempo, mesma visita e mesmo token | Status ordenados `[200, 409, 409, 409]`; todos os 409 com `PRESENCA_JA_CONFIRMADA`; **nenhum 5xx**; `presenca_confirmada_em` preenchida e `versao` = 1 (a perdedora não regravou) |
| CT-02 | 4 `POST .../pedidos-reagendamento` ao mesmo tempo, motivos diferentes | `[201, 409, 409, 409]`; 409 com `PEDIDO_REAGENDAMENTO_PENDENTE`; **uma** linha em `solicitacoes_participante` para a visita; o motivo gravado é o do que recebeu o 201 |
| CT-03 | 4 confirmações **e** 4 pedidos juntos (8 chamadas) | Um 200, três 409 da confirmação, um 201, três 409 do pedido; as duas ações não se impedem |
| CT-04 | Dois participantes confirmando a **mesma** visita ao mesmo tempo (A com seu token, B com o dele) | A recebe `200`; B recebe `404` (isolamento sob carga: nunca `409` nem `200` para B); nada gravado em nome de B |
| CT-05 | Repetição: CT-01 e CT-02 em 3 rodadas, cada uma com visita nova | Mesmo resultado nas três (pega falha intermitente de bloqueio) |

Cuidados: o pool de conexões do teste precisa ter **pelo menos 8** conexões (conferir `application-test`/H2 e o job do PostgreSQL); se for menor, o teste deve falhar com mensagem clara e não ficar preso até o limite de 30 s. A espera de bloqueio do H2 é menor que a do PostgreSQL: não afirmar tempos, só resultados.

### 5.2 `SolicitacaoIsolamentoEndpointTest` (L2 · RQ-03)

A tem uma visita confirmada e outra com pedido pendente; B tem a própria visita. Parametrizado por `AcaoDoParticipante`.

| CT | Cenário | Esperado |
|---|---|---|
| CT-06 | B tenta cada ação na visita de A | 404 `RECURSO_NAO_ENCONTRADO`, **mesma mensagem** do id inexistente (não revela que a visita existe); estado de A inalterado |
| CT-07 | B lista `GET /api/me/pedidos` depois de A criar pedidos | Nenhum id, motivo nem visita de A |
| CT-08 | B lê `GET /api/me/visitas/proximas` e `/historico` | Sem a visita de A; os selos de B não mostram `pedidoPendente` nem `presencaConfirmadaEm` de A |
| CT-09 | A e B no mesmo estudo agem ao mesmo tempo, cada um na sua visita | Os dois têm sucesso; um não bloqueia o outro (o bloqueio é por participação) |
| CT-10 | Corpo e consulta com `participacaoId` de A, token de B | Ignorado; vale a conta de B (reforça o CT-12 da T125, agora com dois participantes reais) |

### 5.3 Ajustes nos testes existentes (L3 e L4)

| Arquivo | Alteração |
|---|---|
| `SolicitacaoMeEndpointTest` | `FormatoDeErro.conferir` nos casos de 400, 401, 403 e 404 e no teste `impedimentoDevolve409PorCodigo`; `consultasNaoCrescemComAsVisitas` passa a comparar 1, 10 e 12 |
| `RegraSolicitacaoTest` | Nenhuma alteração prevista. Só se a conferência do RQ-01 achar combinação sem teste (seção 7) |
| `support/CenarioSolicitacao` | Só se faltar um método (ex.: contar linhas por conta); sem mudar os existentes |

Nenhum teste é removido nem enfraquecido.

## 6. Passos

| Passo | Conteúdo | Tempo |
|---|---|---|
| P0 | Branch `feat/task127-backend-testes-rf19` a partir de `feat/task125-endpoints-me-rf19`; linha de base `.\mvnw.cmd test -Dtest="Solicitacao*,RegraSolicitacaoTest,MinhasVisitas*"`; ler `ApiExceptionHandler` e o pool de conexões do teste | 15 min |
| P1 | `AcaoDoParticipante`, `DisparoSimultaneo`, `FormatoDeErro` (apoio, sem teste novo ainda) | 25 min |
| P2 | `SolicitacaoConcorrenciaEndpointTest` (CT-01 a 05) | 40 min |
| P3 | `SolicitacaoIsolamentoEndpointTest` (CT-06 a 10) | 30 min |
| P4 | Ajustes L3 e L4; conferência do RQ-01 contra a seção 7 | 20 min |
| P5 | Suíte completa com `verify "-Djacoco.haltOnFailure=true"` (H2) e `test` em PostgreSQL 16 descartável; números por classe do JaCoCo | 25 min |
| P6 | `docs/testes/testes-t127-backend.md`, atualização da matriz e do README da sprint, PR | 15 min |

Total: cerca de 2h50. Se apertar, cortar nesta ordem: CT-05 (repetição), CT-10, CT-09. **Não cortar** CT-01, CT-02, CT-04, CT-06 e CT-07: são o RQ-04 e o RQ-03.

## 7. Rastreabilidade

| RQ | Onde fica coberto | Passo | Estado |
|---|---|---|---|
| RQ-T127-01 | `RegraSolicitacaoTest` (já existe); "outro participante" em `SolicitacaoParticipanteServiceTest` CT-13 e no CT-06 daqui | P4 | existente, conferir |
| RQ-T127-02 | `SolicitacaoMeEndpointTest` + `FormatoDeErro` | P1, P4 | parcial |
| RQ-T127-03 | `SolicitacaoIsolamentoEndpointTest` | P3 | a fazer |
| RQ-T127-04 | `SolicitacaoConcorrenciaEndpointTest` | P2 | a fazer |
| RQ-T127-05 | `SolicitacaoMeEndpointTest.consultasNaoCrescemComAsVisitas` (1, 10, 12) | P4 | parcial |
| RQ-T127-06 | CI: job `Backend (testes no PostgreSQL)`; rodada local descartável | P5 | a fazer |
| RQ-T127-07 | **T127-app** (depende da T126) | — | fora deste plano |
| RQ-T127-08 | `target/site/jacoco/jacoco.csv`, registrado no PR | P5 | a fazer |

## 8. Riscos

| ID | Risco | Mitigação |
|---|---|---|
| R1 | Teste de concorrência intermitente, que passa no H2 e falha no PostgreSQL (ou o inverso) | Largada por `CountDownLatch`; afirmar só resultados; CT-05 repete; rodar nos dois bancos antes do PR |
| R2 | Pool de conexões menor que o número de threads: o teste trava e parece defeito do código | Conferir o tamanho no P0; falhar cedo com mensagem |
| R3 | Um 500 aparece sob carga (ex.: violação de unicidade ou `OptimisticLock` que o serviço não traduz) | É defeito do código, não do teste: registrar `D-T127-NN` **antes** de corrigir. A T124 já traduz perda de versão em 409 `VISITA_ALTERADA_CONCORRENTEMENTE`; se esse código aparecer no lugar de `PRESENCA_JA_CONFIRMADA`, discutir se o contrato aceita os dois |
| R4 | Máquina local com JDK 23 e pouca memória (a suíte já foi encerrada por falta de memória na T125) | Rodar primeiro as classes novas; suíte completa por último; vale o CI |
| R5 | Dados de um teste vazam para o seguinte | `@AfterEach cenario.limpar()` e conferência de que o `Estudo` do cenário sai junto |
| R6 | A T126 mudar o contrato dos selos | Os testes novos usam só os campos já publicados no YAML da T125 |

## 9. Falhas e registro

Qualquer falha é registrada em `docs/testes/registro-de-defeitos.md` e em `docs/testes/testes-t127-backend.md` como `D-T127-NN`, com a mensagem exata, a causa e se o erro é do teste ou do código, **antes** de corrigir. Nenhum teste é excluído sem registro.

## 10. Definition of Done

- [ ] CT-01 a CT-10 passam em H2 e no PostgreSQL descartável; nenhum 5xx nos testes de concorrência
- [ ] `FormatoDeErro` aplicado em 400, 401, 403, 404 e 409
- [ ] Consultas iguais com 1, 10 e 12 visitas
- [ ] `verify "-Djacoco.haltOnFailure=true"` verde; `RegraSolicitacao` e `SolicitacaoParticipanteService` com linhas cobertas registradas (meta 90%, mínimo 80%)
- [ ] CI verde, inclusive `Backend (testes no PostgreSQL)`
- [ ] `docs/testes/testes-t127-backend.md` com resultado, matriz e o desvio L7
- [ ] RQ-T127-07 e os dois arquivos do app **explicitamente** deixados para a T127-app

## 11. O que passa adiante

| # | Para | Item |
|---|---|---|
| H1 | T127-app | Depende da T126; reaproveita os mesmos nomes de campos e mensagens de erro |
| H2 | T130, T134 | `DisparoSimultaneo` e `FormatoDeErro` servem à concorrência do atendimento (coordenador atendendo e participante pedindo) |
| H3 | T137, T141 | `AcaoDoParticipante` é o ponto onde a retirada pode entrar, se ganhar rota por participação |
| H4 | T128 | O documento de testes alimenta a nota de bastão do PBI-26 |

## 12. Decisões para a revisão do PR

| # | Decisão | Alternativa descartada |
|---|---|---|
| D1 | Duas classes novas e a T124 intacta | Acrescentar o HTTP em `SolicitacaoConcorrenciaTest`: mistura bloqueio no serviço com resposta HTTP e deixa a classe de 360 linhas ainda maior |
| D2 | Não criar `participanteComConta` em `CenarioRecrutamento` (L7) | Criar como a task lista: duplicaria `CenarioSolicitacao.novaParticipacao(estudo, conta, ...)` |
| D3 | `DisparoSimultaneo` novo sem migrar a T124 | Migrar já: risco de regressão em teste verde, sem ganho para a task |
| D4 | Enum `AcaoDoParticipante` em vez de interface | Interface com uma implementação por ação: abstração antes do segundo uso |
