# T128 · Plano de implementação: E2E mobile, capturas, dados de demonstração e passagem de bastão

> **Sprint 4** · PBI-26 · RF19 · **Estimativa da task:** 2h (o plano soma cerca de 3h com a rodada no PostgreSQL; ver o corte na seção 5)
> **Plano escrito em:** 01/12/2026 · **Situação:** implementado e testado em 02/12/2026 (resultados em [testes-t128.md](../../testes/testes-t128.md)); sem commit, sem PR; E2E no emulador **não executado**
> **Fontes:** [documento da task](T128-e2e-mobile-capturas-dados-de-demonstracao-e-passagem-de-bastao.md), [convenções](00-convencoes-e-contrato-compartilhado.md) (seções 1, 7 e 11), `R__demo_19`, `R__demo_23` e `R__demo_24`, `DemoDataIntegrationTest`, `fluxo-participante.yaml` e as telas da T126 (PR #65, já na `develop`).

## 1. Escopo

**Entra (RQ-T128-01 a 12):** o estudo de demonstração do RF19 com os três participantes e os dois pedidos pendentes; o ajuste das contagens do `DemoDataIntegrationTest`; o fluxo Maestro `fluxo-solicitacoes.yaml` e o teste Jest que o protege; execução no emulador (ou o registro de que não foi possível); capturas `rf19-*`; README; nota de bastão do PBI-26.

**Não entra:** código de produção (se uma conferência achar defeito, vira `D-T128-NN` em `docs/testes/registro-de-defeitos.md` antes de corrigir); `R__demo_28_pedidos_retirada.sql`, `CAND-004` e `CAND-005` (T142); alterar `fluxo-participante.yaml` ou o estudo "Demo - Acompanhamento de participantes" (ajuste 15 e seção 8 da task); telas do coordenador (T132).

## 2. O que já existe e o que isto muda no plano

| Achado | Consequência |
|---|---|
| `DemoDataIntegrationTest` conta **todas** as 14 tabelas do banco (`TABELAS`, `contagens`) e compara antes e depois de cada carga. O estudo novo mexe em 12 delas e em `usuarios` | Não basta trocar uma consulta: é preciso um **escopo por estudo** na própria função `contagens` (seção 4.2) |
| O teste da T111 faz `count(usuario_id) from candidatos` e espera **2** (linhas 449 a 462). A conta nova passa o total a 3 | É um valor que **muda** se o filtro for global. Com o escopo da Sprint 3 ele continua 2, o que atende o RQ-05; um teste novo prova o 3 no banco inteiro |
| `codigo = 'CAND-004'` e `'CAND-005'` aparecem soltos em consultas do `DemoDataIntegrationTest` (linhas 240, 260, 302) | Hoje só existe `CAND-001` a `CAND-003` no estudo novo, então nada quebra. A T142 vai criar `CAND-004` e `CAND-005` ali: as consultas ganham o filtro de estudo **já agora**, para a T142 não precisar mexer de novo |
| Os fluxos Maestro da Sprint 3 **nunca foram executados** em emulador (README: "falta rodar o E2E Maestro", T114 e T121) | O passo de execução tem dois desfechos previstos desde o início (seção 5, P5), e o documento nunca mostra captura que não existe |
| `fluxo-participante.yaml` e `fluxo-visitas.yaml` repetem o mesmo trecho de login e de sair | O fluxo novo usa **subfluxos** (`runFlow`) para login e logout, sem mexer nos antigos: a T142 reaproveita |
| Telas da T126 prontas, com `testID`: `botao-confirmar-presenca`, `botao-pedir-reagendamento`, `campo-motivo`, `botao-enviar-pedido`, `erro-motivo`, `link-meus-pedidos`, `lista-pedidos`, `cartao-solicitacao`, `texto-presenca-confirmada`, `selo-<id>` | Nada a acrescentar no app. Se faltar um identificador, é ajuste mínimo na T126 e entra neste PR com registro |

## 3. Decisões

| # | Decisão | Alternativa descartada |
|---|---|---|
| D1 | `R__demo_26_solicitacoes.sql` cria o **estudo inteiro** (estudo, critério, histórico, visitas previstas, atividades, três candidatos, avaliações, consentimentos, participações, visitas agendadas, conta e dois pedidos). A T142 acrescenta `CAND-004` e `CAND-005` por outro script que **depende** deste, como o `R__demo_23` depende do `R__demo_19` | Dividir em dois scripts agora: nenhum ganho, e os dois pedidos precisam das visitas |
| D2 | A conta é criada e vinculada **dentro** do script 26, sem tocar no `R__demo_24` | Colocar o vínculo no 24: ele roda depois, mas o 24 é da Sprint 3 e tem teste de idempotência próprio |
| D3 | A senha da conta nova **copia o hash** de `demo.coordenador@clinicalstudy.test` por subconsulta, em vez de repetir o literal | Repetir os 60 caracteres do hash: mais um lugar para errar. O efeito é o mesmo exigido pelo RQ-02 (mesmo hash do `R__dados_demonstracao.sql`) e o teste confere com `matches("senha-de-teste")` |
| D4 | Ids em `d7300000-0000-4000-8000-00000000PPNN` com `PP = 26`, faixas por tabela (seção 4.1) | Ids aleatórios: a T142 e os testes precisam citar linhas pelo id |
| D5 | Escopo do `DemoDataIntegrationTest` por **lista de estudos da Sprint 3** (inclusão), não por lista de estudos novos (exclusão) | Exclusão: cada estudo novo da Sprint 4 (T142, T157) obrigaria a editar de novo, e esquecer faria o número da Sprint 3 mudar sem aviso |
| D6 | O teste Jest **lê o YAML** e confere que cada `id:` do fluxo existe em alguma tela (seção 4.5) | Lista de ids escrita à mão no teste: duplica o fluxo e fica velha na primeira alteração |
| D7 | Um teste de endpoint percorre pela HTTP **o mesmo roteiro do Maestro** sobre o banco demo (seção 4.4) | Confiar só no emulador, que pode não estar disponível (ver seção 2) |
| D8 | Helper `support/BancoDemo` para os testes **novos** (banco H2 em memória com Flyway no perfil demo, `executarScript`, `contagens`); os testes antigos não são migrados | Copiar `novoBanco`, `migrarDemo` e `contagens` de novo: seria a quarta cópia |

## 4. Desenho

### 4.1 `R__demo_26_solicitacoes.sql` (RQ-01 a 04)

Ordem alfabética da descrição: `demo 19 < 20 < 23 < 24 < 26`. Sem `demo.coordenador` e `demo.pesquisador` (do `R__dados_demonstracao.sql`) o script não faz nada, como os anteriores. Datas relativas a `CURRENT_DATE` (**D**); toda inserção é `INSERT ... SELECT ... WHERE EXISTS (dependência) AND NOT EXISTS (mesmo id)`; só `CAST(... AS UUID)`, `INTERVAL '5' DAY` e `CURRENT_TIMESTAMP`, que o H2 em modo PostgreSQL e o PostgreSQL entendem (mesmas construções do `R__demo_23`).

| Faixa de id (`...0000000026NN`) | Conteúdo |
|---|---|
| `01` | Estudo "Demo - Solicitações do participante", `EXECUCAO`, limite 8, responsável `demo.pesquisador` |
| `02`, `03` | Critério de inclusão; linha do `historico_status_estudo` até `EXECUCAO` |
| `31` a `33` | Visitas previstas **Triagem** (0 ± 3), **Retorno A** (10 ± 7), **Retorno B** (30 ± 7) |
| `41` a `44` | Atividades (duas em Retorno A, duas em Retorno B; a tela do detalhe mostra "Atividades previstas") |
| `11` a `13` | `CAND-001` "Pessoa Omega", `CAND-002` "Pessoa Sigma", `CAND-003` "Pessoa Tau" (`INCLUIDO`; a conta só no 001) |
| `51` a `53`, `61` a `63`, `71` a `73`, `21` a `23` | Avaliação aprovada, resposta ao critério, consentimento e participação (incluídos em D-5) de cada um |
| `81` a `86` | Visitas agendadas, conforme a tabela da seção 7 das convenções |
| `91`, `92` | Pedidos de reagendamento `PENDENTE` de `CAND-002` e `CAND-003` |

Faixas livres `95` a `99` ficam **reservadas** para a T142 e a T157 no mesmo estudo (`CAND-004` e `CAND-005` usam `14`, `15` e as faixas deles, anotadas no cabeçalho do script).

Conferir as janelas contra a inclusão em D-5 (o RF12 não valida demonstração, mas o app e os relatórios futuros leem): Retorno A em D+5 está na janela (D-5 + 10 ± 7); `CAND-002` Triagem D-5 14:00 está em D-5 ± 3 e **atrasada** de propósito; Retorno B em D+25 (dia 30 ± 7).

Conta: `INSERT INTO usuarios` com `perfil = 'PARTICIPANTE'` e o hash copiado (D3), depois `UPDATE candidatos SET usuario_id = ...` somente quando o candidato existe, ainda sem conta e a conta ainda sem vínculo (mesmo modelo do `R__demo_24`, protegido pelo índice `uk_candidatos_usuario`).

Pedidos: `CAND-002` com motivo "Consulta no mesmo horário" e `data_preferida` D+9; `CAND-003` com motivo "Viagem de trabalho na semana" e **sem** data preferida (cobre os dois formatos que o PBI-27 vai exibir). `criado_em` em D-1 e D-2, `versao` 0, `respondido_*` nulos.

Antes de escrever: ler `V7_26_1__participant_requests.sql` para os `CHECK`s e as colunas obrigatórias, e `usuarios` para as colunas da conta (**P0**).

### 4.2 `DemoDataIntegrationTest` (RQ-05)

Mudança pequena e localizada:

```java
private static final List<String> ESTUDOS_DA_SPRINT3 = List.of(ESTUDO_PLANEJAMENTO, ESTUDO_RECRUTAMENTO, ESTUDO_ACOMPANHAMENTO /* + os que o P0 achar */);
private static Map<String,Integer> contagens(JdbcTemplate jdbc)   // passa a chamar contagens(jdbc, ESTUDOS_DA_SPRINT3)
```

Um mapa `tabela → cláusula de escopo` (estudo direto: `estudo_id in (...)`; encadeadas: `candidato_id in (select id from candidatos where ...)`, `participacao_id in (...)`, `visita_id in (...)`; `usuarios`: os do perfil demo da Sprint 3, isto é, excluindo `demo.solicitante@...`). O mapa mora no `support/BancoDemo` (D8) para a T142 e a T157 **só acrescentarem** uma entrada ao conjunto de estudos.

O P0 lista os estudos do banco carregado (`select id from estudos`) para a constante ficar completa. Os números esperados (`AGENDADA:3`, 10 visitas, 7 participações, 2 vínculos) **não mudam**: se algum precisar mudar, é sinal de que o escopo está errado, e a diferença é registrada antes de corrigir.

Consultas por código solto (`'CAND-004'`, `'CAND-005'`) ganham `and c.estudo_id = ?` com o estudo da Sprint 3.

### 4.3 `DemoSolicitacoesTest` (RQ-01 a 04 · critério do PBI-27)

Banco H2 em memória pelo `BancoDemo`. Casos:

| CT | Verifica |
|---|---|
| CT-01 | Estudo `EXECUCAO`, limite 8, 3 participações, 3 candidatos `INCLUIDO`, critério, 3 visitas previstas, avaliação aprovada e consentimento de cada um |
| CT-02 | Visitas agendadas: `CAND-001` Triagem `REALIZADA` + Retorno A em D+5 09:00 + Retorno B em D+25 09:00; `CAND-002` Triagem D-5 14:00 (atrasada) + Retorno A D+6 10:00; `CAND-003` Retorno A D+4 11:00 (datas conferidas com `datediff` contra `current_date`, como o teste da T105) |
| CT-03 | Conta `demo.solicitante@...`: perfil `PARTICIPANTE`, `matches("senha-de-teste")`, vinculada ao `CAND-001` do estudo novo; `participante@...` continua no P1 e `demo.participante@...` no P6 |
| CT-04 | **Exatamente dois** pedidos `PENDENTE`, tipo `REAGENDAMENTO`, de `CAND-002` e `CAND-003`, na visita Retorno A de cada um, com motivo de 5 ou mais caracteres e `respondido_em` nulo |
| CT-05 | Duas execuções seguidas do script não mudam nenhuma contagem **do estudo novo nem do escopo da Sprint 3**; uma alteração feita pelo usuário (`observacao` de uma visita) sobrevive às duas cargas |
| CT-06 | A carga **não altera** o escopo da Sprint 3 (`contagens` antes e depois do script 26) e `CAND-001` do estudo antigo continua com o mesmo id e a mesma conta |
| CT-07 | Sem o estudo-base de usuários (script 26 executado em banco só com migrations): não insere nada e não falha |
Retirada, `CAND-004` e `CAND-005` são da T142 e não são testados aqui (ver R4).

### 4.4 `DemoSolicitacoesEndpointTest` (D7 · prova do roteiro sem emulador)

`@SpringBootTest` + MockMvc com o perfil demo e H2 próprio (`@DirtiesContext`, porque muda dados). Executa **o roteiro do Maestro**, passo a passo, pela API:

1. login de `demo.solicitante` (`POST /api/auth/login`);
2. `GET /api/me/visitas/proximas`: duas visitas, Retorno A antes de Retorno B, ambas com `podeConfirmar` e `podePedirReagendamento` verdadeiros;
3. `POST .../confirmacao` em Retorno A: 200, `presencaConfirmadaEm` preenchido, `podeConfirmar` falso;
4. `POST .../pedidos-reagendamento` em Retorno B com motivo curto ("abc"): 400 `MOTIVO_OBRIGATORIO`, a mensagem que o app mostra em `erro-motivo`;
5. o mesmo pedido com motivo válido: 201 `PENDENTE`;
6. `GET /api/me/pedidos`: um item, o de Retorno B;
7. a conta `demo.solicitante` **não enxerga** os pedidos de `CAND-002` e `CAND-003` (isolamento com dados reais de demonstração).

Esse teste é o que torna o fluxo Maestro verificável quando não há emulador, e documenta os textos de erro que as capturas vão mostrar. Reaproveita `FormatoDeErro` da T127.

### 4.5 Maestro e o Jest dos identificadores (RQ-07 a 09)

`mobile/ClinicalStudyPB/.maestro/`:

```
fluxo-solicitacoes.yaml          # o fluxo (arquivo separado, ajuste 15)
subfluxos/entrar.yaml            # abre o Expo, espera o login, entra com ${EMAIL}/${SENHA}
subfluxos/sair.yaml              # Perfil -> botao-sair -> volta ao login
```

Cabeçalho do fluxo (RQ-09): pré-requisitos como no `fluxo-participante.yaml` **mais** "banco recém-criado" (`docker compose down -v && docker compose up --build -d --wait`), com o aviso de que o fluxo **muda os dados** (confirma e cria um pedido) e de que as visitas "futuras" envelhecem (seção 7 das convenções).

Roteiro (RQ-07): `entrar` → aba **Visitas** → `cartao-visita` de **Retorno A** → `botao-confirmar-presenca` → conferir "Presença confirmada" → `rf19-confirmacao` → voltar e conferir o selo na lista → abrir **Retorno B** → `botao-pedir-reagendamento` → `campo-motivo` com texto curto → `botao-enviar-pedido` → conferir `erro-motivo` → `rf19-erro-motivo` → motivo válido → enviar → selo de pedido pendente na visita → `rf19-pedido-reagendamento` → Perfil → `link-meus-pedidos` → `cartao-solicitacao` com o motivo → `rf19-meus-pedidos` → `sair`. Só texto visível e `testID`, sem coordenada; `env` com `ESTUDO`, `VISITA_A`, `VISITA_B` e `MOTIVO`.

`src/telas/__tests__/identificadores-solicitacoes-e2e.test.tsx` (D6): lê o YAML, extrai os `id:` e os textos citados em `assertVisible`/`tapOn`, e confere que cada um aparece em uma das telas renderizadas (Visitas, detalhe da visita, reagendar, Meus pedidos, Perfil), com as mesmas API simuladas de `api/mocks`. Falha com a lista dos ids que nenhuma tela tem. Passo novo no fluxo sem tela correspondente quebra o teste, sem editar o teste. O fluxo tem de rodar no Jest sem emulador.

## 5. Passos

| Passo | Conteúdo | Tempo |
|---|---|---|
| P0 | Branch `feat/task128-e2e-demo-rf19` a partir da `develop` (se o PR #66 da T127 ainda não entrou, a partir de `feat/task127-backend-testes-rf19`). Ler `V7_26_1`, a tabela `usuarios`, os textos de `utils/solicitacoes.ts`. Listar `select id from estudos` no banco demo. Medir o ambiente: `adb devices`, `emulator -list-avds`, `maestro --version`, `docker ps`. Linha de base: `.\mvnw.cmd test "-Dtest=Demo*,AgendamentoEndpointTest,HistoricoParticipanteEndpointTest,ResultadoAtividadeEndpointTest,RetiradaEndpointTest"` | 20 min |
| P1 | `support/BancoDemo` e o ajuste do `DemoDataIntegrationTest` (escopo e filtros por estudo). **Rodar antes de existir o script 26**: tudo continua verde, prova que o ajuste não muda nada | 20 min |
| P2 | `R__demo_26_solicitacoes.sql` e `DemoSolicitacoesTest` (CT-01 a 07), escrito primeiro o teste e depois o script | 35 min |
| P3 | `DemoSolicitacoesEndpointTest` (roteiro por HTTP) e a rodada dos testes que carregam `db/demo` (RQ-06); corrigir no mesmo PR o que o estudo novo afetar, inclusive `scripts/verificar-*.py` se contar dados globais | 25 min |
| P4 | Subfluxos, `fluxo-solicitacoes.yaml` e o teste Jest dos identificadores | 30 min |
| P5 | **Execução no emulador** (RQ-10), se o P0 achou emulador e `maestro`: banco novo, Expo, fluxo, capturas copiadas para `docs/imagens/sprint4/`. **Se não achou:** não gerar nada; registrar "não executado" com o motivo exato | 20 min (ou 5) |
| P6 | PostgreSQL 16 descartável **em outra porta (nunca a 5433)**: subir o backend no perfil demo, conferir contagens e rodar a carga duas vezes (RQ-04). README, `docs/sprint4/e2e-mobile-evidencia.md`, `docs/sprint4/bastao-pbi-26.md`, `docs/testes/testes-t128.md`, tabela do README da sprint, PR | 30 min |

Total: cerca de 3h. Se apertar, cortar nesta ordem: execução no PostgreSQL do P6 (fica para o job do CI, anotado), CT-07, o teste Jest por leitura do YAML (cair para a lista fixa de ids). **Não cortar:** o script, CT-04, CT-05, o ajuste do P1 e o teste de endpoint do P3 (são os RQ-01 a 06 e o critério "o PBI-27 tem dois pedidos").

## 6. Documentação (RQ-11 e 12)

| Arquivo | Conteúdo |
|---|---|
| `README.md` | Linha do RF19 na tabela de status (🟡 se o Maestro não rodou; ✅ só com a execução registrada); comportamento do RF19 no app, no mesmo formato da linha do RF18 (selos, "Meus pedidos", erros por código: `MOTIVO_OBRIGATORIO`, `PRESENCA_JA_CONFIRMADA`, `PEDIDO_REAGENDAMENTO_PENDENTE`, `VISITA_JA_OCORREU`...); conta `demo.solicitante@clinicalstudy.test` na tabela de credenciais; links das capturas |
| `mobile/ClinicalStudyPB/README.md` | Seção "E2E com Maestro": o fluxo novo, o aviso de que muda dados e como recriar o banco |
| `docs/sprint4/e2e-mobile-evidencia.md` | Ambiente, comando, resultado **real** (executado ou não executado, com o motivo) e a lista das capturas que existem |
| `docs/sprint4/bastao-pbi-26.md` | **O que entrou:** tabela `solicitacoes_participante` (colunas e `CHECK`s), `RegraSolicitacao` (ordem dos códigos), endpoints, selos. **Como testar:** gerar um pedido pelo app (`demo.solicitante`, Retorno B), ou por `curl`; ver os dois pedidos de demonstração por SQL (`select ... from solicitacoes_participante where situacao = 'PENDENTE'`), já que `CAND-002` e `CAND-003` não têm conta e o coordenador só os verá na T129 e na T132. **O que o PBI-27 reaproveita:** `SolicitacaoParticipante`, `RegraSolicitacao`, `CenarioSolicitacao`, `FormatoDeErro`, `DisparoSimultaneo`, `BancoDemo`, o script 26, e os pontos de encaixe da seção 8 das convenções. **Atenção:** os dados envelhecem (recriar o banco antes da apresentação) |
| `docs/testes/testes-t128.md` | Resultados, matriz RQ → teste, defeitos (`D-T128-NN`) e desvios |
| `docs/design/sprint4/README.md` e o documento da T128 | Situação e rastreabilidade |

## 7. Riscos

| ID | Risco | Mitigação |
|---|---|---|
| R1 | O emulador ou o Maestro não existem na máquina (nunca rodaram na Sprint 3) | P0 mede antes de qualquer promessa. Sem eles, o RQ-10 se cumpre com o registro "não executado" e o D7 (teste por HTTP) dá a evidência possível. Nenhuma captura é inventada, nem copiada de outra sprint |
| R2 | O script passa no H2 e falha no PostgreSQL (tipos, `INTERVAL`, `datediff`) | Só construções já usadas no `R__demo_23`; P6 roda no PostgreSQL real, e o job `Backend (testes no PostgreSQL)` do CI carrega o perfil demo (conferir no P0) |
| R3 | O escopo do P1 muda um número esperado sem querer | P1 roda **antes** do script 26; qualquer diferença é do escopo, não dos dados |
| R4 | A T142 precisa colocar `CAND-004` e `CAND-005` no mesmo estudo e o `DemoSolicitacoesTest` passa a contar "3 participações" | O teste afirma os três candidatos **por código** (`containsAll`) e a contagem do estudo por constante `PARTICIPANTES_DO_SCRIPT_26`; a T142 muda uma constante, não vários testes. Anotado no bastão |
| R5 | `CAND-001` repetido em estudos diferentes confunde consultas por código | Constraint de unicidade é por estudo (conferir no P0); toda consulta nova filtra por `estudo_id` |
| R6 | O teste de endpoint (P3) quebra se rodar depois de outro que mudou o mesmo banco | H2 próprio por classe e `@DirtiesContext`; sem dependência de ordem |
| R7 | Visitas "futuras" envelhecem e o fluxo falha dias depois | Cabeçalho do YAML e o bastão mandam recriar o banco; o teste de endpoint usa a data da carga, então não envelhece |
| R8 | A conta nova entra em contagens de usuários de outros testes (por exemplo, listagens de usuários do perfil `demo` em testes de web) | Rodar a busca `demo\.` nos testes no P0; só entra no escopo da Sprint 3 pelo mapa do P1 |

## 8. Falhas e registro

Toda falha é registrada em `docs/testes/registro-de-defeitos.md` e em `docs/testes/testes-t128.md` como `D-T128-NN` (mensagem exata, causa, se é do teste ou do código) **antes** de corrigir. Nenhum teste é excluído sem registro.

## 9. Definition of Done

- [ ] `DemoSolicitacoesTest` (CT-01 a 07) e `DemoSolicitacoesEndpointTest` passam; carga duas vezes sem duplicar
- [ ] `DemoDataIntegrationTest` com os mesmos números esperados, filtrado pelos estudos da Sprint 3
- [ ] `AgendamentoEndpointTest`, `HistoricoParticipanteEndpointTest`, `ResultadoAtividadeEndpointTest`, `RetiradaEndpointTest` e todos os `Demo*Test` verdes; `scripts/verificar-*.py` conferidos
- [ ] Script rodado em PostgreSQL descartável, ou a pendência registrada com o job do CI como prova
- [ ] `fluxo-solicitacoes.yaml` com cabeçalho de pré-requisitos; Jest dos identificadores verde
- [ ] Execução no emulador registrada: **executada** (com as quatro capturas `rf19-*` em `docs/imagens/sprint4/`) ou **não executada** (com o motivo, sem captura)
- [ ] README, bastão do PBI-26 e documento de testes no repositório; dois pedidos pendentes de demonstração disponíveis para o PBI-27
- [ ] CI verde; PR para a `develop`, sem `Co-Authored-By` (regra do repositório)

## 10. O que passa adiante

| # | Para | Item |
|---|---|---|
| H1 | T129 e T132 | Os dois pedidos do script 26 são os primeiros dados da lista do coordenador |
| H2 | T142 | `R__demo_28` depende do 26; `BancoDemo`, o mapa de escopo, os subfluxos `entrar` e `sair` e o padrão do teste Jest por YAML servem ao fluxo da retirada |
| H3 | T157 | O consolidado da Release 2 usa o mesmo conjunto de ids e a mesma lista de estudos do escopo |
| H4 | T159 | O fluxo roda no CI com emulador sem mudança, desde que o banco seja recriado antes |
