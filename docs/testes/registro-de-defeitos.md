# Registro de defeitos e não conformidades — ClinicalStudyPB

Registro vivo dos defeitos encontrados nos testes e nas revisões, do primeiro ao último, para manter a **rastreabilidade** entre requisito, teste e correção. Cada linha tem um identificador estável: use-o na mensagem do commit e na descrição do Pull Request que corrige o defeito.

Este é o resumo oficial. O histórico completo (causa, resolução, o que funciona e o que não funciona, alterações e PRs) está na [rastreabilidade de erros e alterações](../rastreabilidade/rastreabilidade-erros-e-alteracoes.md), que usa os mesmos identificadores e estados. Relatórios que usam este registro: [Sprints 1 a 3](relatorio-de-testes-sprints-1-a-3.md) e [Release 1](relatorio-de-testes-release1.md).

**Atualizado em 16/11/2026**, sobre o ramo `develop` no commit `3257595`.

| Como registrar um defeito novo | |
|---|---|
| 1 | Acrescente uma linha na tabela da seção 1 com o próximo identificador, a origem, a evidência (comando, teste e mensagem) e o estado |
| 2 | Mude o estado quando houver correção e aponte o commit ou o PR. Não apague defeitos fechados |
| 3 | Atualize também a rastreabilidade de erros e a seção 6 do `README.md`, em uma branch de documentação própria (nunca junto da branch de uma task) |

| Legenda | Significado |
|---|---|
| Severidade **Alta** | Perde dado, burla regra ou bloqueia o fluxo principal |
| Severidade **Média** | Comportamento incorreto com contorno, ou bloqueia um merge |
| Severidade **Baixa** | Cosmético, de teste ou de processo |
| Estado **Aberto** | Sem correção |
| Estado **Em verificação** | Corrigido e mesclado; falta confirmação (em geral, do CI) |
| Estado **Fechado** | Corrigido e verificado |

## 1. Resumo

| ID | Data | Origem | Descrição | Severidade | Estado | Teste que o cobre | Resolução |
|---|---|---|---|---|---|---|---|
| B-T67-01 | Nov/2026 | Sprint 1 (segurança) · T67 | CORS com origens fixas no código impedia servir a web em outra porta ou host | Média | Fechado | `CorsIntegrationTest`, `CorsOrigensConfiguradasIntegrationTest` | `CORS_ALLOWED_ORIGINS` |
| B-T68-01 | Nov/2026 | Sprint 2 · T42 | `PUT`/`POST` do estudo aceitavam mudar o estado fora da transição, permitindo abrir o recrutamento sem critério ou visita | Alta | Fechado | `EstudoServiceTest`, `EstudoTransicaoRf07Test` | `409 ESTADO_ALTERADO_FORA_DA_TRANSICAO` |
| B-T68-02 | Nov/2026 | Sprint 2 · T54 | Candidato incluído podia ser reavaliado | Média | Fechado | `AvaliacaoEndpointTest` | `409 CANDIDATO_JA_INCLUIDO` |
| B-T68-03 | Nov/2026 | Sprint 2 · T60 | A inclusão podia ultrapassar o limite de vagas sob concorrência | Alta | Fechado | `ParticipacaoConcorrenciaTest` | Bloqueio pessimista do estudo |
| B-T68-04 | Nov/2026 | Sprint 2 · PR #5 | `AuthContext` e `Login` do PR #5 quebravam o lint, usavam endpoint e chave de token errados e duplicavam a `LoginPage` | Média | Fechado | `AuthContext.test.tsx`, E2E de login | `AuthContext` sobre a sessão real; `Login` duplicado removido |
| B-AUD-01 | Nov/2026 | Sprint 2 · T62 | Faltava o teste de endpoint dos participantes e o teste de concorrência não limpava os dados | Baixa | Fechado | `ParticipacaoEndpointTest` (15) | Teste criado e limpeza no `@AfterEach` |
| D-S2-01 | 07/11/2026 | Sprint 2 · merge `518fc2e` | Depois do merge da `main`, o backend não compilava com os testes antigos (`ConsentimentoServiceTest`, `VisitaServiceTest`) | Média | Fechado | Suíte completa (376 testes na época) | Testes adaptados ao bloqueio de escrita do estudo |
| D-S2-02 | 07/11/2026 | Sprint 2 · commit `0306618` | `.env.e2e` versionado apesar do `.gitignore` | Baixa | Fechado | — | Removido do índice |
| D-S2-03 | 09/11/2026 | Sprint 2 · commit `1394554` | Arquivos `.pyc` rastreados no Git | Baixa | Fechado | — | Removidos; `__pycache__` ignorado |
| D-S2-04 | 09/11/2026 | Sprint 2 · commit `4151afc` | 4 documentos duplicados com nome corrompido | Baixa | Fechado | — | Duplicatas removidas |
| D-S3-00 | 12/11/2026 | Sprint 3 · T73 · PR #10 | A T73 divergia do documento de design (versão, auditoria, cascata, CHECKs) | Média | Fechado | `VisitaAgendadaRepositoryTest` | Migration `V6_19_1` reescrita |
| D-S3-01 | 13/11/2026 | Sprint 3 · T75 · PR #12 | `validaLimitesInclusivosDaJanela` falhava: agendava uma data passada e a regra (correta) a recusava | Média | Fechado | `AgendamentoVisitaServiceTest` | `961952f`; PR #12 mesclado em `8d54754` |
| OBS-12-01 | 13/11/2026 | Sprint 3 · T75 · PR #12 | A entidade `VisitaAgendada` perdeu o `@UniqueConstraint` | Média | Fechado | `VisitaAgendadaRepositoryTest` | Restaurado no PR #17 |
| OBS-12-02 | 13/11/2026 | Sprint 3 · T75 · PR #12 | A entidade perdeu o `@PreUpdate` | Baixa | Fechado | — | Restaurado no PR #17; removido de novo na T76 (ver D-S3-11) |
| OBS-12-03 | 13/11/2026 | Sprint 3 · T75 · PR #12 | `criadoPor` e `criadoEm` deixaram de ser `updatable = false` | Baixa | Fechado | — | Restaurado no PR #17 |
| OBS-12-04 | 13/11/2026 | Sprint 3 · T75 · PR #12 | Códigos e tipo de erro do serviço diferiam do contrato `openapi-sprint3.yaml` | Média | Fechado | `ContratoOpenApiSprint3Test` | Corrigido na T76 (PR #21) |
| D-S3-02 | 15/11/2026 | Sprint 3 · T75 | `AgendamentoVisitaServiceTest` com 3 falhas: datas do relógio real contra `Clock` fixo | Média | Fechado | `AgendamentoVisitaServiceTest` | `Clock` fixo no teste (PR #17) |
| D-S3-03 | 15/11/2026 | Sprint 3 · T96 | Push direto na `develop`, sem Pull Request (`eb37e3a`), porque a branch foi criada com o upstream na `develop` | Média | Aberto | `HistoricoParticipanteServiceTest`, `HistoricoParticipanteEndpointTest` | Upstream removido; ⏳ falta o review do commit |
| D-S3-04 | 15/11/2026 | Sprint 3 · T85 · `task80-85` | 32 erros em `DesfechoEndpointTest` (participação ainda não gravada antes do INSERT por SQL) | Média | Fechado | `DesfechoEndpointTest` (33) | `flush()` no cenário de teste (PR #20) |
| D-S3-05 | 15/11/2026 | Sprint 3 · `task80-85` | Conflito da branch com a `develop` em 5 arquivos | Média | Fechado | Suíte completa | Resolvido e mesclado (PR #20) |
| D-S3-06 | 15/11/2026 | Sprint 3 · `task80-85` | T84 (RQ-T84-07 a 10), T86, T78 e T79 por fazer; T83 estava bloqueada pela T77 | Média | Aberto (parcial) | — | T77 (PR #23) e T83 (PR #20) na `develop`; restam T84, T86, T78 e T79 |
| D-S3-07 | 15/11/2026 | Sprint 3 · T76 | Ordem das regras: o estado do estudo era checado antes do participante | Média | Fechado | `AgendamentoVisitaServiceTest` | `c298605` |
| D-S3-08 | 15/11/2026 | Sprint 3 · T76 (CI H2) | `filtraEPaginaAgenda` voltava vazio no CI por diferença de fuso (UTC contra America/Recife) | Média | Fechado | `AgendamentoEndpointTest` | `17a4030` |
| D-S3-09 | 16/11/2026 | Sprint 3 · T76 (CI PostgreSQL) | `could not determine data type of parameter $2` na consulta da agenda | Média | Em verificação | `AgendamentoEndpointTest` (H2) | `d594e19` (PR #21); falta confirmar o job PostgreSQL do CI |
| D-S3-10 | 15/11/2026 | Sprint 3 · T76 (rodada local) | `DemoDataIntegrationTest` falhou 2 testes localmente (esperava 3 participantes, achou 5) | Baixa | Em verificação | `DemoDataIntegrationTest` (passa em 16/11) | Não reproduzido; causa não esclarecida |
| D-S3-11 | 15/11/2026 | Sprint 3 · T76 | A T76 removeu o `@PreUpdate` de `VisitaAgendada` | Baixa | Em verificação | Sem teste | A decidir pelo revisor |
| D-S3-12 | 15/11/2026 | Sprint 3 · verificação local | `cmd //c mvnw.cmd ...` não rodava e, com `-q`, parecia sucesso | Baixa | Fechado | — | Refeito com `./mvnw.cmd` |
| D-S3-13 | 15/11/2026 | Sprint 3 · ferramentas | Heredoc grande falhou e Python indisponível no ambiente | Baixa | Fechado | — | Ferramentas de escrita de arquivos |
| D-S3-14 | 16/11/2026 | Sprint 3 · T77 (CI Docker) | Build do backend falhou com Maven Central respondendo 429 (Too Many Requests); não é erro do código nem do banco | Média | Em verificação | Job "Ambiente Docker (T67)" | Retry de 5 tentativas no Dockerfile (PR #24); falta um job verde |
| D-T109-01 | 19/11/2026 | Sprint 3 · T109 (primeira rodada do backend) | `ContratoOpenApiSprint3Test.operacoesDeclaramAsRespostasDeErro` falhou: `GET /api/me/estudos` declara só `200, 401, 403`, e o teste exige `404` e `409` em toda operação | Baixa | Fechado | `ContratoOpenApiSprint3Test.operacoesDeclaramAsRespostasDeErro` | Erro da **premissa do teste** (escrita para a agenda, com 404/409 possíveis): a lista do `/me` não tem id nem regra de negócio. Teste refinado (404 e 409 deixam de ser exigidos onde são impossíveis; nada removido). Detalhe em [testes-t109](testes-t109-acesso-do-participante-e-endpoints-me.md#4-falhas-encontradas-e-correções) |
| D-T109-02 | 19/11/2026 | Sprint 3 · T109 (primeira rodada do backend) | `MeEndpointTest.detalheDoEstudoDaConta` falhou: `jsonPath("$.resumo.length()")` devolveu `null` | Baixa | Fechado | `MeEndpointTest.detalheDoEstudoDaConta` | Erro do **teste novo** (a função `length()` do JsonPath não se aplica a texto); o código estava correto. Asserção trocada por `matchesPattern("(?s).{1,160}")`. Detalhe em [testes-t109](testes-t109-acesso-do-participante-e-endpoints-me.md#4-falhas-encontradas-e-correções) |
| D-T110-01 | 20/11/2026 | Sprint 3 · T110 (primeira rodada do app) | `npm run typecheck` falhou em `login.tsx`: `useRef<TextInput>` não tem `focus` neste React Native | Baixa | Fechado | `npm run typecheck` | Erro do **código novo**; `ref` tipado com `ComponentRef<typeof TextInput>`. [testes-t110](testes-t110-login-e-logout-no-app.md#4-falhas-encontradas-e-correções), F-T110-01 |
| D-T110-02 | 20/11/2026 | Sprint 3 · T110 (primeira rodada do app) | `npm run lint` falhou em `(tabs)/index.tsx`: `react-hooks/set-state-in-effect` | Baixa | Fechado | `npm run lint` | Erro do **código novo**; `setState` só em callbacks assíncronos. F-T110-02 |
| D-T110-03 | 20/11/2026 | Sprint 3 · T110 (testes novos) | `login.test` estourou 5000 ms no primeiro teste (intermitente, carga das 8 suítes em paralelo) | Baixa | Fechado | `login.test.tsx` | Erro do **ambiente de teste**; `jest.setTimeout(30000)` no arquivo novo. F-T110-03 |
| D-T110-04 | 20/11/2026 | Sprint 3 · T110 (testes novos) | O teste de envio pendente travava: `await fireEvent.press` esperava a promessa que o próprio teste controlava; três reparos seguidos (F-T110-05 a 07) causaram cascata de 11 falhas, `props.onPress` indefinido e `{enter}` inválido | Baixa | Fechado | `login.test.tsx` › "desabilita o botão durante o envio…" | Erro do **teste novo**; tela correta. Passou a usar `userEvent` (`press` e `type(..., { submitEditing: true })`). F-T110-04 a 07 |

Nota: estas linhas foram registradas na branch da task (como a T109); a rastreabilidade de erros e o `README.md` raiz ainda precisam ser atualizados em branch de documentação própria (pendência P23).

Resumo em 16/11/2026: **29 itens** registrados; **23 fechados**, **4 em verificação** (D-S3-09, 10, 11 e 14) e **2 abertos** (D-S3-03 e D-S3-06, ambos de processo e de tasks por fazer). Nenhuma falha de teste na `develop` (672 testes de backend e 257 de web).

---

## 2. Detalhe dos itens que ainda não estão fechados

| Item | Campo | Valor |
|---|---|---|
| **D-S3-03** | Origem | T96, commit `eb37e3a` direto na `develop` |
| | Causa | A branch foi criada com `checkout -b x origin/develop`, o que define o upstream como a `develop`; o push caiu direto nela |
| | Correção | `git branch --unset-upstream`; as próximas branches são criadas com `--no-track` |
| | Pendência | Pedir o review do commit por link, sem criar outra branch |
| **D-S3-06** | Origem | `task80-85` (T83 a T86) e PBI-19 |
| | Já resolvido | T77 (PR #23) e T83 (PR #20) na `develop` |
| | Pendência | T84 (RQ-T84-07 a 10), T86 (E2E e documentação do RF13), T78 e T79 |
| **D-S3-09** | Origem | T76, consulta `buscarAgenda` |
| | Causa | `(:de is null or ...)`: com valor nulo o PostgreSQL não infere o tipo |
| | Correção | Consulta sem parâmetro nulo (`>= :de`, `<= :ate`, `situacao in :situacoes`) |
| | Pendência | O job "Backend (testes no PostgreSQL)" do CI confirma; não foi executado localmente |
| **D-S3-10** | Origem | `DemoDataIntegrationTest`, rodada local de 15/11 |
| | Situação | Não se reproduziu no CI nem em 16/11 (9 testes, 0 falhas); causa não confirmada |
| **D-S3-11** | Origem | T76 removeu o `@PreUpdate` de `VisitaAgendada` |
| | Efeito | Nenhum hoje: o reagendamento e o desfecho definem `alteradoPor` e `alteradoEm` no serviço |
| | Pendência | O revisor decide entre restaurar o `@PreUpdate` ou aceitar a auditoria só pelo serviço |
| **D-S3-14** | Origem | Job "Ambiente Docker (T67)" do CI |
| | Causa | Limite de requisições do Maven Central (HTTP 429) no runner |
| | Correção | Cada passo do `mvn` do Dockerfile repete até 5 vezes, esperando 20, 40, 60 e 80 s |
| | Pendência | Um job verde no CI; se o 429 persistir, usar cache ou espelho do Maven |

## 3. Defeito D-S3-01 (histórico, fechado)

| Campo | Valor |
|---|---|
| **Pull Request** | #12, branch `task/t75/domain`, autoria de zePadd |
| **Task e requisito** | T75, regras de agendamento (RQ-T75-04: a data é de hoje em diante e, depois, dentro da janela) |
| **Mensagem** | `AgendamentoVisitaServiceTest.validaLimitesInclusivosDaJanela:119 ConflitoRegra A data agendada não pode estar no passado.` |
| **Causa** | O teste fixava "hoje" em 12/11/2026 e agendava `HOJE.minusDays(2)` esperando-a como limite inferior da janela, mas o serviço verifica a data passada **antes** da janela (ordem do design). O erro estava no teste |
| **Determinístico?** | Sim: o relógio é fixo no teste (`Clock.fixed`) |
| **Correção** | `961952f` (zePadd, 14/11); PR #12 mesclado em `8d54754` |
| **Estado** | **Fechado** |

---

## 4. Falhas de teste da T111 (vínculo da conta do participante)

> Seção própria da T111, em ordem de ocorrência. Regra do projeto: **a falha é registrada aqui antes de ser corrigida** e nenhum teste é excluído. Os testes e o contexto estão em [testes-t111](testes-t111-vinculo-da-conta-do-participante.md). Os registros D-T109-01/02 e D-T110-01 a 04 estão nas branches da T109 e da T110.

### D-T111-01 · Dados do teste novo repetiam nome e data de nascimento no mesmo estudo

| Campo | Valor |
|---|---|
| **Data e rodada** | 22/11/2026 · 1ª rodada completa do backend (`./mvnw test`, 718 testes) |
| **Task e requisito** | T111, RQ-T111-01 (migration `V6_24_1`) |
| **Testes** | `FlywayMigrationIntegrationTest.uniqueDaContaDoCandidato` e `contasDiferentesConvivem` (2 erros, ambos meus, escritos nesta task) |
| **Mensagem** | `DuplicateKey ... Unique index or primary key violation: "uk_candidatos_estudo_nome_nascimento" (estudo_id, nome_ficticio, data_nascimento)` ao inserir o segundo candidato |
| **Causa** | Erro do **teste novo**, não da migration: o helper `inserirCandidatoComConta` inseria todos os candidatos de um estudo com o mesmo `nome_ficticio` e a mesma data de nascimento, e o índice único da Sprint 2 (`uk_candidatos_estudo_nome_nascimento`, V4) recusa a segunda linha antes de o teste chegar ao índice novo. A migration `V6_24_1` não tem relação com o erro |
| **Determinístico?** | Sim |
| **Correção** | Gerar o `nome_ficticio` a partir do código do candidato, como nos demais testes |
| **Estado** | **Fechado** em 22/11/2026: corrigido e confirmado nas rodadas seguintes (backend completo: 757 testes, 0 falhas; ver [testes-t111](testes-t111-vinculo-da-conta-do-participante.md), seção 5) |

### D-T111-02 · `MeEndpointTest.listaSoOsEstudosDaConta` vincula duas participações à mesma conta

| Campo | Valor |
|---|---|
| **Data e rodada** | 22/11/2026 · 1ª rodada completa do backend (`./mvnw test`, 718 testes) |
| **Task e requisito** | T111, RQ-T111-01 (índice único `uk_candidatos_usuario`); pendência **P10** da T109 |
| **Teste** | `MeEndpointTest.listaSoOsEstudosDaConta` (T109) |
| **Mensagem** | `DuplicateKey ... Unique index or primary key violation: "uk_candidatos_usuario ON candidatos(usuario_id)" VALUES (UUID '44444444-4444-4444-8444-444444444444')` em `incluir:81`, na linha 101 do teste |
| **Causa** | **Esperada e prevista** na [pendência P10](../design/sprint3/T109-pendencias-para-proximas-tasks.md): o teste liga **dois candidatos à mesma conta** (`CAND-901` e `CAND-902`), o que a regra 7 (um para um) agora proíbe no banco. O erro é da **premissa do teste**; o código de produção está certo e a falha prova que o índice funciona |
| **Determinístico?** | Sim |
| **Correção** | Reescrever o teste sem repetir a conta: a lista de uma conta traz um estudo, e a ordem "da inclusão mais recente para a mais antiga" passa a ser provada no nível do serviço (`MeusEstudosService`, sem o `UNIQUE`). O teste **não é excluído** |
| **Estado** | **Fechado** em 22/11/2026: corrigido e confirmado nas rodadas seguintes (backend completo: 757 testes, 0 falhas; ver [testes-t111](testes-t111-vinculo-da-conta-do-participante.md), seção 5) |

### D-T111-03 · Os helpers dos testes de endpoint e de corrida repetiam o nome do candidato (mesma causa do D-T111-01)

| Campo | Valor |
|---|---|
| **Data e rodada** | 22/11/2026 · 2ª rodada (testes da T111 e dos arquivos que ela tocou, 133 testes, 2 erros) |
| **Task e requisito** | T111, RQ-T111-03/04 (regras e corrida do vínculo) |
| **Testes** | `ContaParticipanteEndpointTest.contaJaVinculada` (linha 264) e `ContaParticipanteConcorrenciaTest.mesmaContaEmVariosParticipantes` (linha 134), ambos escritos nesta task. Na rodada, os outros 14 testes do endpoint e o outro de corrida passaram |
| **Mensagem** | `DuplicateKey ... uk_candidatos_estudo_nome_nascimento` ao inserir o **segundo** candidato do mesmo estudo (só os testes que criam dois candidatos no mesmo estudo chegam a esse ponto) |
| **Causa** | Erro do **teste novo**, igual ao D-T111-01: os helpers `criarParticipacao` e `novaParticipacao` fixam `nome_ficticio` e `data_nascimento`, e o índice único da Sprint 2 recusa o segundo candidato igual no mesmo estudo. Repeti o padrão porque copiei os helpers sem tornar o nome único. O vínculo e o banco estão certos |
| **Determinístico?** | Sim |
| **Correção** | Nome do candidato derivado do código (`"Pessoa " + codigo`), nos dois helpers |
| **Estado** | **Fechado** em 22/11/2026: corrigido e confirmado nas rodadas seguintes (backend completo: 757 testes, 0 falhas; ver [testes-t111](testes-t111-vinculo-da-conta-do-participante.md), seção 5) |

### D-T111-04 · Quatro testes antigos da web estouraram 5 s na rodada completa e passaram isolados

| Campo | Valor |
|---|---|
| **Data e rodada** | 22/11/2026 · 1ª rodada completa da web (`npx vitest run`, 275 testes: 271 passaram, 4 falharam) |
| **Task e requisito** | T111 (a mudança da ficha e da área de ações); nenhum requisito específico |
| **Testes** | `mocks.test.tsx` (2: "a aba de critérios lista os dados do mock…" e "o mock devolve o erro de duplicidade…"), `FichaCandidatoPage.test.tsx` ("mostra os dados do candidato e as três seções…") e `AbaAgenda.test.tsx` ("lista a agenda do estudo…"). Nenhum é da T111 e nenhum dos arquivos foi alterado |
| **Mensagem** | Estouro do tempo do teste (5,0 a 7,1 s; o limite do Vitest é 5 s) |
| **Causa** | Provável **carga da máquina** na execução em paralelo: os mesmos 3 arquivos, rodados sozinhos logo depois, passaram (33 de 33). Os arquivos da T111 (ficha, área de ações, diálogo) passaram na mesma rodada. Causa não confirmada além disso |
| **Determinístico?** | **Não** (intermitente) |
| **Correção** | Nenhuma no código. Reexecutar a suíte completa e conferir no CI; se voltar a ocorrer, tratar como defeito de teste lento (aumentar o limite desses arquivos) em registro próprio |
| **Estado** | **Fechado (não reproduzido)** em 22/11/2026: a suíte completa da web foi reexecutada (27 arquivos, 315 testes) e passou inteira, inclusive com o `mvn verify` rodando ao mesmo tempo. Se voltar no CI, abrir registro próprio |

### D-T111-05 · Dois erros de autoria nos testes novos da web (sintaxe e seletor ambíguo)

| Campo | Valor |
|---|---|
| **Data e rodada** | 22/11/2026 · 1ª execução dos testes novos da web (`npx vitest run src/api/contaParticipante.test.ts src/pages/estudos/detalhe/acompanhamento`: 161 passaram, 1 falhou, 1 arquivo não executou) |
| **Task e requisito** | T111, RQ-T111-09, 10 e 12 (testes de componente) |
| **Testes** | (a) `AreaAcoesParticipante.test.tsx`: **o arquivo inteiro não executou** (`BabelError: Unexpected token (111:0)`; o `eslint` e o `tsc` acusaram `'}' expected`). (b) `FichaParticipantePage.test.tsx` › "depois de vincular, recarrega a conta, mostra a confirmação e esconde o botão": `Found multiple elements with the role "status"` |
| **Causa** | **Erros do teste novo**, nenhum do código de produção. (a) Ao acrescentar o `describe` novo com um script de substituição, removi sem querer o `})` que fechava o `describe` original da T97; os testes antigos não foram apagados, só ficaram sem o fechamento. (b) A ficha já tem outro elemento `role="status"` (a contagem "Exibindo N de N visitas" do filtro), então `getByRole('status')` sem escopo é ambíguo |
| **Determinístico?** | Sim |
| **Correção** | (a) Restaurar o fechamento do `describe` original. (b) Procurar a confirmação dentro da região "Ações do participante" |
| **Estado** | **Fechado** em 22/11/2026: corrigido e confirmado nas rodadas seguintes (backend completo: 757 testes, 0 falhas; ver [testes-t111](testes-t111-vinculo-da-conta-do-participante.md), seção 5) |

### D-T111-06 · Teste novo do Flyway usou uma consulta que só existe no H2 e quebrou no PostgreSQL (CI)

| Campo | Valor |
|---|---|
| **Data e rodada** | 22/11/2026 · CI do PR #42, job "Backend (testes no PostgreSQL)" (757 testes, 1 erro; os outros 5 jobs passaram) |
| **Task e requisito** | T111, RQ-T111-01 (a migration deve funcionar no H2 **e** no PostgreSQL) |
| **Teste** | `FlywayMigrationIntegrationTest.uniqueDaContaDoCandidato:208`, escrito nesta task |
| **Mensagem** | `BadSqlGrammar StatementCallback; bad SQL grammar [SELECT COUNT(*) FROM information_schema.indexes WHERE LOWER(index_name) = 'uk_candidatos_usuario']` |
| **Causa** | Erro do **teste novo**: `information_schema.indexes` existe no H2, mas **não no PostgreSQL**. A migration e o índice estão certos (as demais asserções do mesmo teste e o job H2 passaram). Era exatamente a lacuna que o documento de testes registrava ("não rodei o job do PostgreSQL localmente") |
| **Determinístico?** | Sim |
| **Correção** | Verificar a existência do índice pelo `DatabaseMetaData.getIndexInfo` do JDBC, que é portável, comparando o nome sem diferenciar maiúsculas; o resto do teste (aceita vários sem conta e recusa a mesma conta) não muda |
| **Estado** | **Fechado** em 22/11/2026: com a consulta portável, a suíte completa do backend foi executada contra um **PostgreSQL 16 real** (mesmo setup do job do CI): 757 testes, 0 falhas, `BUILD SUCCESS`; no H2 o `FlywayMigrationIntegrationTest` também passa (14 de 14) |

## 5. Falhas de teste da T113 (testes de backend e de componente do app)

### D-T113-01 · Os quatro testes novos de `MeIsolamentoEndpointTest` receberam 401 no login

| Campo | Valor |
|---|---|
| **Data e rodada** | 22/11/2026 · `./mvnw -B -q test -Dtest='MeIsolamentoEndpointTest,MeusEstudosServiceTest,MeEndpointTest'` (19 testes, 4 falhas) |
| **Task e requisito** | T113, RQ-T113-01, 03, 05 e 06 |
| **Teste** | `MeIsolamentoEndpointTest.aNuncaVeEstudoDeBENemBDeA:124`, `doisParticipantesNoMesmoEstudo:155`, `respostaNaoTrazDadosDoCandidato:171` e `depoisDeVincularAContaVeOEstudo:193`, escritos nesta task |
| **Mensagem** | `AssertionError: Status expected:<200> but was:<401>` (no `POST /api/auth/login`, dentro de `TokenDeTeste.bearer`) |
| **Causa (confirmada no código)** | Erro do **teste novo**: o `AuthService` procura o usuário por `UsuarioService.normalizarEmail(email)` (minúsculas), e o helper `criarConta` gravava o e-mail com maiúsculas (`t113.A.<uuid>@...`), então o login não achava a conta. O código de produção está certo |
| **Determinístico?** | Sim |
| **Correção prevista** | Gravar o e-mail em minúsculas no helper (`toLowerCase(Locale.ROOT)`); asserções inalteradas. Nenhum teste excluído |
| **Estado** | **Fechado** em 22/11/2026: com o e-mail em minúsculas, os 4 testes passam (`MeIsolamentoEndpointTest` 4/4, `MeusEstudosServiceTest` 4/4, `MeEndpointTest` 11/11) |

### D-T113-02 · `ParticipacaoEndpointTest.incluiEDevolveAParticipacao` falha no CI entre 00h e 03h UTC (data esperada no fuso errado)

| Campo | Valor |
|---|---|
| **Data e rodada** | 22/11/2026 (23/11 01:26 UTC) · CI do PR #45, jobs "Backend (Java 21 + Maven)" e "Backend (testes no PostgreSQL)" (o resto passou; localmente, às 22h no fuso de Recife, o teste passou porque a JVM local está no mesmo fuso) |
| **Task e requisito** | Sprint 2 (T62, teste antigo) exposto pela correção #41 (data de inclusão pelo relógio da aplicação); sem relação com os testes da T113 |
| **Teste** | `ParticipacaoEndpointTest.incluiEDevolveAParticipacao:82` |
| **Mensagem** | `JSON path "$.dataInclusao" expected:<2026-11-23> but was:<2026-11-22>` |
| **Causa (confirmada no código)** | Erro do **teste**: espera `LocalDate.now()` (fuso da JVM, UTC no CI), enquanto o `ParticipacaoService`, desde o #41, grava a data com o `Clock` da aplicação (`app.fuso-horario`, padrão `America/Recife`). Entre 21h e 24h em Recife (00h a 03h UTC) os dois dias diferem. O código de produção está certo; o #41 corrigiu o serviço e o `ParticipacaoServiceTest`, mas não este teste de endpoint |
| **Determinístico?** | Sim, dependente do horário da execução (janela de 3 h por dia) |
| **Correção prevista** | Injetar o `Clock` da aplicação no teste e usar `LocalDate.now(clock)`; asserção e demais testes intactos. Outros `LocalDate.now()` dos testes (`CandidatoIntegrationTest:110`, `CandidatoServiceTest:131`, `VisitaAgendadaRepositoryTest:72`) não falharam e ficam fora desta correção, anotados como risco |
| **Estado** | **Fechado** em 22/11/2026: com `LocalDate.now(clock)` o teste passa com a JVM em UTC (`-Duser.timezone=UTC`, 15 de 15) na janela em que falhava (agora, 01h UTC) |

## 6. Falhas de teste da T124 (regras de confirmação e de pedido de reagendamento)

### D-T124-01 · `RegraSolicitacaoTest.motivoCurtoOuEmBranco` esperava erro para `"ab  cd"`, que tem 6 caracteres

| Campo | Valor |
|---|---|
| **Data e rodada** | 01/12/2026 · `./mvnw -o test -Dtest="RegraSolicitacaoTest,AcessoParticipanteTest"` (62 testes, 1 falha) |
| **Task e requisito** | T124, RQ-T124-02 (CT-05) |
| **Teste** | `RegraSolicitacaoTest.motivoCurtoOuEmBranco(String)[7]`, escrito nesta task |
| **Mensagem** | `Expecting code to raise a throwable.` (`RegraSolicitacaoTest.java:347`) |
| **Causa (confirmada no código)** | Erro do **teste novo**: o valor `"ab  cd"` foi pensado como "curto, com espaços no meio", mas tem 6 caracteres depois do `trim` (os espaços internos contam). A regra (mínimo de 5, igual ao da `MaquinaEstadosVisita`) acertou ao aceitá-lo. O código de produção está certo |
| **Determinístico?** | Sim |
| **Correção** | O valor saiu da lista de motivos **inválidos** e entrou, sem ser excluído, como caso **válido** no teste do limite mínimo (`"ab  cd"` passa e volta igual, provando que o `trim` só age nas pontas). Entra também `"ab c"` (4 caracteres com espaço interno) como inválido. Nenhum teste é excluído |
| **Estado** | **Fechado** em 01/12/2026: com `"ab c"` na lista de inválidos e `"ab  cd"` no caso válido, `RegraSolicitacaoTest` passa (51 de 51) e `AcessoParticipanteTest` também (11 de 11). Nenhum teste excluído |

## 7. Falhas de teste da T125 (endpoints /me do RF19)

### D-T125-01 · `MinhasVisitasEndpointTest.semNMaisUm` esperava no máximo 8 consultas e a listagem passou a fazer 9

| Campo | Valor |
|---|---|
| **Data e rodada** | 01/12/2026 · `./mvnw test -Dtest="ContratoOpenApi*Test,MinhasVisitas*Test,MeEndpointTest,MeIsolamentoEndpointTest"` (128 testes, 1 falha) |
| **Task e requisito** | T125, RQ-T125-07 |
| **Teste** | `MinhasVisitasEndpointTest.semNMaisUm`, da T116 (Sprint 3) |
| **Mensagem** | `[participações + próximas + atividades + histórico + contagem + atividades] Expecting actual: 9L to be less than or equal to: 8L` (`MinhasVisitasEndpointTest.java:457`) |
| **Causa (confirmada no código)** | **Teto do teste desatualizado**, não regressão. Cada lista (próximas e histórico) passou a fazer **uma** consulta nova, a dos pedidos pendentes das participações (`pendentesDasParticipacoes`), exigida pelo RQ-T125-07. O teste ainda soma as consultas do desenho da Sprint 3. O que o teste protege (o número não cresce com as visitas) continua valendo: a segunda asserção compara 3 e 15 visitas e passou |
| **Determinístico?** | Sim |
| **Correção** | Teto de 8 para 10 (duas consultas novas, uma por lista), com o texto da asserção atualizado. A igualdade entre 3 e 15 visitas, que é a prova contra N+1, não muda. Nenhum teste excluído |
| **Estado** | **Fechado** em 01/12/2026: `MinhasVisitasEndpointTest` passou (21 de 21) e a suíte completa passou no H2 e no PostgreSQL (1214 de 1214). Nenhum teste excluído ([resultado](testes-t125-endpoints-me-do-rf19.md)) |

### D-T125-02 · A resposta da confirmação trazia `presencaConfirmadaEm` com precisão que o banco não guarda

| Campo | Valor |
|---|---|
| **Data e rodada** | 01/12/2026 · `./mvnw test -Dtest="SolicitacaoMeEndpointTest"` (38 testes, 1 falha) |
| **Task e requisito** | T125, RQ-T125-01 e RQ-T125-05 (CT-19) |
| **Teste** | `SolicitacaoMeEndpointTest.confirmaPresenca`, escrito nesta task |
| **Mensagem** | `[a resposta não diverge do item da lista] expected: ..."presencaConfirmadaEm"="2026-12-01T18:18:15.1665909-03:00"... but was: ..."presencaConfirmadaEm"="2026-12-01T18:18:15.166591-03:00"` (`SolicitacaoMeEndpointTest.java:140`) |
| **Causa (confirmada nos dois valores)** | Defeito do **código**: a resposta da confirmação sai da entidade em memória, com o relógio da máquina em 100 ns (7 casas, Windows); o banco guarda microssegundos (6 casas). A resposta do POST e a leitura seguinte em `proximas` davam texto diferente para o mesmo instante, e o mesmo vale para `criadoEm` do pedido |
| **Determinístico?** | Depende do relógio: aparece sempre que o sistema tem precisão acima de microssegundos (Windows); em Linux costuma passar |
| **Correção** | Os DTOs (`MinhaVisitaResponse`, `MinhaSolicitacaoResponse`) arredondam as datas e horas a microssegundos ao converter, que é o que o banco guarda. A primeira tentativa, truncar, falhou na mesma asserção (`...331939` contra `...33194`): o banco **arredonda** (7ª casa 9 sobe), então o arredondamento é o que iguala O serviço da T124 (PR #63) não foi alterado. Nenhum teste foi alterado nem excluído |
| **Estado** | **Fechado** em 01/12/2026: `SolicitacaoMeEndpointTest` passou (38 de 38) e a suíte completa passou no H2 e no PostgreSQL (1214 de 1214) ([resultado](testes-t125-endpoints-me-do-rf19.md)) |

### D-T125-03 · E2E `agendamento.spec.ts` calculava "hoje" no relógio do runner (UTC) e o servidor usa America/Recife

| Campo | Valor |
|---|---|
| **Data e rodada** | 01/12/2026 (00h46 UTC de 02/12) · CI do PR #64, job "E2E (Playwright)" (2 testes, 3 tentativas cada) |
| **Task e requisito** | Fora do escopo da T125 (teste da T79, RF12); apareceu no CI da T125 |
| **Teste** | `agendamento.spec.ts`: "agenda com a data sugerida, vê a visita na agenda do estudo e reagenda para outro dia da janela" e "recusa a data fora da janela, mostra a janela válida e não grava nada" |
| **Mensagem** | `Expected substring: "05/12/2026 a 09/12/2026"` / `Received string: "RetornoDia 5± 2 dias04/12/2026 a 08/12/202606/12/2026Não agendada—Agendar"` (`AgendamentoParticipantePage.ts:35`) |
| **Causa (confirmada nos valores)** | Defeito do **teste**: a função `dia()` usava `new Date()` local do runner (UTC no CI). Entre 21h e meia-noite de Recife (`app.fuso-horario`, usado pelo servidor para "incluído hoje") o runner já está no dia seguinte, e a janela esperada ficou um dia à frente. Não tem relação com o código da T125 |
| **Determinístico?** | Não: depende do horário da execução (falha só entre 00h e 03h UTC) |
| **Correção** | `dia()` passou a obter a data de hoje em `America/Recife` (`Intl.DateTimeFormat`) e somar os dias em UTC. Nenhum teste excluído nem enfraquecido |
| **Estado** | Corrigido em 01/12/2026; confirmação pelo CI do PR #64 |

### D-T127-01 · Com cobertura ligada, o primeiro teste de três arquivos estoura 30 s

| Campo | Valor |
|---|---|
| **Data e rodada** | 01/12/2026 · `npm test -- --coverage` no app, branch `feat/task126-telas-rf19-no-app` (`2496fcf`): 27 suítes, 333 testes, 3 falhas |
| **Task e requisito** | T127 (app), conferência do RQ-T127-07; os arquivos são da T121, T117 e T110 |
| **Teste** | `identificadores-visitas-e2e.test.tsx` ("as próximas expõem o cartão da visita…"), `app/__tests__/visitas.test.tsx` ("Próximas vem selecionada por padrão…") e `login.test.tsx` ("exige e-mail e senha antes de enviar") |
| **Mensagem** | `thrown: "Exceeded timeout of 30000 ms for a test."` (cada suíte levou de 109 a 117 s) |
| **Causa** | Do **ambiente de execução**, não do código nem das asserções: os três são o **primeiro teste do arquivo**, que paga a compilação inicial, e a instrumentação de cobertura a torna muito mais lenta com as suítes em paralelo. Prova indireta: sem cobertura, `npm test` passa 333 de 333 em 19 s; com cobertura e `--testTimeout=120000`, passa 333 de 333. Não foi medido o tempo de cada primeiro teste |
| **Determinístico?** | Não verificado em mais de uma rodada; depende da carga da máquina |
| **Correção** | Nenhuma no código. Para medir cobertura, usar `--testTimeout=120000`. O CI roda `npm test` sem cobertura e não é afetado. Nenhum teste foi alterado nem excluído |
| **Estado** | Aberto como observação; sem ação no código. Reavaliar se o CI passar a medir cobertura do app |


### D-T128-01 · A tela do pedido não deixa chegar ao erro de motivo: `rf19-erro-motivo` não pode ser capturado

| Campo | Valor |
|---|---|
| **Data e rodada** | 02/12/2026 · teste Jest `identificadores-solicitacoes-e2e.test.tsx`, primeira versão, que digitava "abc" e tocava em "Enviar pedido" |
| **Task e requisito** | T128, RQ-T128-07 (capturar o erro com o nome `rf19-erro-motivo`) |
| **Teste** | `Pedir reagendamento: o formulário e o erro de motivo curto` (removido e substituído, ver "Correção") |
| **Mensagem** | `Unable to find an element with testID: erro-motivo` (a tela mostrava o formulário sem erro) |
| **Causa (confirmada no código)** | Do **roteiro do plano**, não do código: em `FormularioReagendamento.tsx` o botão "Enviar pedido" fica desabilitado enquanto o motivo aparado tem menos de 5 caracteres (`desabilitado={enviando \|\| !motivoValido}`), então o toque com "abc" não faz nada, e `erro-motivo` só aparece quando o **servidor** devolve `MOTIVO_OBRIGATORIO` (impossível pela tela, que já impede o envio). A data no passado também é recusada **na tela** ("A data não pode ser anterior a hoje.", `erro-data-preferida`), assim que a data é completada |
| **Determinístico?** | Sim |
| **Correção** | Nenhuma no app (a regra de bloquear o envio é da T126 e está certa). O fluxo Maestro passou a: (1) digitar "abc" e conferir o botão **desabilitado**; (2) digitar uma data no passado e capturar o erro com o nome **`rf19-erro-data-preferida`**, em vez de `rf19-erro-motivo`. O erro de motivo curto do servidor (400 `MOTIVO_OBRIGATORIO`) é provado em `DemoSolicitacoesEndpointTest` e em `SolicitacaoMeEndpointTest`, e o campo `erro-motivo` segue coberto por `reagendar.test.tsx`. Desvio registrado no documento de testes |
| **Estado** | Fechado em 02/12/2026 com o desvio de nome da captura |

### D-T128-02 · Consultas globais do `DemoDataIntegrationTest` contavam o estudo novo

| Campo | Valor |
|---|---|
| **Data e rodada** | 02/12/2026 · `DemoDataIntegrationTest` + `DemoSolicitacoesTest` depois de criar `R__demo_26_solicitacoes.sql` |
| **Task e requisito** | T128, RQ-T128-05 |
| **Teste** | `demoCarregaCenarioConsistente`, `demoCarregaEstudoDeAcompanhamento` e `demoCarregaDesfechos` (3 falhas); a quarta, `DemoSolicitacoesTest.naoAlteraASprint3`, foi falha do teste novo |
| **Mensagem** | `["ADMINISTRADOR", "COORDENADOR", "PARTICIPANTE", "PARTICIPANTE", "PESQUISADOR"] to contain exactly [... 4 ...]`; `["AGENDADA:8", "AUSENTE:1", "CANCELADA:3", "REALIZADA:4"] to contain exactly ["AGENDADA:3", "AUSENTE:1", "CANCELADA:3", "REALIZADA:3"]`; `CAND-001:Triagem:REALIZADA` repetido; e `expected: 4 but was: 6` (estudos) |
| **Causa (confirmada nos valores)** | Defeito do **teste**, previsto no RQ-05: consultas sem filtro de estudo (`where email like 'demo.%'`, `where c.codigo <= 'CAND-003'`, `group by va.situacao`, contagem das visitas criadas pelo coordenador) passaram a incluir o estudo novo, que também tem `CAND-001`, `CAND-002`, `CAND-003`. Além disso, o plano esperava **3** estudos na Sprint 3 e o banco tem **5**: os dois do seed da V2 (`aaaaaaaa-…` e `bbbbbbbb-…`) também entram, o que fez o escopo do `BancoDemo` errar nas contagens por tabela |
| **Determinístico?** | Sim |
| **Correção** | Filtros por estudo nas quatro consultas; `BancoDemo.ESTUDOS_DA_SPRINT3` passou a ter os 5 estudos (seed + demo); os valores esperados **não mudaram**. Nenhum teste excluído nem enfraquecido |
| **Estado** | Fechado em 02/12/2026 |

### D-T128-03 · O banco migrado no perfil demo já carrega o script 26 (suposição errada do plano)

| Campo | Valor |
|---|---|
| **Data e rodada** | 02/12/2026 · `DemoSolicitacoesTest.naoAlteraASprint3`, primeira versão |
| **Task e requisito** | T128, RQ-T128-01 e 05 (o plano previa comparar o escopo antes e depois de **executar** o script) |
| **Mensagem** | A lista "antes" já tinha as visitas `d7300000-…2681` a `2686` |
| **Causa** | Do **teste**: `application-demo.properties` inclui `db/demo` nas migrations, então `BancoDemo.migrado()` já aplica o script 26 (é uma migration repetível). Não existe estado "antes" do script no mesmo banco |
| **Correção** | O teste compara o escopo da Sprint 3 antes e depois de **repetir** o script (idempotência) e confere que o banco inteiro tem exatamente o estudo, a conta e as 6 visitas a mais do que o escopo. Os números absolutos da Sprint 3 continuam protegidos pelo `DemoDataIntegrationTest`, que passou sem mudar nenhum valor esperado |
| **Estado** | Fechado em 02/12/2026 |

## 8. Sprint 4 e situação em 12/12/2026

Os identificadores `D-S4-01` e `D-S4-02` são os do [relatório de testes da Release 2](release2.md). Os itens da Sprint 4 que a rastreabilidade tinha numerado de `D-S4-01` a `D-S4-06` entram aqui como `D-S4-03` a `D-S4-08`, para não repetir identificador.

| ID | Origem | Defeito | Correção | Estado |
|---|---|---|---|---|
| D-S4-01 | Release 2, 10/12 · RF13 | Cenário E2E de desfecho preparava visita em dia já ocupado (`409 VISITA_DIA_DUPLICADO`) | Data da visita ausente e fuso do navegador de teste em `desfecho-visita.spec.ts` | Fechado em 12/12 |
| D-S4-02 | Release 2, 10/12 · CI | O workflow do Maestro passava o caminho do fluxo de forma errada | Chamada corrigida em `e2e-mobile.yml` | Fechado em 12/12 |
| D-S4-03 | T136, 07/12 | 7 falhas em `ContratoOpenApiSprint4Test`: operações 8 e 9 sem contrato e sem schemas | YAML, códigos, testes e tipos regenerados | Fechado (CI verde em `a7b5936`) |
| D-S4-04 | T137, 07/12 | Branch só com o endpoint: contrato marcava a operação como pendente e faltavam campos no detalhe do estudo | Campos, serviço, YAML, tipos, mocks e testes completados | Fechado (CI verde em `a7b5936`) |
| D-S4-05 | T138, 07/12 | Regras de fechamento só no atendimento, valores preenchidos pelo servidor e sem testes | Regras no `RetiradaService`, solicitante fixo e testes | Fechado (CI verde em `a7b5936`) |
| D-S4-06 | T141, 07/12 | Retirada concorrente com desfecho de visita respondia 500 | Bloqueio pessimista em `listarFuturasPorSituacao`; `PedidoRetiradaConcorrenciaTest` | Fechado (CI verde em `a7b5936`) |
| D-S4-07 | T151 | Critérios de inelegibilidade saíam vazios no relatório (proxy do Hibernate) | Leitura dos critérios antes das avaliações e `Hibernate.unproxy` | Fechado |
| D-S4-08 | T153 | Erro em rota CSV com `Accept: text/csv` não saía em JSON | `ApiExceptionHandler` fixa `application/json` | Fechado |

### Revisão dos itens das Sprints anteriores

| ID | Situação em 12/12/2026 |
|---|---|
| D-S3-09 | Fechado: o job do backend no PostgreSQL passou em `a7b5936` |
| D-S3-14 | Fechado: o job "Ambiente Docker" passou em `a7b5936` |
| D-S3-19 | Fechado: os jobs de Backend e E2E Web, que falhavam ao baixar o Maven, passaram em `a7b5936` |
| D-S3-06 | Parcial: os E2E de T79 e T86 existem; não há registro das conferências manuais da T84 |
| D-S3-10 | Sem nova ocorrência registrada; a causa não foi esclarecida |
| D-S3-11 | Sem decisão registrada do revisor sobre o `@PreUpdate` de `VisitaAgendada` |
| D-S3-03 | Histórico de processo (push direto na T96); não há como corrigir depois |

Este resumo vale sobre o da seção 1, que retrata 16/11/2026.
