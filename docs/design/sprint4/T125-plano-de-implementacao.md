# T125 · Plano de implementação: endpoints /me do RF19 e Swagger

> **Sprint 4** · PBI-26 · RF19 · **Estimativa:** 3h · **Prazo no planejamento:** Qua 25/11/2026
> **Plano escrito em:** 01/12/2026 · **Situação:** implementado em 01/12/2026 (ver a seção 14, que registra o que mudou em relação ao plano); aguarda PR, CI e revisão
> **Fontes:** [documento da task](T125-endpoints-me-do-rf19-e-swagger.md), [convenções](00-convencoes-e-contrato-compartilhado.md), [plano da T124](T124-plano-de-implementacao.md), [T123](T123-contrato-openapi-do-rf19-no-app.md), T126, T127, T133 e T137, e o código de `origin/develop` (`dd5723e`).

## 1. Escopo

**Entra:** três operações em `/api/me`, `PedidoReagendamentoRequest`, `MinhaSolicitacaoResponse`, `PedidoPendenteResponse`, cinco campos novos em `MinhaVisitaResponse`, preenchimento em lote em `MinhasVisitasService`, `@Operation`/`@ApiResponses`, campos novos no `openapi-sprint3.yaml`, ativação do contrato da Sprint 4, tipos gerados e mocks do app, testes de fumaça e de permissão.

**Não entra:** regras de negócio, bloqueios e persistência (T124), matriz completa por HTTP e concorrência por HTTP (T127), telas (T126), pedido de retirada (T136/T137), `presencaConfirmadaEm` na agenda e no histórico da web (T133). Nenhuma migration.

## 2. Dependências

| Dependência | Tipo | Estado em 01/12 | Consequência para a T125 |
|---|---|---|---|
| **T124** (`RegraSolicitacao`, `SolicitacaoParticipanteService`, `AcessoParticipante.idsDaVisita`) | Código, **bloqueante** | **Não está na `develop`** (nenhuma das classes existe) e o plano dela ainda não foi implementado | Os controllers não compilam sem o serviço, e os booleanos vêm de `RegraSolicitacao.pode...`. É a única dependência que impede o início |
| **T123** (YAML da Sprint 4, `ContratoOpenApiSprint4Test`, `api:tipos`) | Contrato | **Integrada** (#62). O teste usa `pendenteAte = "T125"` e o `@Disabled("T125")` | Nada a esperar; a T125 só liga o que a T123 deixou preparado |
| **T122** (entidade, enums, repositório, `VisitaAgendada.confirmarPresenca`) | Código | **Integrada** (#61) | Falta uma consulta no repositório (seção 4.5), alteração pequena em arquivo da T122 |
| **T109** (`AcessoParticipante`, `MeController`) | Código | Na `develop` | Reaproveitado (RQ-12) |
| **T164** (PO confirma o ajuste 6) | Decisão | Sem ata no repositório | Não bloqueia; vale o design |

**Quem espera pela T125:** T126 (telas, usa os tipos e os selos), T127 (matriz por HTTP e `CenarioSolicitacao`), T133 (`presencaConfirmadaEm` na agenda; reaproveita o DTO base), T137 (acrescenta `POST /me/estudos/{id}/pedido-retirada` no mesmo `MeController` e reaproveita `MinhaSolicitacaoResponse`), T128.

**Conclusão:** existe dependência **forte e não atendida** da T124. O que pode andar antes dela (trabalho em branch própria, sem o serviço): DTOs, YAML da Sprint 3, geração de tipos, mocks e fixtures do app, e a consulta nova do repositório. O que **não** pode: controller, `MinhasVisitasService` (usa `RegraSolicitacao`) e os testes de integração.

**Recomendação:** criar `feat/task125-endpoints-me-rf19` a partir da branch da T124 enquanto o PR dela não entra, e rebasear na `develop` depois do merge. Se a T124 atrasar mais, o mínimo que se entrega antes é o bloco "sem T124" (P1 a P3).

## 3. Estratégia de branch

- Base: `origin/develop` com a T124 integrada. Antes dela, branch da T124.
- Não levar `.claude/agents/` nem `docs/tutorial-inicializacao.md`. Este plano entra no primeiro commit `docs(T125)`.
- Commits `feat(T125)`, `test(T125)`, `docs(T125)`.

## 4. Desenho

### 4.1 Camadas e responsabilidades

```
MeController ──► SolicitacaoParticipanteService (T124)   regras, bloqueio, gravação
     │                    └─► entidades já inicializadas
     └─────────► MinhasVisitasService                      monta MinhaVisitaResponse (lote)
                         └─► SelosDaVisita  ◄── RegraSolicitacao.pode...  (T124)
MinhaSolicitacaoResponse.de(entidade, clock)               só mapeia, sem consulta
```

O controller **só** lê o `Jwt`, chama o serviço e converte. Nenhuma regra, nenhum id de participante vindo do cliente (seção 8 da task).

### 4.2 DTOs (`controller/dto`)

| Record | Campos | Observações |
|---|---|---|
| `PedidoReagendamentoRequest` | `@Size(max = 500) String motivo`, `LocalDate dataPreferida` | **Sem** `@NotBlank` nem `@Size(min)`: ausente e curto devem dar `MOTIVO_OBRIGATORIO` (400, na ordem das regras) e não `VALIDACAO_CAMPOS` (RQ-04, H2 da T124) |
| `PedidoPendenteResponse` | `id`, `motivo`, `dataPreferida`, `criadoEm` | Resumo embutido na visita. `de(SolicitacaoParticipante, Clock)` |
| `MinhaSolicitacaoResponse` | os 13 campos de `SolicitacaoBase` + `estudoTitulo` | `de(SolicitacaoParticipante, Clock)`. Para `RETIRADA`, os campos da visita saem `null` (a visita da entidade é nula). Não expõe `respondidoPor` nem dado de outro participante (seção 8 da task) |
| `SelosDaVisita` (interno, não é DTO público) | `pedidoPendente`, `podeConfirmar`, `podePedirReagendamento`, `retiradaPendente` | Evita que `MinhaVisitaResponse.de(...)` ganhe quatro parâmetros soltos a cada task (T133, T137) |

`MinhaVisitaResponse` ganha: `presencaConfirmadaEm` (`OffsetDateTime`, anulável), `pedidoPendente` (anulável), `podeConfirmar`, `podePedirReagendamento`, `retiradaPendente` (booleanos obrigatórios). A assinatura passa a `de(visita, atividades, selos, clock)`.

### 4.3 Endpoints (`MeController`)

| Operação | Chamada | Status |
|---|---|---|
| `POST /visitas/{visitaAgendadaId}/confirmacao` | `solicitacoes.confirmarPresenca(usuarioId, id)` → `minhasVisitas.detalhar(visita)` | 200 |
| `POST /visitas/{visitaAgendadaId}/pedidos-reagendamento` | `@Valid @RequestBody` → `solicitacoes.pedirReagendamento(...)` → `MinhaSolicitacaoResponse.de` | 201 (`@ResponseStatus(CREATED)`) |
| `GET /pedidos` | `solicitacoes.listar(usuarioId)` → `map(de)` | 200 |

- O `@PreAuthorize(Permissoes.PARTICIPANTE)` da classe já cobre as três; `/api/**` já exige autenticação no `SecurityConfig` (401 sem token). Nada a alterar em segurança, mas é testado (seção 6).
- Cada método leva `@Operation` (regra e códigos, texto igual ao YAML da T123) e `@ApiResponses` com **todos** os códigos do catálogo (400, 401, 403, 404, 409 conforme a operação), como `AgendaController`. Sem `@ApiResponses`, o Swagger só mostra o 200 e diverge do YAML (RQ-10).
- A mensagem do 409 vem da exceção da T124; o `@ApiResponse` só documenta.

**Montagem da resposta da confirmação.** O serviço da T124 devolve a entidade inicializada, mas `MinhaVisitaResponse` precisa dos nomes das atividades e dos selos (consultas). `MinhasVisitasService.detalhar(VisitaAgendada)` (`@Transactional(readOnly = true)`) reaproveita o **mesmo** caminho de conversão em lote de `proximas`, com uma lista de um item. Assim há uma única fonte para montar a visita (próximas, histórico e confirmação não divergem).

### 4.4 `MinhasVisitasService` em lote (RQ-07 e RQ-08)

Hoje `converter(lista)` faz uma consulta para as atividades de todas as visitas. Passa a fazer **duas** no total, nenhuma por visita:

1. atividades (já existe);
2. **pendentes das participações** (nova, seção 4.5): devolve reagendamentos e retiradas `PENDENTE` juntos. Em memória: `Map<UUID visitaId, SolicitacaoParticipante>` para os reagendamentos e `Set<UUID participacaoId>` para as retiradas.

Para cada visita, `SelosDaVisita` sai de `RegraSolicitacao.podeConfirmar` e `podePedirReagendamento` (T124), com `retiradaPendente` e `haPedidoPendente` vindos dos mapas e `agora` lido uma vez por chamada. **Nenhuma regra é reescrita aqui.**

| Lista | `podeConfirmar` / `podePedirReagendamento` | `pedidoPendente` |
|---|---|---|
| `proximas` e confirmação | `RegraSolicitacao.pode...` | Do mapa, ou `null` |
| `historico` | **`false` e `false`** (RQ-08), sem chamar a regra | `null`; `retiradaPendente` do conjunto |

Duplicata de pendente na mesma visita (o banco não impede, seção 4.4 da T124 e comentário do repositório): usar o mais recente, sem lançar erro.

### 4.5 Repositório

Uma consulta nova em `SolicitacaoParticipanteRepository`:

```java
@Query("""
        select s from SolicitacaoParticipante s
        left join fetch s.visitaAgendada
        where s.participacao.id in :participacoes and s.situacao = :situacao
        order by s.criadoEm desc, s.id desc
        """)
List<SolicitacaoParticipante> pendentesDasParticipacoes(Collection<UUID> participacoes, SituacaoSolicitacao situacao);
```

`left join fetch` porque a retirada não tem visita. Lista de participações vazia: quem chama devolve antes (como em `listarDasParticipacoes`). Esta consulta é também a base da T137 (`podeSolicitarRetirada`), sem mudança.

### 4.6 Contrato e tipos

- `openapi-sprint3.yaml`: cinco campos novos em `MinhaVisitaResponse` (`nullable`, `required` dos três obrigatórios, exemplo atualizado). O `ContratoOpenApiSprint3Test` compara os campos do YAML com os do record e **falha** se um dos dois ficar para trás: os dois entram no mesmo commit.
- `openapi-sprint4.yaml`: conferir contra o Swagger gerado (seção 6.4); corrigir o que divergir.
- `ContratoOpenApiSprint4Test`: trocar `"T125"` por `null` nas três entradas do catálogo e **remover** o `@Disabled("T125")`; o teste `pendenciasAindaNaoForamPublicadas` passa a cobrar isso.
- `npm run api:tipos` na web e no app; commit dos `schema-*.d.ts` gerados, sem edição manual. Na web, `npm run build` confirma que nada quebrou.

### 4.7 App (RQ-06)

Só ajuste mínimo, sem tela: `mobile/.../src/api/mocks/dados.ts` e as fixtures de teste que montam `MinhaVisitaResponse` ganham os cinco campos (valores neutros: `null`, `null`, `false`, `false`, `false`; uma visita com `podeConfirmar: true` e outra com `pedidoPendente` preenchido para a T126 reaproveitar). Conferir `npm run typecheck` e `npm test`. Telas são da T126.

## 5. Extensibilidade

Meta: uma regra ou um campo novo entra em **um** lugar, e um tipo novo de pedido não altera os caminhos prontos.

| Ponto de variação | Quem estende | Como fica preparado |
|---|---|---|
| Nova verificação do RF19 | Qualquer task | Só na sequência de `RegraSolicitacao` (T124). A T125 não repete regra: `pode...` alimenta os selos e o 409 vem do mesmo código |
| Novo selo ou campo na visita | T133, T137, futuras | Um campo em `SelosDaVisita` e na sua montagem. `MinhaVisitaResponse.de` não muda de assinatura de novo |
| Pedido de retirada | T136/T137 | `MinhaSolicitacaoResponse.de` já trata `RETIRADA` (visita nula); a consulta `pendentesDasParticipacoes` já devolve os dois tipos; `retiradaPendente` já é calculado. T137 só acrescenta o endpoint |
| Novos endpoints `/me` | T137, T139 | O `MeController` já tem o padrão (`Jwt` → id → serviço → DTO). Conflito de merge é previsível: ver D1 |
| Nova situação ou tipo | Futuras | Os DTOs usam os enums; o YAML e o catálogo do teste de contrato são o ponto de atualização |
| Novo campo do contrato | Qualquer PBI | Entrada no `CATALOGO` e comparação com `ContratoOpenApi.campos(...)`, como o Javadoc do teste ensina |

**Limite proposital:** sem interface para os DTOs, sem *mapper* genérico, sem biblioteca de mapeamento e sem classe por endpoint. Há um uso de cada.

## 6. Testes

### 6.1 Convenções

`@SpringBootTest` + MockMvc + `TokenDeTeste`, como `MinhasVisitasEndpointTest`; Mockito com `Clock` fixo para o serviço. A matriz completa por HTTP (cada código, quatro requisições simultâneas) é da T127: aqui, **fumaça, permissões e um 409**. `@DisplayName` começa com `T125 RQ-NN (CT-xx)`. Cenário de dados: `CenarioSolicitacao` da T124; se ele ainda não existir, criá-lo aqui com o mesmo contrato e a T124 reaproveita (decisão a combinar no PR).

### 6.2 `SolicitacaoMeEndpointTest` (novo)

| CT | Cenário | Esperado | RQ |
|---|---|---|---|
| CT-01 | Confirmar visita futura da conta | 200; `presencaConfirmadaEm` preenchido; `situacao` continua `AGENDADA`; `podeConfirmar=false`; banco com a data gravada | 01, 05 |
| CT-02 | Pedir reagendamento válido, com e sem `dataPreferida` | 201; `tipo=REAGENDAMENTO`, `situacao=PENDENTE`, nomes e data da visita, `respondidoEm=null`; visita **inalterada** | 02 |
| CT-03 | `GET /api/me/pedidos` com dois pedidos de duas participações | 200; mais recente primeiro; só os da conta | 03 |
| CT-04 | `GET /api/me/pedidos` sem pedido e conta sem participação | 200 com `[]` | 03 |
| CT-05 | Sem token nas três | 401 | 09 |
| CT-06 | Administrador, pesquisador e coordenador nas três (9 chamadas, parametrizado) | 403 `ACESSO_NEGADO` | 09 |
| CT-07 | Visita de **outra conta** e id inexistente nas duas escritas | 404 `RECURSO_NAO_ENCONTRADO`, **mesma mensagem**; nada gravado | 09, 12 |
| CT-08 | Confirmar duas vezes | 409 `PRESENCA_JA_CONFIRMADA` com a mensagem do YAML | 09 |
| CT-09 | Pedir com um pendente | 409 `PEDIDO_REAGENDAMENTO_PENDENTE` | 09 |
| CT-10 | Motivo ausente, de 4 caracteres, de 501 | 400 `MOTIVO_OBRIGATORIO` (ausente e 4), 400 `VALIDACAO_CAMPOS` (501, antes das demais regras) | 04 |
| CT-11 | Corpo ausente; `dataPreferida` fora do formato | 400 `CORPO_INVALIDO` | 02 |
| CT-12 | Id de participante no corpo e na query | Ignorado; o efeito é na conta do token | 12 |
| CT-13 | Resposta não traz `respondidoPor` nem campo de outro participante | Chaves do JSON conferidas | seção 8 |

### 6.3 Selos e consultas

`MinhasVisitasServiceTest` (ajustado) e `MinhasVisitasEndpointTest` (ajustado), mais um teste novo de consultas:

| CT | Cenário | Esperado | RQ |
|---|---|---|---|
| CT-14 | Próximas com visita confirmada, com pedido pendente e com retirada pendente | Os cinco campos corretos em cada visita; `podeConfirmar` e `podePedirReagendamento` iguais ao que o POST aceitaria | 05 |
| CT-15 | Histórico (realizada, ausente, cancelada) | `podeConfirmar=false`, `podePedirReagendamento=false`; `pedidoPendente=null` | 08 |
| CT-16 | **Consultas não crescem:** 1, 5 e 20 visitas, contadas pelas estatísticas do Hibernate (ou `JdbcTemplate` espião) | Mesmo número de consultas nos três casos | 07 |
| CT-17 | Duas pendentes duplicadas na mesma visita (inserção por SQL) | Usa a mais recente, sem erro 500 | 07 |
| CT-18 | Conta sem participação | `[]` sem consultar solicitações | 07 |
| CT-19 | `detalhar` (resposta da confirmação) igual ao item de `proximas` da mesma visita | Mesmo JSON | 01, 05 |

Os testes que montam `MinhaVisitaResponse` com o construtor antigo (`MinhasVisitasServiceTest`, `MinhasVisitasEndpointTest`, possivelmente `MeEndpointTest`) quebram na compilação; ajustar na mesma entrega, sem apagar teste (regra do projeto: nada excluído sem registro).

### 6.4 Swagger × YAML (RQ-10 e RQ-11)

1. `ContratoOpenApiSprint4Test` sem `@Disabled` e com `pendenteAte = null`: **os 11 testes passam**, inclusive `contratoNaoPrometeEndpointInexistente`.
2. Teste novo `SwaggerSprint4Test`: lê `/v3/api-docs` e confere, para cada operação do catálogo, que os **códigos de resposta** do Swagger são os do YAML e que o schema de sucesso tem o mesmo nome. Fecha a lacuna que sobra: o catálogo compara YAML × YAML e caminhos × API, mas não as respostas documentadas no código × YAML.
3. Conferência manual no `http://localhost:8081/swagger-ui.html`: mesma descrição, mesma ordem das regras, exemplos. Divergência corrigida **no mesmo PR**, no arquivo que estiver errado (a descrição do Swagger vem do YAML da T123; o YAML foi escrito primeiro).
4. `ContratoOpenApiSprint3Test` e `ContratoOpenApiTest` verdes (Sprint 2 inalterado).

### 6.5 Execução e falhas

1. `.\mvnw.cmd test -Dtest="SolicitacaoMeEndpointTest,MinhasVisitas*Test,ContratoOpenApi*Test,SwaggerSprint4Test,MeEndpointTest,MeIsolamentoEndpointTest"`
2. `.\mvnw.cmd verify "-Djacoco.haltOnFailure=true"` (mínimo 80% em `domain` e `service`).
3. Suíte no PostgreSQL 16 **descartável**, em outra porta (nunca o banco da 5433).
4. App: `npm run typecheck` e `npm test`; web: `npm run build`.
5. A máquina tem JDK 23 e o projeto usa Java 21; vale o resultado do CI.

**Falhas:** registrar `D-T125-NN` em `docs/testes/registro-de-defeitos.md` e em `docs/testes/testes-t125-endpoints-me-do-rf19.md` com a mensagem exata, a causa e se o erro é do teste ou do código, **antes** de corrigir. Nenhum teste é excluído sem registro.

## 7. Arquivos

Caminhos relativos a `backend/ClinicalStudyPB/src`; `…` = `java/UEPB/ESWII/ClinicalStudyPB`.

| Arquivo | Ação | Na lista da task? |
|---|---|---|
| `main/…/controller/MeController.java` | Alterar | Sim |
| `main/…/controller/dto/PedidoReagendamentoRequest.java` | Criar | Sim |
| `main/…/controller/dto/MinhaSolicitacaoResponse.java` | Criar | Sim |
| `main/…/controller/dto/PedidoPendenteResponse.java` | Criar | Sim |
| `main/…/controller/dto/MinhaVisitaResponse.java` | Alterar | Sim |
| `main/…/service/MinhasVisitasService.java` | Alterar | Sim |
| `main/…/service/SelosDaVisita.java` | Criar | **Não** |
| `main/…/repository/SolicitacaoParticipanteRepository.java` | Alterar | **Não** |
| `docs/api/openapi-sprint3.yaml` | Alterar | Sim |
| `docs/api/openapi-sprint4.yaml` | Alterar, se divergir | Sim (RQ-10) |
| `test/…/SolicitacaoMeEndpointTest.java` | Criar | Sim |
| `test/…/SwaggerSprint4Test.java` | Criar | **Não** |
| `test/…/ContratoOpenApiSprint4Test.java` | Alterar | Sim (RQ-11) |
| `test/…/MinhasVisitasServiceTest.java`, `MinhasVisitasEndpointTest.java` e demais que usam o construtor | Alterar | Sim (seção 6) |
| `mobile/ClinicalStudyPB/src/api/schema-sprint3.d.ts`, `web/.../schema-sprint3.d.ts` | Regenerar | Sim |
| `mobile/ClinicalStudyPB/src/api/mocks/dados.ts` e fixtures | Alterar | Sim (RQ-06) |
| `docs/testes/testes-t125-endpoints-me-do-rf19.md` | Criar | **Não** |

## 8. Passos

| Passo | Conteúdo | Depende da T124? | Tempo |
|---|---|---|---|
| P0 | Branch, linha de base `.\mvnw.cmd test` e conferência de que `RegraSolicitacao` e o serviço existem | Sim | 15 min |
| P1 | DTOs, `SelosDaVisita` e campos novos de `MinhaVisitaResponse`; ajuste dos testes que quebram na compilação | Não | 35 min |
| P2 | `openapi-sprint3.yaml`, `npm run api:tipos` (web e app), mocks e fixtures; `typecheck`, `npm test`, `build` | Não | 35 min |
| P3 | `pendentesDasParticipacoes` e `MinhasVisitasService` em lote (CT-14 a CT-19) | Sim (`pode...`) | 40 min |
| P4 | `MeController` com `@Operation` e `@ApiResponses`; `SolicitacaoMeEndpointTest` (CT-01 a CT-13) | Sim | 50 min |
| P5 | Ativar o contrato da Sprint 4, `SwaggerSprint4Test` e a conferência manual do Swagger | Sim | 30 min |
| P6 | Suíte com cobertura no H2 e no PostgreSQL descartável | Sim | 20 min |
| P7 | Registro dos testes, matriz, situação nos documentos e PR | Sim | 15 min |

Total de cerca de 4h20, contra 3h estimadas; a diferença é o teste de contagem de consultas, o `SwaggerSprint4Test` e os ajustes de compilação nos testes antigos. Se o prazo apertar, cortar nesta ordem: CT-12 e CT-13 (a T127 cobre), CT-17, e o `SwaggerSprint4Test` (mantendo a conferência manual registrada). CT-06 a CT-09 e CT-16 **não** são cortados: são o que o critério de aceite e o RQ-07 pedem.

## 9. Rastreabilidade

| RQ | Resumo | Passo | Arquivo · símbolo | Testes | Estado |
|---|---|---|---|---|---|
| RQ-T125-01 | Confirmação devolve 200 com a visita | P3, P4 | `MeController.confirmar`, `MinhasVisitasService.detalhar` | CT-01, 19 | ✅ |
| RQ-T125-02 | Pedido devolve 201 | P1, P4 | `MeController.pedirReagendamento`, `MinhaSolicitacaoResponse` | CT-02, 11 | ✅ |
| RQ-T125-03 | Lista do participante | P4 | `MeController.pedidos` | CT-03, 04 | ✅ |
| RQ-T125-04 | `@Size(max = 500)` sem `@NotBlank` | P1 | `PedidoReagendamentoRequest` | CT-10 | ✅ |
| RQ-T125-05 | Cinco campos novos | P1, P3 | `MinhaVisitaResponse`, `SelosDaVisita` | CT-01, 14, 19, Sprint 3 | ✅ |
| RQ-T125-06 | Mocks e fixtures do app | P2 | `dados.ts`, fixtures | `typecheck`, `npm test` | ✅ |
| RQ-T125-07 | Consultas não crescem | P3 | `pendentesDasParticipacoes`, `converter` | CT-16, 17, 18 | ✅ |
| RQ-T125-08 | Histórico com `false` | P3 | `MinhasVisitasService.historico` | CT-15 | ✅ |
| RQ-T125-09 | 401, 403, 404, 409 | P4 | `MeController`, `ApiExceptionHandler` | CT-05 a 09 | ✅ |
| RQ-T125-10 | `@Operation` e Swagger × YAML | P4, P5 | `@ApiResponses`, YAML | `SwaggerSprint4Test`, conferência manual | ✅ |
| RQ-T125-11 | `@Disabled` removido e tipos regenerados | P2, P5 | `ContratoOpenApiSprint4Test` | os 11 testes | ✅ |
| RQ-T125-12 | Acesso pelo `AcessoParticipante` | P4 | serviço da T124 | CT-07, 12 | ✅ |

Critérios de aceite: participante confirma, pede e lista (CT-01 a 04); selos sem outra chamada (CT-14, 19); contratos das três sprints verdes (6.4).

## 10. Riscos

| ID | Risco | Mitigação |
|---|---|---|
| R1 | **T124 atrasa** e a T125 não compila | Seção 2: branch sobre a da T124; P1 e P2 não dependem dela |
| R2 | T124 devolve entidade com algo **não inicializado** e o DTO lança `LazyInitializationException` (`open-in-view=false`) | CT-01 a 03 leem tudo fora da transação; ajustar o `Hibernate.initialize` da T124, não ligar `open-in-view` |
| R3 | Os selos divergem do 409 (botão aparece e a ação é recusada) | Os dois usam `RegraSolicitacao`; CT-14 confere os booleanos contra o POST real |
| R4 | Consulta por visita volta a entrar em uma mudança futura | CT-16 conta as consultas e falha |
| R5 | `ContratoOpenApiSprint3Test` falha por campo só no YAML ou só no record | Os dois no mesmo commit (P1 e P2 juntos antes do `verify`) |
| R6 | Swagger e YAML divergem de novo depois da conferência | `SwaggerSprint4Test` fica no CI |
| R7 | Conflito com a T137 no `MeController` | D1; manter cada método autocontido |
| R8 | A confirmação responde com a data de confirmação em fuso errado | `OffsetDateTime` pelo `Clock` da aplicação, como `dataHora`; CT-01 confere o deslocamento |
| R9 | Teste no H2 passa e no PostgreSQL falha (ordem, `join fetch` com `left join`) | P6 |

## 11. O que passa adiante

| # | Para | Item |
|---|---|---|
| H1 | T126 | Tipos gerados e mocks com os cinco campos; o app mostra o botão só pelos booleanos, sem repetir a regra |
| H2 | T127 | `SolicitacaoMeEndpointTest` é fumaça; a matriz, as quatro requisições e a concorrência por HTTP ficam com ela |
| H3 | T133 | `SelosDaVisita` é o ponto para novos campos da visita do participante |
| H4 | T137 | `MinhaSolicitacaoResponse.de` e `pendentesDasParticipacoes` já tratam retirada |
| H5 | T128 | A nota de bastão do PBI-26 cita os endpoints, os selos e como testar |

## 12. Decisões para a revisão do PR

| # | Decisão | Alternativa descartada |
|---|---|---|
| D1 | Operações no `MeController`, como a task lista | Segundo controller em `/api/me` para reduzir conflito com a T137: separaria por assunto, mas foge da lista de arquivos. Reavaliar se o controller passar de umas 10 operações |
| D2 | `SelosDaVisita` como tipo interno do serviço | Quatro parâmetros em `MinhaVisitaResponse.de`: cada task nova repetiria a mudança |
| D3 | Uma consulta de pendentes dos dois tipos, separada em memória | Duas consultas (uma por tipo): cumpre o RQ-07 com mais ida ao banco |
| D4 | Resposta da confirmação montada por `MinhasVisitasService.detalhar` | Montar no controller com consultas soltas: duplicaria a regra dos selos |
| D5 | `SwaggerSprint4Test` além do teste de contrato | Só conferência manual: a divergência voltaria sem aviso |
| D6 | Histórico sem chamar a regra (`false`) | Chamar `pode...` e deixar a regra negar: gasta consulta e dá o mesmo resultado, já que visita com desfecho nunca está `AGENDADA` |

## 13. Definition of Done

- [x] RQ-01 a RQ-12 atendidos, com a matriz da seção 9 atualizada
- [ ] H2 e PostgreSQL verdes (feito, local), CI verde (pendente), cobertura mínima de 80% (feito: 99,6%)
- [x] Contratos das Sprints 2, 3 e 4 verdes, sem `@Disabled`
- [ ] Swagger conferido contra os dois YAML: automático feito (`SwaggerSprint4Test`); leitura manual do Swagger UI pendente
- [x] `typecheck` e `npm test` do app e `build` da web verdes, tipos regenerados
- [x] Falhas registradas antes de corrigidas
- [ ] Revisão por I4 (pendente); RF01 a RF18 sem regressão (suíte completa verde)

## 14. O que mudou em relação ao plano (implementação de 01/12/2026)

Resultado dos testes e matriz final: [testes da T125](../../testes/testes-t125-endpoints-me-do-rf19.md). Defeitos: D-T125-01 e D-T125-02 em [registro-de-defeitos.md](../../testes/registro-de-defeitos.md).

| # | Plano | Implementado | Motivo |
|---|---|---|---|
| 1 | Branch a partir da `develop` com a T124 integrada | Branch `feat/task125-endpoints-me-rf19` **sobre a da T124** (PR #63 aberto) | A T124 ainda não estava na `develop`; rebasear depois do merge |
| 2 | `pedidoPendente` do YAML como `$ref` | Schema `PedidoPendenteResponse` no próprio `openapi-sprint3.yaml` | O schema da visita mora na Sprint 3; apontar para o arquivo da Sprint 4 criaria dependência cruzada entre contratos |
| 3 | Datas dos DTOs pelo `Clock` | Arredondadas a microssegundos | D-T125-02: o banco arredonda; a resposta do POST divergia da leitura seguinte |
| 4 | Teto de consultas de `semNMaisUm` inalterado | Passou de 8 para 10 | D-T125-01: uma consulta nova por lista, exigida pelo RQ-T125-07 |
| 5 | Uma próxima visita a mais e uma com pedido nos mocks do app | Os cinco campos com valores neutros; **uma** visita | Mais uma visita quebraria testes do app que contam itens; a T126 acrescenta as variações |
| 6 | `CenarioSolicitacao` como veio da T124 | Ganhou `novaConta(senhaCodificada)` | Os testes de endpoint precisam entrar pela API com a conta criada |
| 7 | `SwaggerSprint4Test`: respostas | Também confere schema de sucesso, ordem dos códigos na descrição e ausência de id de participante | A mesma leitura de `/v3/api-docs` permite as quatro conferências |
| 8 | CT-12 e CT-13 cortáveis | **Mantidos** | Couberam no tempo |

**Pendente:** leitura manual do Swagger UI; reconstruir a imagem do backend no Docker antes de testar o app no emulador; CI e revisão no PR.
