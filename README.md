# ClinicalStudyPB

Sistema de Gestão de Estudos Clínicos desenvolvido na disciplina de **Engenharia de Software II (2026.2)**.

O ClinicalStudyPB gerencia de forma simplificada o ciclo de vida operacional de estudos clínicos: cadastro de protocolos, recrutamento, elegibilidade, inclusão de participantes, agendamento de visitas, acompanhamento e relatórios. O sistema **não** realiza diagnósticos nem decisões clínicas automatizadas e utiliza apenas **dados fictícios**.

> **Release 1 (Sprints 1 e 2, 13/10 a 09/11/2026):** autenticação, usuários, estudos, planejamento, estados do estudo e recrutamento completo (RF01 a RF11). O relatório da entrega está em [releases/release1/README.md](releases/release1/README.md); a situação das tasks da Sprint 1 está em [docs/sprint1/status-sprint1.md](docs/sprint1/status-sprint1.md).

## Sumário

1. [Apresentação e escopo](#1-apresentação-e-escopo)
2. [Arquitetura](#2-arquitetura)
3. [Funcionalidades desenvolvidas](#3-funcionalidades-desenvolvidas)
4. [Stack tecnológico](#4-stack-tecnológico)
5. [Instalação e execução](#5-instalação-e-execução)
6. [Testes e cobertura](#6-testes-e-cobertura)
7. [Documentação da API](#7-documentação-da-api)
8. [Releases](#8-releases)
9. [Estrutura do repositório](#9-estrutura-do-repositório)
10. [Documentos de referência](#10-documentos-de-referência)

## 1. Apresentação e escopo

### Perfis de usuários

| Perfil | Interface | Responsabilidades |
|---|---|---|
| **Administrador** | Web | Gerencia usuários, perfis de acesso, configurações e registros de auditoria. |
| **Pesquisador** | Web | Cadastra protocolos, define critérios de elegibilidade, acompanha participantes, consulta dados e gera relatórios. |
| **Coordenador do Estudo** | Web | Gerencia recrutamento, verifica elegibilidade, organiza visitas, acompanha pendências e monitora o andamento do estudo. |
| **Participante** | Mobile | Consulta visitas agendadas, acompanha sua participação, registra informações solicitadas e pode solicitar a retirada do estudo. |

### Módulos funcionais

| Módulo | Requisitos |
|---|---|
| A — Usuários e autenticação | RF01 – RF03 |
| B — Gestão de estudos | RF04 – RF07 |
| C — Recrutamento | RF08 – RF11 |
| D — Acompanhamento | RF12 – RF16 |
| E — Aplicativo do participante | RF17 – RF20 |
| F — Monitoramento | RF21 – RF22 |

A descrição completa de cada requisito está em [docs/sprint1/especificacao-projeto.md](docs/sprint1/especificacao-projeto.md).

### Equipe

| Integrante | Papel / foco na Sprint 1 |
|---|---|
| _I1 — a definir_ | Scrum Master, arquitetura e DevOps |
| _I2 — a definir_ | Product Owner, testes e documentação |
| _I3 — a definir_ | Backend: domínio, persistência e estudos |
| _I4 — a definir_ | Backend: usuários, segurança e autorização |
| _I5 — a definir_ | Frontend React: autenticação e integração |
| _I6 — a definir_ | Frontend React: estudos e protótipos web |
| _I7 — a definir_ | Mobile React Native, protótipos e testes |

## 2. Arquitetura

O sistema é um **monorepo** com três aplicações independentes que se comunicam por uma única **API HTTP REST**:

| Componente | Pasta | Responsabilidade |
|---|---|---|
| **Backend (API REST)** | `backend/ClinicalStudyPB` | Regras de negócio, persistência, autenticação e autorização por perfil. Expõe a API documentada em OpenAPI/Swagger UI. |
| **Aplicação web** | `web/ClinicalStudyPB` | SPA React usada pelos perfis **administrador**, **pesquisador** e **coordenador**. Consome a API via HTTP. |
| **Aplicativo mobile** | `mobile/ClinicalStudyPB` | App React Native + Expo usado pelo perfil **participante**. Consome a mesma API. |
| **Banco de dados** | — | PostgreSQL, acessado apenas pelo backend via Spring Data JPA e versionado via Flyway. |

Web e mobile **não** acessam o banco diretamente: toda leitura e escrita passa pela API, que aplica validações e controle de acesso.

### Organização do backend

Aplicação Spring Boot com pacote raiz `UEPB.ESWII.ClinicalStudyPB`, organizada em camadas:

| Pacote | Conteúdo | Situação |
|---|---|---|
| `config` | Configuração do OpenAPI 3 / Swagger UI (`OpenApiConfig`) e liberação de rotas de documentação | ✅ concluído (T10) |
| `domain.model` / `domain.enums` | Entidades JPA (`Usuario`, `Estudo`) e enumerações (`PerfilUsuario`, `StatusEstudo`) | ✅ concluído (T08) |
| `controller` / `service` / `repository` | Endpoints REST, regras de negócio e interfaces Spring Data JPA | ✅ concluído (T06) |
| `db/migration` | Migrations SQL versionadas do Flyway (`V1` a `V7`: tabelas e seed iniciais, normalização de e-mails, tabelas de recrutamento e histórico de estados do estudo) | ✅ concluído (T09, T38) |
| `db/demo` | Script repetível com os dados fictícios de demonstração, carregado só com o perfil `demo` | ✅ concluído (T63) |
| DTOs e validações | Objetos de entrada/saída da API com Bean Validation (`EstudoRequest`, `Usuario*Request`, `Login*Request`) | ✅ concluído (T15 / T27) |
| Segurança | Configuração do Spring Security (`SecurityConfig`), autenticação stateless por JWT (`TokenService`), endpoints `/api/auth/login` e `/api/auth/me` (`AuthController`) e senhas com BCrypt | ✅ concluído (T19 / T20 — Tasks 3060 / 3063) |
| Recrutamento (RF05 a RF11) | Critérios (inclusão/exclusão), visitas planejadas e ações, candidatos, avaliação de elegibilidade, consentimento simulado e inclusão de participantes, com migration `V4` e regras próprias; erros de regra respondem `409` com `{"erro", "codigo"}`. Ver [a documentação do domínio](<docs/sprint2/Implementação do modelo de domínio de recrutamento.md>) | ✅ backend concluído (telas ainda não) |
| Estado do estudo (RF07) | `POST /api/estudos/{estudoId}/transicoes` avança o estado um passo por vez (só o pesquisador), grava o histórico em `historico_status_estudo` e responde `409` com código quando a transição ou uma pré-condição é inválida; `GET /api/estudos/{id}/historico-status` lista as mudanças. Regra pura em `MaquinaEstadosEstudo`. Ver [diagrama](docs/diagramas/sequencia-avancar-estado.md) | ✅ concluído (T41 e T42) |
| Autorização por perfil | `@EnableMethodSecurity` + `@PreAuthorize` nos controllers, seguindo a matriz RBAC; acesso negado responde `403` com `{"erro": "Acesso negado para o seu perfil"}` | ✅ concluído (T24) |


Dependências principais: Spring Web MVC, Spring Data JPA, Flyway (`spring-boot-starter-flyway` + `flyway-database-postgresql`), Spring Security (OAuth2 Resource Server para JWT), Bean Validation, springdoc-openapi, driver PostgreSQL, H2 (escopo de testes), Lombok e JaCoCo (cobertura).

#### Permissões por perfil na API (T24 / RF03)

| Endpoint | Administrador | Pesquisador | Coordenador | Participante |
|---|:---:|:---:|:---:|:---:|
| `POST /api/auth/login` (público) | ✅ | ✅ | ✅ | ✅ |
| `GET /api/auth/me` | ✅ | ✅ | ✅ | ✅ |
| `/api/usuarios/**` (todas as operações) | ✅ | ❌ | ❌ | ❌ |
| `GET /api/estudos`, `GET /api/estudos/{id}` | ❌ | ✅ | ✅ | ❌ |
| `POST`, `PUT`, `DELETE /api/estudos/**` | ❌ | ✅ | ❌ | ❌ |
| `POST /api/estudos/{estudoId}/transicoes` (avançar o estado) | ❌ | ✅ | ❌ | ❌ |
| `GET /api/estudos/{id}/historico-status` | ❌ | ✅ | ✅ | ❌ |
| `GET` de critérios, visitas, candidatos, avaliações, consentimento e participantes | ❌ | ✅ | ✅ | ❌ |
| `POST`/`PUT`/`DELETE` de critérios e visitas/ações (só com o estudo em planejamento) | ❌ | ✅ | ❌ | ❌ |
| `POST`/`PUT` de candidatos, avaliações, consentimento e inclusão de participantes (só com o estudo em recrutamento) | ❌ | ❌ | ✅ | ❌ |

Sem token válido a API responde `401`; com token de um perfil sem permissão, `403`.

### Organização da web

Projeto criado com o template React + TypeScript do Vite, com React Compiler habilitado e ESLint. O layout base e a navegação com React Router (T13) estão em `src/components/layout`, `src/routes` e `src/pages` — detalhes em [docs/implementacao-web-layout-navegacao.md](docs/sprint1/implementacao-web-layout-navegacao.md).

| Pasta / arquivo | Conteúdo | Task |
|---|---|---|
| `src/services/api.ts` | Cliente Axios único, URL via `VITE_API_URL`, envio do token e tratamento de `401` | T14 |
| `src/services/recursos.ts` | Chamadas da API por recurso (autenticação, usuários, estudos) | T14 / T31 |
| `src/services/erros.ts` | Converte `{"erro": "..."}` da API em mensagem e campo do formulário | T31 |
| `src/contexts/` | `AuthContext`, `AuthProvider` e `useAuth` expõem o usuário logado (nome e perfil), o token e `login`/`logout`; por baixo, o `SessaoProvider` faz o login real, restaura a sessão salva e trata a expiração do token | T21 |
| `src/routes/RotaProtegida.tsx` | Guards `RequerAutenticacao` e `RequerPerfil` (perfis lidos de `navegacao.ts`) | T25 |
| `src/pages/usuarios/` | Listagem, cadastro, edição e exclusão de usuários (administrador) | T17 |
| `src/pages/estudos/` | Listagem (pesquisador e coordenador) e cadastro/edição/exclusão (pesquisador) | T29 / T31 |
| `src/pages/estudos/detalhe/` | Detalhe do estudo com abas (T39), indicador e avanço de estado (T43), critérios (T46), visitas e atividades (T49), candidatos e ficha do candidato com a avaliação de elegibilidade (T52 e T55). A ficha traz as seções de avaliação, consentimento (T58) e inclusão (T61); a aba Participantes lista os incluídos e o contador de vagas (T61) | T39 / T43 / T46 / T49 / T52 / T55 / T58 / T61 |
| `src/api/` | Tipos gerados do contrato (`schema.d.ts`), módulos de API tipados (critérios, visitas, candidatos, avaliações, consentimento, participantes, estado do estudo) e o conversor de erros por campo | T40 |
| `src/mocks/` | Mock Service Worker com respostas fictícias para todos os endpoints do contrato, ligado por `VITE_USE_MOCKS=true` | T40 |
| `e2e/` | Testes de ponta a ponta com Playwright: page objects, fixtures, dados únicos por execução e sessão guardada por perfil | T65 / T66 |
| `scripts/capturar-telas.mjs` | Gera as capturas de tela do README em `docs/imagens/` percorrendo a aplicação real | T70 |


### Organização do mobile

App Expo SDK 58 com **Expo Router**: cada arquivo em `src/app/` representa uma tela. O aplicativo oferece login, abas **Início**, **Estudos**, **Visitas** e **Perfil**, protegidas para o perfil **participante**. O token é armazenado com `expo-secure-store`; a API é acessada por `EXPO_PUBLIC_API_URL`. O app contempla os requisitos RF17 a RF20: consulta de estudos e visitas, confirmação de presença, pedidos de reagendamento e pedido de retirada voluntária.

### Diagramas da Release 2

Os diagramas Mermaid atualizados estão organizados em `docs/diagramas/`:

- [Arquitetura](docs/diagramas/arquitetura.md)
- [Casos de uso RF01–RF22 e matriz RBAC](docs/diagramas/casos-de-uso.md)
- [Modelo de domínio](docs/diagramas/dominio.md)
- [Sequência: agendamento, desfecho e resultado](docs/diagramas/sequencia-agendamento-desfecho-resultado.md)
- [Sequência: pedido de reagendamento do app ao atendimento web](docs/diagramas/sequencia-pedido-reagendamento.md)
- [Sequência: retirada voluntária](docs/diagramas/sequencia-retirada-voluntaria.md)



## 3. Funcionalidades desenvolvidas

A tabela resume a situação funcional dos requisitos. A validação automatizada e as limitações conhecidas da Release 2 estão detalhadas no [relatório de testes](docs/testes/release2.md).

| RF | Descrição | Interface | Status |
|---|---|---|---|
| RF01 | Cadastro e gerenciamento de usuários | Web | ✅ Concluído (Sprint 1) |
| RF02 | Autenticação e encerramento de sessão | Web/Mobile | ✅ Concluído (Sprint 1) |
| RF03 | Restrição de funcionalidades por perfil | Web/Mobile | ✅ Concluído (Sprint 1) |
| RF04 | Cadastro e gerenciamento de estudos | Web | ✅ Concluído (Sprint 1) |
| RF05 | Critérios de inclusão e exclusão | Web | ✅ Concluído (Sprint 2) |
| RF06 | Visitas previstas e atividades | Web | ✅ Concluído (Sprint 2) |
| RF07 | Estados do estudo | Web | ✅ Concluído (Sprint 2) |
| RF08 | Cadastro de candidatos | Web | ✅ Concluído (Sprint 2) |
| RF09 | Avaliação de elegibilidade | Web | ✅ Concluído (Sprint 2) |
| RF10 | Consentimento simulado | Web | ✅ Concluído (Sprint 2) |
| RF11 | Inclusão de participantes e limite de vagas | Web | ✅ Concluído (Sprint 2) |
| RF12 | Agendamento e reagendamento de visitas do participante (janela válida, data sugerida) e **Agenda** do estudo | Web | ✅ Concluído (Sprint 3; testes de backend na T78 e E2E na T79) |
| RF13 | Registro do desfecho da visita (realizada, ausente ou cancelada) | Web | ✅ Concluído (Sprint 3) |
| RF14 | Resultados fictícios das avaliações previstas (aba **Avaliações** da visita) | Web | ✅ Concluído (Sprint 3; T87 a T93) |
| RF15 | Histórico do participante (ficha com resumo e visitas) e fluxo de acompanhamento | Web | ✅ Concluído (Sprint 3; E2E do fluxo na T99) |
| RF16 | Retirada de participante do estudo (irreversível, com cancelamento em cascata das visitas futuras) | Web | ✅ Concluído (Sprint 3; T101 a T107) |
| RF17 | App do participante: login, vínculo da conta pelo coordenador e **Meus estudos** (lista e detalhe) | Mobile (e web para o vínculo) | 🟡 Sprint 3: código e testes prontos; falta rodar o E2E Maestro em emulador (T114) |
| RF18 | App do participante: **próximas visitas** e **histórico de comparecimento** (com resumo) | Mobile | 🟡 Sprint 3: código e testes prontos (backend T116 e T120, app T117 a T120); falta rodar o fluxo Maestro em emulador e salvar as capturas (T121) |
| RF19 | Confirmação de presença e pedidos de reagendamento de visita (app do participante + atendimento na aba **Solicitações**, presença na agenda e no histórico web) | Web/Mobile | ✅ Concluído (Sprint 4: app PBI-26 T122–T128; web, backend, testes e E2E Playwright PBI-27 T129–T135; apenas o fluxo Maestro em emulador segue pendente — [evidência](docs/sprint4/e2e-mobile-evidencia.md)) |
| RF20 | Retirada voluntária pelo app (o participante pede ciente dos efeitos; o coordenador efetiva pela aba **Solicitações** ou pela ficha, reaproveitando o diálogo do RF16) | Mobile/Web | ✅ Concluído (Sprint 4, PBI-28: backend T136–T138, app T139, web T140, testes T141, E2E Playwright e demonstração T142; apenas o fluxo Maestro em emulador segue pendente — [evidência](docs/sprint4/e2e-mobile-evidencia.md)) |
| RF21 | **Painel de indicadores** do estudo (aba **Resumo**) e **visão geral dos estudos** na página inicial | Web | ✅ Concluído (Sprint 4, PBI-29: definições e contrato T143, consultas T144, endpoints T145, telas T146–T147, testes T148, E2E Playwright e documentação T149) |
| RF22 | **Relatório de recrutamento e acompanhamento** por estudo e período opcional, em tela, em CSV e impresso | Web | ✅ Concluído (Sprint 4, PBI-30: conteúdo T150, consultas T151, CSV T152, endpoints T153, tela T154, testes T155, E2E Playwright, capturas e documentação T156; CI verde a confirmar na `develop`) |

| RF | Comportamento | Casos de erro e validação |
|---|---|---|
| RF01 | O administrador lista, cadastra, edita (nome, e-mail, perfil, situação e senha opcional) e exclui usuários em `/usuarios` | Campos obrigatórios, e-mail inválido, senha com menos de 8 caracteres e e-mail já cadastrado ("Já existe um usuário com esse e-mail", vindo da API; maiúsculas e minúsculas não diferenciam e-mails). Regras da API: o administrador não exclui, desativa nem rebaixa a própria conta, e o último administrador ativo não pode ser removido, desativado nem rebaixado |
| RF02 | Login com e-mail e senha na web (`/login`) e no app; a sessão é restaurada ao reabrir; "Sair" descarta o token | "Credenciais inválidas" (senha errada, e-mail inexistente ou conta inativa); token expirado leva de volta ao login. A web recusa o participante e o app recusa os demais perfis |
| RF03 | Menu e rotas conforme o perfil; a API aplica as mesmas regras | Rota sem permissão mostra "Acesso negado"; a API responde `403` |
| RF04 | O pesquisador cadastra, edita e exclui estudos em `/estudos` (é o responsável pelos estudos que cria; a API só aceita um usuário com perfil pesquisador como responsável); o coordenador só consulta | Título, objetivo e limite (≥ 1) obrigatórios; "A data final não pode ser anterior à data inicial" aparece no campo da data |
| RF05 | Na aba **Critérios** do estudo, o pesquisador cadastra critérios de inclusão (com peso e se são determinantes) e de exclusão; só em planejamento | Descrição de 5 a 500 caracteres; critério repetido (ignorando maiúsculas e espaços) → `CRITERIO_DUPLICADO`; fora do planejamento ou sem permissão a tela fica só para consulta |
| RF06 | Na aba **Visitas**, o pesquisador cadastra as visitas previstas (dia e tolerância) e as atividades de cada uma; só em planejamento | Dia repetido → `VISITA_DIA_DUPLICADO`; dia negativo e nomes vazios são recusados com a mensagem no campo |
| RF07 | No cabeçalho do estudo, o indicador mostra o estado atual e o pesquisador avança para o próximo (planejamento → recrutamento → execução → encerrado) | Sem critério de inclusão ou sem visita → `ESTUDO_SEM_CRITERIO_INCLUSAO` / `ESTUDO_SEM_VISITA_PREVISTA`; pular ou voltar estado → `TRANSICAO_ESTADO_INVALIDA`; o `PUT` do estudo não muda o estado (`ESTADO_ALTERADO_FORA_DA_TRANSICAO`) |
| RF08 | Na aba **Candidatos**, o coordenador cadastra candidatos com dados fictícios (código `CAND-001...` gerado pelo sistema), com lista paginada, filtro por situação e a ficha do candidato | Só com o estudo em recrutamento (`ESTUDO_FORA_DE_RECRUTAMENTO`); mesmo nome e data de nascimento no estudo → `CANDIDATO_DUPLICADO` |
| RF09 | Na ficha, o coordenador responde a todos os critérios; o sistema calcula elegível ou não elegível, a pontuação e os critérios reprovadores, e guarda o histórico de reavaliações | "Salvar avaliação" só com todas as respostas; critério de exclusão "se aplica" reprova; candidato já incluído não é reavaliado (`CANDIDATO_JA_INCLUIDO`) |
| RF10 | Na ficha, o coordenador lê o termo simulado (TCLE-SIMULADO), confirma e registra; depois só o comprovante (data, responsável e versão do termo) é exibido | Botão desabilitado até confirmar; segundo registro → `CONSENTIMENTO_DUPLICADO`; data futura recusada; fora do recrutamento ou para candidato incluído o formulário não aparece |
| RF11 | A seção **Inclusão** mostra as quatro pré-condições (estudo em recrutamento, elegível, consentido e vaga disponível) e inclui com confirmação; a aba **Participantes** lista os incluídos e o contador "X de N vagas" | Cada pré-condição pendente explica o motivo e mantém o botão desabilitado; o servidor ainda valida: `CANDIDATO_NAO_ELEGIVEL`, `CONSENTIMENTO_AUSENTE`, `VAGAS_ESGOTADAS` (inclusive sob requisições simultâneas, pelo bloqueio do estudo) |
| RF12 | Na aba **Participantes**, o coordenador abre o **Agendamento** do participante e vê todas as visitas previstas do estudo com a **janela válida** (dia previsto contado da inclusão, mais ou menos a tolerância) e a **data sugerida**; agenda com a data sugerida ou outra dentro da janela, e **reagenda** uma visita ainda agendada. A aba **Agenda** do estudo lista as visitas de todos os participantes por data, com filtros de período e de situação e paginação. O pesquisador abre as mesmas telas só para **consulta** (sem os botões Agendar e Reagendar) | Data **fora da janela** → 409 `DATA_FORA_DA_JANELA`, com a janela válida na mensagem e nada gravado; data **no passado** → 400 `DATA_NO_PASSADO`; visita já agendada → 409 `VISITA_JA_AGENDADA`; reagendar visita que já tem desfecho → 409 `VISITA_NAO_ESTA_AGENDADA`; estudo fora de recrutamento ou execução → 409 `ESTUDO_FORA_DE_RECRUTAMENTO_OU_EXECUCAO`; participante retirado → 409 `PARTICIPANTE_RETIRADO`; escrita só do coordenador (403 para os demais); leitura de coordenador e pesquisador (403 para administrador e participante); `de` maior que `ate`, situação inválida ou página fora dos limites na agenda → 400 `PARAMETRO_INVALIDO` |
| RF13 | Na tela de uma visita agendada, o coordenador registra um dos três desfechos finais: **REALIZADA**, **AUSENTE** ou **CANCELADA** (`POST /api/visitas-agendadas/{visitaAgendadaId}/desfecho`). Para visita realizada, pode informar data/hora real e observação; para ausência, observação opcional; para cancelamento, motivo obrigatório. Depois do registro, a visita não pode ser reagendada nem receber outro desfecho. | Tipo ausente ou inválido → `400`; data real futura → `400 DATA_REALIZACAO_FUTURA`; motivo de cancelamento vazio ou curto → `400 MOTIVO_OBRIGATORIO`; visita já finalizada → `409 TRANSICAO_VISITA_INVALIDA`; visita ainda não ocorrida (para realizada ou ausente) → `409 VISITA_AINDA_NAO_OCORREU`; estudo fora de recrutamento ou execução → `409 ESTUDO_FORA_DE_RECRUTAMENTO_OU_EXECUCAO`; escrita exclusiva do coordenador (403 para os demais perfis). |
| RF14 | Na tela de uma visita **realizada** (aberta pela aba **Agenda**, pelo agendamento ou pela ficha do participante), a aba **Avaliações** lista só as atividades da categoria avaliação clínica, em ordem de nome, com o contador "X de N avaliações registradas" e o selo **pendente** ou **registrado** em cada uma. O pesquisador informa valor (obrigatório, até 200 caracteres), unidade (até 30) e observação (até 500) e salva **uma atividade por vez** (resultado parcial); pode editar depois, e a tela mostra quem fez a última alteração e quando (`PUT /api/visitas-agendadas/{id}/resultados/{acaoId}`: `201` no primeiro registro, `200` na edição, sem trocar o autor do registro). O coordenador vê a mesma aba **somente leitura**, com o aviso "Somente o pesquisador registra resultados.". Os resultados são fictícios | Valor vazio ou só com espaços → "Informe o valor do resultado." no campo, **Salvar** desabilitado e nada gravado (no servidor, `400 VALOR_OBRIGATORIO`); tamanhos acima do limite → `400 VALIDACAO_CAMPOS`; visita agendada, ausente ou cancelada → formulário desabilitado com o aviso e `409 VISITA_NAO_REALIZADA`; atividade de outra categoria ou de outra visita → `409 ATIVIDADE_FORA_DA_CATEGORIA_AVALIACAO` / `ATIVIDADE_NAO_PERTENCE_A_VISITA`; estudo encerrado ou participante retirado → aba somente leitura com o aviso e `409 ESTUDO_ENCERRADO` / `PARTICIPANTE_RETIRADO`; coordenador, administrador e participante recebem `403` na escrita (administrador e participante também na leitura) |
| RF15 | Na ficha do participante (aba **Participantes**), o pesquisador e o coordenador veem o resumo (realizadas, ausentes, canceladas e pendentes) e todas as visitas previstas na ordem do dia previsto, com situação, datas, motivo e os resultados das avaliações; só o coordenador tem o atalho para o agendamento | Participante inexistente → 404 com o caminho de volta; estudo sem visitas previstas mostra a lista vazia e o resumo zerado; administrador e participante recebem `403` na API |
| RF16 | Na ficha do participante (aba **Participantes**), o coordenador clica em **Registrar retirada**, informa motivo (5 a 500 caracteres), solicitante (`Participante`, `Pesquisador` ou `Coordenação`) e data (até hoje), revisa na etapa de confirmação o aviso de irreversibilidade e a quantidade de visitas futuras afetadas e confirma (`POST /api/participacoes/{id}/retirada`). O participante passa para **RETIRADO** de forma irreversível, as visitas futuras agendadas são canceladas na mesma transação com o motivo `"retirada do estudo"`, visitas realizadas e vencidas ficam preservadas no histórico em modo somente leitura, os botões de escrita somem da ficha, do agendamento e da visita, a aba **Avaliações** exibe o aviso de participante retirado e a vaga continua ocupada | Motivo vazio ou com menos de 5 caracteres bloqueia a confirmação na tela e no servidor (`400`/`409 MOTIVO_OBRIGATORIO`); data futura → `DATA_RETIRADA_FUTURA`; segunda retirada → `PARTICIPANTE_JA_RETIRADO`; estudo encerrado → botão desabilitado na ficha e `409 ESTUDO_ENCERRADO`; novas tentativas de agendar, reagendar, registrar desfecho, salvar resultados ou vincular conta → `409 PARTICIPANTE_RETIRADO`; pesquisador, administrador e participante recebem `403` no registro (pesquisador pode consultar `GET .../retirada`) |
| RF17 | O participante entra no app com a conta que o coordenador vinculou a ele na ficha do participante (web), vê **Meus estudos** (título, status e data de inclusão de cada estudo, com atualização por arrastar) e abre o detalhe (objetivo, responsável, período, situação); "Sair" no Perfil encerra a sessão. **Só o perfil participante entra no app** (RF02 e RF03 no mobile) e ele só vê as próprias participações (`/api/me/**`; estudo de outro participante responde 404) | Credencial inválida; perfil administrador, pesquisador ou coordenador → "Este aplicativo é exclusivo para participantes. Use a aplicação web."; sem conexão; lista vazia ("Você ainda não está incluído em nenhum estudo."); estudo inexistente ou de outro ("Estudo não encontrado."); vínculo: conta de outro perfil, inativa, já vinculada ou participação que já tem conta → 409 com o código da regra. Capturas (`rf17-*`) entram em `docs/imagens/sprint3/` quando o E2E rodar em emulador |
| RF18 | Na aba **Visitas** do app, **Próximas** mostra as visitas agendadas de agora em diante, **da mais próxima para a mais distante**, com data e hora em português no fuso do aparelho, nome da visita, estudo e atividades previstas (só os nomes); tocar abre o detalhe da visita. **Histórico** mostra as realizadas, ausentes e canceladas, **da mais recente para a mais antiga**, com selo de texto, o motivo nas canceladas ("retirada do estudo"), paginação ("Carregar mais") e o **resumo de comparecimento** no topo ("comparecimento: 3 de 4 visitas"): realizadas sobre realizadas mais ausentes, **sem contar as canceladas**. O participante só vê os próprios dados (`/api/me/visitas/proximas` e `/api/me/visitas/historico`, sem id de participante); o retirado vê as próximas vazias e o histórico com as canceladas | Sem visitas ("Nenhuma visita agendada." e "Nenhuma visita no histórico ainda."); sem conexão ("Não foi possível conectar. Verifique sua conexão e tente de novo.", com a lista mantida e **Tentar de novo**); erro do servidor com texto genérico, nunca JSON cru; 401 volta ao login ("Sua sessão expirou. Entre novamente."); 403 leva ao login com o aviso do app exclusivo; parâmetro inválido (`pagina`, `tamanho` ou `estudoId`) → 400 `PARAMETRO_INVALIDO`; perfis que não são participante → 403. Capturas (`rf18-*`) entram em `docs/imagens/sprint3/` quando o fluxo Maestro rodar em emulador |
| RF19 | **App do participante:** na aba **Visitas**, o detalhe de uma visita **agendada** tem **Confirmar presença** e **Pedir reagendamento** (exibidos conforme `podeConfirmar` e `podePedirReagendamento`). A confirmação exibe **Presença confirmada** (data e hora); o pedido exige **motivo de 5 a 500 caracteres** e aceita **data preferida** opcional (`dd/mm/aaaa`, hoje ou depois), ficando visível em **Perfil > Meus pedidos** com situação (**Pendente**, **Atendido** ou **Recusado**) e resposta (`POST /api/me/visitas/{id}/confirmacao`, `POST /api/me/visitas/{id}/pedidos-reagendamento`, `GET /api/me/pedidos`). **Web (PBI-27):** a aba **Solicitações** do estudo exibe a contagem de pendentes no rótulo (`Solicitações (N)`), filtros por tipo e situação (padrão **Pendente**, na URL) e paginação (`GET /api/estudos/{id}/solicitacoes`, `GET /api/estudos/{id}/solicitacoes/pendentes`). O coordenador atende um reagendamento escolhendo nova data/hora na janela válida (`POST /api/solicitacoes/{id}/atendimento`, reagendando a visita e limpando a confirmação de presença na mesma transação; pré-preenche a data preferida quando está na janela) ou recusa em duas etapas com resposta obrigatória de 5 a 500 caracteres (`POST /api/solicitacoes/{id}/recusa`). A presença confirmada aparece como selo **Presença confirmada** na **Agenda** (com filtro **Somente confirmadas**), no detalhe da visita e na ficha/histórico do participante (que também lista os pedidos da visita). O pesquisador consulta tudo em modo somente leitura | **App:** visita com desfecho ou no passado (`VISITA_NAO_ESTA_AGENDADA`, `VISITA_JA_OCORREU`, 409); estudo fora de recrutamento/execução (409); participante retirado (409); presença já confirmada (`PRESENCA_JA_CONFIRMADA`, 409); pedido pendente na visita (`PEDIDO_REAGENDAMENTO_PENDENTE`, 409); motivo curto (`MOTIVO_OBRIGATORIO`, 400); data preferida no passado (`DATA_PREFERIDA_NO_PASSADO`, 400); visita de outra conta (404); perfis não participante (403). **Web:** pedido já respondido (`SOLICITACAO_JA_RESPONDIDA`, 409, inclusive sob concorrência via `PESSIMISTIC_WRITE`); tipo incompatível (`TIPO_DE_SOLICITACAO_INCOMPATIVEL`, 409); pedido de retirada não pode ser recusado (`RETIRADA_NAO_PODE_SER_RECUSADA`, 409); resposta vazia ou com menos de 5 caracteres após trim (`RESPOSTA_OBRIGATORIA`, 400); nova data fora da janela (`DATA_FORA_DA_JANELA`, 409, exibida no campo Data mantendo o pedido `PENDENTE`) ou no passado (`DATA_NO_PASSADO`, 400); filtros ou paginação inválidos (`PARAMETRO_INVALIDO`, 400); desfecho da visita ou encerramento do estudo recusam automaticamente reagendamentos pendentes; escrita exclusiva do coordenador (403 para demais perfis) e leitura de coordenador e pesquisador. Demonstração (`demo`): `demo.solicitante@clinicalstudy.test` e `demo.coordenador@clinicalstudy.test` (`senha-de-teste`) no estudo "Demo - Solicitações do participante". Capturas web em `docs/imagens/sprint4/rf19-*.png` (capturas mobile pendentes do emulador) |
| RF20 | **App do participante:** no detalhe do estudo, **Solicitar retirada** (exibido conforme `podeSolicitarRetirada`) abre a tela com os **efeitos da retirada**, a caixa de **ciência obrigatória** (sem ela o envio fica desabilitado), o **motivo opcional** (até 500 caracteres) e uma **confirmação em dois passos**. Depois do envio o detalhe mostra **Retirada solicitada em dd/mm/aaaa**, as ações do RF19 somem das visitas do estudo (aviso de retirada em análise) e, depois da efetivação, o estudo mostra **Retirado** (`POST /api/me/estudos/{estudoId}/pedido-retirada`, `GET /api/me/estudos/{estudoId}`, `GET /api/me/pedidos`). **Web:** o pedido aparece na aba **Solicitações** (tipo **Retirada**) e na ficha do participante (**Retirada solicitada pelo participante em dd/mm/aaaa**, com o motivo, para coordenador e pesquisador). O coordenador clica em **Registrar retirada**: o diálogo do RF16 abre com o motivo do pedido (ou "Retirada solicitada pelo participante pelo aplicativo" se ele for curto), solicitante **Participante** fixo, data de hoje e o aviso de quantas visitas serão canceladas e quantos reagendamentos pendentes serão recusados (`POST /api/solicitacoes/{id}/retirada`). Na mesma transação o pedido vira **Atendida**, a participação **RETIRADO**, as visitas futuras são canceladas e os reagendamentos pendentes recusados com "participante retirado"; a retirada direta do RF16 faz o mesmo fechamento. O pedido de retirada **não pode ser recusado**. O pesquisador só consulta | **App:** pedido duplicado (`PEDIDO_RETIRADA_PENDENTE`, 409); participação já retirada (`PARTICIPANTE_JA_RETIRADO`, 409); estudo encerrado (`ESTUDO_ENCERRADO`, 409); ciência ausente (`CIENCIA_OBRIGATORIA`, 400); motivo acima de 500 caracteres (`VALIDACAO_CAMPOS`, 400); estudo de outra conta ou inexistente (404); perfis não participante (403); com o pedido pendente, confirmar presença e pedir reagendamento dão `RETIRADA_PENDENTE` (409). **Web:** pedido já respondido (`SOLICITACAO_JA_RESPONDIDA`, 409, inclusive sob concorrência); tipo incompatível (`TIPO_DE_SOLICITACAO_INCOMPATIVEL`, 409); recusar uma retirada (`RETIRADA_NAO_PODE_SER_RECUSADA`, 409); motivo ausente (`MOTIVO_OBRIGATORIO`, 400) ou data futura (`DATA_RETIRADA_FUTURA`, 400); escrita exclusiva do coordenador (403 para os demais). Qualquer falha desfaz tudo (nada fica gravado pela metade). Demonstração (`demo`): no estudo "Demo - Solicitações do participante", `CAND-004` tem um pedido `PENDENTE` e `CAND-005` já está retirado com o pedido `ATENDIDA` (`R__demo_28_pedidos_retirada.sql`). Capturas web em `docs/imagens/sprint4/rf20-*.png` (capturas do app pendentes do emulador) |
| RF21 | **Painel do estudo (aba Resumo):** além dos dados cadastrais, indicadores em quatro grupos, todos calculados no mesmo instante ("Atualizado em …", botão **Atualizar**): **Recrutamento** (candidatos no total e em cada uma das seis situações, com o **funil** cadastrados → avaliados → elegíveis → com consentimento → incluídos), **Participantes** (ativos, retirados, vagas restantes e a barra "N de L vagas ocupadas"; a vaga do retirado continua ocupada), **Visitas** (realizadas, **pendentes** = agendadas de agora em diante, **atrasadas** = agendadas cujo horário já passou sem desfecho, **não agendadas** = visitas previstas que participantes ativos ainda não agendaram, ausentes e canceladas, com gráfico de barras e tabela equivalente) e **Pedidos e confirmações** (reagendamentos e retiradas pendentes e presenças confirmadas nos próximos 7 dias). Pendentes, atrasadas, não agendadas e confirmações contam só participantes ativos; realizadas, ausentes e canceladas contam o histórico de todos. **Cada número abre a lista já filtrada** (candidatos, participantes, agenda com `?atrasada=true/false` ou solicitações); para o pesquisador os candidatos aparecem sem link. **Página inicial:** pesquisador e coordenador veem a **visão geral dos estudos** (estado, incluídos/limite, visitas atrasadas, pedidos pendentes e "Requer atenção"/"Em dia"), do estudo com mais pendências para o com menos, e cada linha abre o painel (`GET /api/estudos/{id}/painel`, `GET /api/paineis/estudos`). Definições completas em [`docs/sprint4/indicadores-do-painel.md`](docs/sprint4/indicadores-do-painel.md) | Estudo sem candidatos nem participantes ("ainda não tem candidatos nem participantes", sem gráfico vazio); carregamento e erro com **Tentar de novo**; estudo inexistente (404 `RECURSO_NAO_ENCONTRADO`) ou id malformado (400 `PARAMETRO_INVALIDO`); `atrasada` com situação diferente de `AGENDADA` na agenda (400 `PARAMETRO_INVALIDO`); administrador e participante (403; o administrador não vê a visão geral). Demonstração (`demo`): "Demo - Solicitações do participante" mostra 5 candidatos incluídos, 4 ativos, 1 retirado, 3 de 8 vagas livres, 1 realizada, 5 pendentes, **1 atrasada**, 5 não agendadas, 1 cancelada, 2 reagendamentos e 1 retirada pendentes. Capturas em `docs/imagens/sprint4/rf21-*.png` |
| RF22 | **Relatório do estudo:** no painel (aba **Resumo**), o botão **Gerar relatório** abre `/estudos/{id}/relatorio` (pesquisador e coordenador), com **Identificação** (estudo, estado, responsável, período, **quem gerou e quando**), **Recrutamento** (funil cadastrados → avaliados → elegíveis → com consentimento → incluídos e os critérios que causaram inelegibilidade, por quantidade) e **Acompanhamento** (visitas por visita prevista com total, taxa de comparecimento, retiradas com o código do participante e pedidos por tipo e situação), todos em tabelas com legenda. O filtro **De/Até** é opcional e fica na URL (`?de=&ate=`); cada número usa a data do fato contado e, sem período, os números são os do painel. **Exportar recrutamento** e **Exportar acompanhamento** baixam CSV (UTF-8 com BOM, `;`, `\r\n`, aviso de dados fictícios, nome `relatorio-<tipo>-<8 primeiros caracteres do id>-<data>.csv`) com o período da tela; **Imprimir** abre a versão para impressão (menu, abas, filtros e botões somem, uma seção por página). O relatório nunca mostra o nome do participante, só o código (`GET /api/estudos/{id}/relatorio`, `GET /api/estudos/{id}/relatorio/recrutamento.csv`, `GET /api/estudos/{id}/relatorio/acompanhamento.csv`). Definições em [`docs/sprint4/conteudo-do-relatorio.md`](docs/sprint4/conteudo-do-relatorio.md) | Período invertido (400 `PARAMETRO_INVALIDO`, e a tela avisa sem chamar a API); data malformada ou id que não é UUID (400); estudo inexistente (404 `RECURSO_NAO_ENCONTRADO`); administrador e participante (403, antes do 404); sem token (401); falha ao gerar (mensagem com **Tentar de novo**); período sem dados (mensagem própria); falha no CSV (mensagem na tela, erro sempre em JSON). Demonstração (`demo`): "Demo - Solicitações do participante" mostra funil 5/5/5/5/5, 1 realizada, 1 cancelada, 5 pendentes, 1 atrasada, 5 não agendadas, taxa de 100%, a retirada de `CAND-005` e 2 reagendamentos e 1 retirada pendentes, os mesmos números do painel. Capturas em `docs/imagens/sprint4/rf22-*.png` |

Todas as telas dos perfis web só mostram o que o perfil pode fazer, e a API responde `403` quando o perfil não tem permissão.

### Capturas de tela

As imagens da Release 1 estão em `docs/imagens/` e foram geradas por `web/ClinicalStudyPB/scripts/capturar-telas.mjs`, percorrendo a aplicação real com os usuários fictícios de demonstração. Para refazê-las: suba o backend com o perfil `demo`, rode `npm run dev` e execute `node scripts/capturar-telas.mjs` em `web/ClinicalStudyPB`.

| Tela | Sucesso | Erro |
|---|---|---|
| Login (RF02) | ![Login](docs/imagens/01-login.png) | ![Login com erro](docs/imagens/02-login-erro.png) |
| Usuários (RF01) | ![Usuários](docs/imagens/03-usuarios.png) | ![Acesso negado](docs/imagens/18-acesso-negado.png) |
| Estudos (RF04) | ![Estudos](docs/imagens/04-estudos.png) | |
| Detalhe do estudo e estado (RF07) | ![Resumo do estudo](docs/imagens/05-estudo-resumo.png) | |
| Critérios (RF05) | ![Critérios](docs/imagens/06-criterios.png) | |
| Visitas e atividades (RF06) | ![Visitas](docs/imagens/07-visitas.png) | |
| Candidatos (RF08) | ![Candidatos](docs/imagens/08-candidatos.png) | |
| Avaliação de elegibilidade (RF09) | ![Ficha antes da avaliação](docs/imagens/09-ficha-avaliacao.png) | ![Avaliação aprovada](docs/imagens/10-avaliacao-aprovada.png) |
| Consentimento (RF10) | ![Termo](docs/imagens/11-consentimento-termo.png) | ![Comprovante](docs/imagens/12-consentimento-comprovante.png) |
| Inclusão (RF11) | ![Pré-condições](docs/imagens/13-inclusao-precondicoes.png) | ![Vagas esgotadas](docs/imagens/17-inclusao-vagas-esgotadas.png) |
| Confirmação e resultado da inclusão | ![Confirmação](docs/imagens/14-inclusao-confirmacao.png) | ![Inclusão concluída](docs/imagens/15-inclusao-concluida.png) |
| Participantes (RF11) | ![Participantes](docs/imagens/16-participantes.png) | |
| Agendamento de visitas (RF12) | ![Visita agendada com a data sugerida](docs/imagens/sprint3/rf12-agendamento-sucesso.png) | ![Data fora da janela válida](docs/imagens/sprint3/rf12-agendamento-erro-janela.png) |
| Agenda do estudo (RF12) | ![Agenda do estudo](docs/imagens/sprint3/rf12-agenda.png) | |
| Histórico do participante (RF15) | ![Histórico](docs/imagens/sprint3/rf15-historico.png) | ![Resumo do histórico](docs/imagens/sprint3/rf15-historico-resumo.png) |
| Fluxo de acompanhamento (RF12 a RF15) | ![Visita agendada](docs/imagens/sprint3/fluxo-acompanhamento-01-visita-agendada.png) | ![Visita realizada](docs/imagens/sprint3/fluxo-acompanhamento-02-visita-realizada.png) |
| Resultado e leitura (RF14) | ![Resultado registrado pelo pesquisador](docs/imagens/sprint3/fluxo-acompanhamento-03-resultado-registrado.png) | ![Avaliação somente leitura para o coordenador](docs/imagens/sprint3/fluxo-acompanhamento-05-avaliacao-somente-leitura.png) |
| Resultados das avaliações — registro e valor vazio (RF14) | ![Resultado registrado: selo e contador 1 de 2](docs/imagens/sprint3/rf14-resultado-registrado.png) | ![Erro de valor obrigatório](docs/imagens/sprint3/rf14-resultado-erro-valor.png) |
| Resultados das avaliações — edição e leitura do coordenador (RF14) | ![Resultado editado](docs/imagens/sprint3/rf14-resultado-editado.png) | ![Resultados somente leitura para o coordenador](docs/imagens/sprint3/rf14-resultado-leitura-coordenador.png) |
| Retirada de participante — confirmação e erro (RF16) | ![Confirmação da retirada](docs/imagens/sprint3/rf16-retirada-confirmacao.png) | ![Erro de motivo obrigatório](docs/imagens/sprint3/rf16-retirada-erro-motivo.png) |
| Histórico após a retirada (RF16) | ![Histórico do participante retirado](docs/imagens/sprint3/rf16-retirada-historico.png) | |
| Solicitações do estudo e erro de janela (RF19) | ![Aba Solicitações com pedidos pendentes](docs/imagens/sprint4/rf19-solicitacoes.png) | ![Erro de data fora da janela no atendimento](docs/imagens/sprint4/rf19-erro-janela.png) |
| Atendimento e recusa de reagendamento (RF19) | ![Pedido atendido com visita reagendada](docs/imagens/sprint4/rf19-atendimento.png) | ![Recusa com resposta registrada na lista](docs/imagens/sprint4/rf19-recusa.png) |
| Pedido de retirada e efetivação (RF20) | ![Aba Solicitações com o pedido de retirada pendente](docs/imagens/sprint4/rf20-solicitacao-web.png) | ![Participante retirado depois da efetivação](docs/imagens/sprint4/rf20-efetivada.png) |
| Painel do estudo e visitas atrasadas (RF21) | ![Painel de indicadores do estudo na aba Resumo](docs/imagens/sprint4/rf21-painel.png) | ![Agenda filtrada pelas visitas atrasadas](docs/imagens/sprint4/rf21-atrasadas.png) |
| Visão geral e estudo sem dados (RF21) | ![Visão geral dos estudos na página inicial](docs/imagens/sprint4/rf21-visao-geral.png) | ![Painel de um estudo ainda sem dados](docs/imagens/sprint4/rf21-estudo-vazio.png) |
| Relatório em tela e erro de período (RF22) | ![Relatório do estudo com identificação, funil e visitas](docs/imagens/sprint4/rf22-relatorio.png) | ![Mensagem de período invertido, sem chamar a API](docs/imagens/sprint4/rf22-erro-periodo.png) |
| Versão para impressão e CSV aberto no Excel (RF22) | ![Relatório na versão para impressão](docs/imagens/sprint4/rf22-impressao.png) | ![CSV de acompanhamento aberto no Excel](docs/imagens/sprint4/rf22-csv.png) |

## 4. Stack tecnológico

A equipe adotou a **Stack A**:

| Camada | Tecnologia | Versão |
|---|---|---|
| Backend | Java | 21 |
| Backend | Spring Boot (Web MVC, Data JPA, Flyway, Security, Validation) | 4.1.1 |
| Backend | Maven (via Maven Wrapper `mvnw`) | 3.10.0 |
| Backend | Lombok | gerenciada pelo Spring Boot |
| Documentação da API | springdoc-openapi (Swagger UI) | 3.1.1 |
| Banco de dados | PostgreSQL (driver JDBC; servidor 16 no Docker Compose e no CI) | 16 |
| Migrations | Flyway (`flyway-core` + `flyway-database-postgresql`) | 12.4.0 |
| Web | React | 19.3 |
| Web | TypeScript | 6.0 |
| Web | Vite (com React Compiler) | 8.3 |
| Web | ESLint | 10 |
| Web | React Router | 7.18 |
| Web | Axios | 1.20 |
| Mobile | Expo SDK | 58 |
| Mobile | React Native | 0.88 |
| Mobile | Expo Router + expo-secure-store | 58 |
| Testes | JUnit 5 + Spring Boot Test + MockMvc + Mockito + H2 (backend); Vitest + Testing Library + MSW (web); Playwright (E2E) | — |
| Cobertura | JaCoCo | 0.8.14 |
| CI | GitHub Actions (`.github/workflows/ci.yml`) | — |
| Gestão ágil | Azure DevOps (Azure Boards) | — |
| Prototipação | Figma | — |

> Versões extraídas de `backend/ClinicalStudyPB/pom.xml`, `web/ClinicalStudyPB/package.json` e `mobile/ClinicalStudyPB/package.json`.

## 5. Instalação e execução

### Pré-requisitos

- [Git](https://git-scm.com/)
- JDK 21 — backend (o Maven é baixado automaticamente pelo `mvnw`)
- [Node.js](https://nodejs.org/) 20.19+ ou 22.12+ e npm — web (exigência do Vite 8) e mobile
- [PostgreSQL](https://www.postgresql.org/) — banco de dados
- [Expo Go](https://expo.dev/go) em um dispositivo físico **ou** um emulador Android/iOS — mobile

### Clonar o repositório

```bash
git clone https://github.com/jpauloaraujo/ClinicalStudyPB.git
cd ClinicalStudyPB
```

### Ambiente completo com Docker Compose (T67)

É o jeito mais rápido de ver o sistema funcionando: só exige o [Docker](https://docs.docker.com/get-docker/) (no Windows, Docker Desktop). Sobe PostgreSQL, backend e web, sem mocks e sem instalar JDK, Node ou PostgreSQL:

```bash
docker compose up --build -d --wait   # primeira vez: alguns minutos (baixa dependências do Maven e do npm)
python3 scripts/verificar-ambiente.py # opcional: percorre o planejamento e a regressão RF01–RF04 pela API
```

| Serviço | Endereço | Observação |
|---|---|---|
| Web | http://localhost:5173 | build de produção servido por nginx |
| API | http://localhost:8081 | Swagger UI em http://localhost:8081/swagger-ui.html |
| PostgreSQL | `localhost:5433` | porta 5433 no host para não conflitar com um PostgreSQL local |

O backend sobe com o perfil `demo`: migrations comuns + dados fictícios consolidados da Release 2 (T157). Entre com qualquer conta do seed `V2` ou do perfil demo (senha `senha-de-teste`, ver "Credenciais fictícias para demonstração"). Os dados ficam no volume `dados-postgres`; `docker compose down` para os containers e `docker compose down -v` apaga também o banco. Depois de mudar o código, rode `docker compose up --build -d` de novo.

Os valores padrão são fictícios. Para mudar portas, segredo JWT, perfil (`prod` = só migrations) ou origens do CORS, copie `.env.example` para `.env` (ignorado pelo Git). O app mobile continua fora do Docker: rode-o como em "Aplicativo mobile", com `EXPO_PUBLIC_API_URL=http://<IP-da-máquina>:8081`.

### Banco de dados e Migrations (Flyway — T09)

1. Crie um banco de dados local no PostgreSQL chamado `clinicalstudypb`:
   ```sql
   CREATE DATABASE clinicalstudypb;
   ```
2. A aplicação utiliza valores padrão locais (`jdbc:postgresql://localhost:5432/clinicalstudypb`, usuário `postgres`, senha `postgres`), que podem ser sobrescritos por variáveis de ambiente (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`) ou copiando `src/main/resources/application-dev.properties.example` para `src/main/resources/application-dev.properties` (ignorado pelo Git).
3. Ao iniciar o backend, o **Flyway** executa automaticamente as migrations em `src/main/resources/db/migration/`:
   - `V1__create_initial_tables.sql`: cria as tabelas `usuarios` e `estudos`, chaves estrangeiras, constraints de domínio e índices.
   - `V2__seed_initial_data.sql`: popula os 4 usuários fictícios de demonstração (um por perfil) e 2 estudos clínicos fictícios.
   - `V3__normalizar_emails.sql`: normaliza os e-mails para minúsculas.
   - `V4__create_recruitment_tables.sql`: cria as tabelas de critérios, visitas, atividades, candidatos, avaliações, consentimentos e participações (T38).
   - `V5__create_study_status_history.sql`: cria o histórico de estados do estudo (T41/T42).
   - Migrations `V6_*`: acrescentam visitas agendadas, resultados das avaliações e retirada de participantes (Sprint 3).
   - `V7_26_1__participant_requests.sql`: acrescenta a confirmação de presença e a tabela de solicitações do participante, incluindo pedidos de reagendamento e retirada voluntária (Sprint 4).
   - `V7_30_1__candidate_registration_date.sql`: acrescenta e preenche a data de cadastro dos candidatos (Sprint 4).
   - Com `SPRING_PROFILES_ACTIVE=demo`, o Flyway também executa `db/demo` (dados fictícios de demonstração, T63).

### Backend

```bash
cd backend/ClinicalStudyPB
./mvnw spring-boot:run
```

No Windows (PowerShell/CMD), use `mvnw.cmd spring-boot:run`. A API sobe por padrão na porta **`8081`** (`http://localhost:8081`), configurável via `SERVER_PORT`.

#### Variáveis de ambiente do backend

| Variável | Descrição | Padrão | Obrigatória? |
|---|---|---|---|
| `DB_URL` | JDBC URL do PostgreSQL | `jdbc:postgresql://localhost:5432/clinicalstudypb` | Não (local) |
| `DB_USERNAME` | Usuário do banco | `postgres` | Não (local) |
| `DB_PASSWORD` | Senha do banco | `postgres` | Não (local) |
| `SERVER_PORT` | Porta HTTP da API | `8081` | Não |
| `JWT_SECRET` | Chave secreta HS256 (mínimo de 256 bits / 32 caracteres) | — | **Sim** (ou via `application-dev.properties`) |
| `JWT_ISSUER` | Identificador do emissor do token | `clinicalstudypb` | Não |
| `JWT_EXPIRATION_MINUTES` | Tempo de validade do token em minutos | `30` | Não |
| `CORS_ALLOWED_ORIGINS` | Origens do navegador liberadas no CORS, separadas por vírgula (T67) | `http://localhost:5173,http://localhost:8082` | Não |

Para desenvolvimento local, copie `src/main/resources/application-dev.properties.example` para `src/main/resources/application-dev.properties` (ignorado pelo Git) para definir `jwt.secret` sem depender de variáveis do sistema operacional.

#### Autenticação, chamada de login e uso do token (Tasks 3060 / 3063)

1. **Obtenção do token (Login):**
   Envie uma requisição HTTP `POST` para `/api/auth/login` com as credenciais do usuário:
   ```json
   POST /api/auth/login
   Content-Type: application/json

   {
     "email": "admin@clinicalstudy.test",
     "senha": "senha-de-teste"
   }
   ```
   Em caso de sucesso, a API responde com status `200 OK`:
   ```json
   {
     "token": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...",
     "tipo": "Bearer"
   }
   ```
   Credenciais inválidas (e-mail inexistente, senha incorreta ou usuário inativo) retornam `401 Unauthorized` com a mensagem genérica `{"erro": "Credenciais inválidas"}`.

2. **Consumo de endpoints protegidos:**
   Envie o token JWT recebido no cabeçalho `Authorization` com o esquema `Bearer`:
   ```http
   GET /api/usuarios HTTP/1.1
   Host: localhost:8081
   Authorization: Bearer <token_recebido>
   ```

3. **Prazo de expiração e logout:**
   - O token emitido tem validade de **30 minutos** (configurável via `JWT_EXPIRATION_MINUTES`).
   - Nesta implementação mínima stateless, o logout é executado no lado do cliente (web/mobile) ao descartar o token armazenado.
   - O token permanece criptograficamente válido no servidor até o término de seu período de validade (`exp`). Usuários desativados têm novas tentativas de login imediatamente rejeitadas no endpoint `/api/auth/login`.
   - **Risco aceito:** desativar uma conta ou mudar o perfil dela **não** derruba o token já emitido; o acesso antigo continua até o token vencer (no máximo 30 minutos). Revogar na hora exigiria consultar o banco a cada requisição ou manter uma lista de tokens revogados, o que está fora do escopo da Sprint 1. Se o prazo for um problema, reduza `JWT_EXPIRATION_MINUTES`.
   - A web e o app só descartam o token salvo quando a API o rejeita (`401`, `403` ou `404`). Se o backend estiver fora do ar ao abrir, o token é mantido e a restauração é tentada de novo na próxima abertura.

4. **Regras de negócio da API que valem para qualquer cliente:**
   - **E-mail:** é gravado e consultado em minúsculas (`A@x.com` e `a@x.com` são a mesma conta; o login aceita qualquer caixa). A migration `V3` converte os e-mails já existentes. Um cadastro simultâneo com o mesmo e-mail também responde `400` com "Já existe um usuário com esse e-mail".
   - **Contas de administrador:** o administrador logado não pode excluir, desativar nem alterar o perfil da própria conta, e o sistema sempre mantém ao menos um administrador ativo (`400`).
   - **Responsável do estudo:** deve ser um usuário com perfil `PESQUISADOR`; outro perfil responde `400` ("O responsável pelo estudo deve ter o perfil de pesquisador").
   - **Estudos sem dono:** o RF04 não exige dono, então **qualquer pesquisador pode editar e excluir qualquer estudo**, inclusive os de outro pesquisador. Decisão de produto a validar com a equipe (ver [docs/sprint1/status-sprint1.md](docs/sprint1/status-sprint1.md), seção 4).
   - **Erros no mesmo formato:** JSON malformado, valor de enum inválido (perfil, status) e UUID inválido na URL respondem `400` com `{"erro": "..."}`, como as demais validações, com mensagens em português também nos estudos.

### Aplicação web

```bash
cd web/ClinicalStudyPB
npm install
npm run dev
```

A aplicação fica disponível em `http://localhost:5173`. Outros scripts:

| Comando | Ação |
|---|---|
| `npm run build` | Verifica os tipos (`tsc -b`) e gera o build de produção em `dist/` |
| `npm run preview` | Serve localmente o build de produção |
| `npm run lint` | Executa o ESLint |

A URL da API vem de `VITE_API_URL` (padrão `http://localhost:8081`). Para mudar, copie `.env.example` para `.env.local` (ignorado pelo Git). O backend libera CORS para `http://localhost:5173`.

#### Contrato da API, tipos e mocks (T37 e T40)

O contrato dos endpoints da Sprint 2 está em [docs/api/openapi-sprint2.yaml](docs/api/openapi-sprint2.yaml) (24 operações, com exemplos fictícios, erros 400/401/403/404/409 e os perfis de cada operação). Qualquer divergência encontrada durante a Sprint é corrigida **nesse arquivo, no mesmo Pull Request do código**; o teste `ContratoOpenApiTest` do backend falha se o contrato e o Swagger real (`/v3/api-docs`) não coincidirem.

| Comando (em `web/ClinicalStudyPB`) | Ação |
|---|---|
| `npm run api:tipos` | Gera `src/api/schema.d.ts` a partir do contrato (usa `openapi-typescript` 7.13.0 pela rede; o arquivo gerado fica versionado) |
| `npm run dev:mock` | Sobe a web com o Mock Service Worker ligado: dados fictícios, **sem backend** |
| `npm test` | Testes de componente (Vitest + Testing Library), inclusive os que rodam as telas sobre o mock |

Com `VITE_USE_MOCKS=true` (veja `.env.example`; o modo `dev:mock` já liga) a web responde a todas as chamadas do contrato com dados fictícios em memória, que reproduzem as regras principais da API (estado exigido, duplicidade, validação, permissões) e o mesmo formato de erro. No mock, entre com um e-mail que comece com `admin`, `pesquisador` ou `coordenador` e qualquer senha; há dois estudos de exemplo (um em planejamento e outro em recrutamento, com candidatos). Com a variável desligada (padrão), as mesmas chamadas vão para o backend real, sem mudar nenhuma tela.


> **Erro `Failed to resolve import "axios"`:** após um `git pull` que altere o `package.json`, rode `npm install` de novo em `web/ClinicalStudyPB` — o cliente HTTP (`src/services/api.ts` e `src/services/erros.ts`) depende do `axios`, adicionado depois da estrutura inicial. Se o erro continuar com o servidor já rodando, reinicie-o com `npm run dev -- --force` para o Vite descartar o cache de dependências.

### Aplicativo mobile

```bash
cd mobile/ClinicalStudyPB
npm install
npm start
```

O Metro sobe na porta **8082**, porque a 8081 é do backend. Leia o QR code com o **Expo Go** no celular ou pressione `a` (emulador Android) ou `w` (navegador). Entre com `participante@clinicalstudy.test` / `senha-de-teste`; os outros perfis são recusados no app.

A URL da API vem de `EXPO_PUBLIC_API_URL` (copie `.env.example` para `.env.local`):

| Onde o app roda | Valor de `EXPO_PUBLIC_API_URL` |
|---|---|
| Navegador (`npm run web`) ou simulador iOS | `http://localhost:8081` (padrão) |
| Emulador Android | `http://10.0.2.2:8081` |
| Celular físico (mesma rede Wi-Fi) | `http://<IP-da-máquina>:8081` |

Outros scripts: `npm run lint` (ESLint) e `npm run typecheck` (TypeScript).

### Credenciais de demonstração (Seed Flyway `V2`)

Os seguintes usuários fictícios são criados automaticamente pela migration `V2__seed_initial_data.sql`:

| Perfil | E-mail | Senha | UUID |
|---|---|---|---|
| **ADMINISTRADOR** | `admin@clinicalstudy.test` | `senha-de-teste` | `11111111-1111-4111-8111-111111111111` |
| **PESQUISADOR** | `pesquisador@clinicalstudy.test` | `senha-de-teste` | `22222222-2222-4222-8222-222222222222` |
| **COORDENADOR** | `coordenador@clinicalstudy.test` | `senha-de-teste` | `33333333-3333-4333-8333-333333333333` |
| **PARTICIPANTE** | `participante@clinicalstudy.test` | `senha-de-teste` | `44444444-4444-4444-8444-444444444444` |

## 6. Testes e cobertura

Meta mínima: **80% de cobertura de linhas do código de negócio do backend**, além de testes de componentes web e mobile e ao menos um fluxo E2E em cada interface. Os testes devem ser executados automaticamente a cada pull request.


### Resumo dos testes da Release 2

Última execução registrada em **10/12/2026**, na branch `develop`, commit `0e26a8dac6fc3d418795df98c318a0541187f045`. O relatório completo, com rastreabilidade RF01–RF22, comandos de reprodução e problemas conhecidos, está em [docs/testes/release2.md](docs/testes/release2.md).

| Suíte | Resultado | Observação |
|---|---:|---|
| Backend — H2 | 1.700 aprovados | Suíte completa |
| Backend — PostgreSQL 16 | 1.700 aprovados | Mesma suíte em outro banco; não somar como casos únicos |
| Web — Vitest | 467 aprovados | Testes de componentes |
| Mobile — Jest | 397 aprovados | Testes de componentes |
| E2E Web — Playwright | 53 aprovados, 1 falhou | Falha no cenário de desfecho ao preparar visita em dia já ocupado |
| E2E Mobile — Maestro | Não executado com sucesso | Workflow falhou ao resolver o caminho do fluxo |

**Total de casos únicos contabilizados:** 2.618, sendo 2.617 aprovados e 1 reprovado. A execução mobile Maestro não entra nessa contagem porque o fluxo não chegou a ser executado.

| Indicador | Resultado | Meta / situação |
|---|---:|---|
| Cobertura de linhas do código de negócio (backend) | **99,6%** (1.889/1.896) | Meta mínima: 80% |
| E2E Web | 53/54 aprovados | 1 falha a corrigir ou justificar |
| E2E Mobile | Execução sem resultado válido | Corrigir workflow e repetir |

A CI de 10/12 aprovou os jobs de backend, PostgreSQL, web, mobile e ambiente Docker. O job E2E legado falhou; o fluxo Maestro também não foi aprovado. Portanto, a regressão completa da Release 2 **não deve ser descrita como integralmente aprovada**.

- [CI — E2E legado](https://github.com/jpauloaraujo/ClinicalStudyPB/actions/runs/48602196284)
- [E2E Mobile — Maestro](https://github.com/jpauloaraujo/ClinicalStudyPB/actions/runs/48602195299)

As capturas da Sprint 3 (`docs/imagens/sprint3/`) vêm dos E2E `e2e/tests/fluxo-acompanhamento.spec.ts` (T99, fluxo de acompanhamento com dois perfis) e `e2e/tests/retirada.spec.ts` (T107, retirada de participante — confirmação com visitas afetadas, histórico após cancelamento em cascata e erro de motivo vazio). Para refazê-las: `npm run test:e2e -- fluxo-acompanhamento retirada` em `web/ClinicalStudyPB` (as imagens saem em `test-results/capturas/`).

### Rastreabilidade de erros

Todo erro, defeito ou não conformidade das Sprints 1 a 3 tem um identificador, a causa, a resolução e o que funciona e o que não funciona depois de cada alteração. O histórico completo está na [rastreabilidade de erros e alterações](docs/rastreabilidade/rastreabilidade-erros-e-alteracoes.md) e a lista oficial, no [registro de defeitos](docs/testes/registro-de-defeitos.md). Situação em 16/11/2026:

| Sprint | Itens registrados | Fechados | Em verificação ou abertos |
|---|---|---|---|
| Sprint 1 | 1 defeito + 4 dívidas técnicas | 3 | 2 dívidas (DT-S1-02, DT-S1-03) |
| Sprint 2 | 9 | 9 | 0 |
| Sprint 3 | 19 | 13 | 6 (D-S3-03, 06, 09, 10, 11 e 14) |

| ID | O que está em aberto ou em verificação | Estado |
|---|---|---|
| D-S3-03 | T96 entrou na `develop` por push direto, sem Pull Request; falta o review do commit | Aberto |
| D-S3-06 | T84 (RQ-T84-07 a 10), T86, T78 e T79 por fazer | Aberto (parcial) |
| D-S3-09 | Consulta da agenda no PostgreSQL (T76): corrigida e mesclada; falta confirmar o job do CI | Em verificação |
| D-S3-10 | `DemoDataIntegrationTest` falhou numa rodada local e não se reproduziu; causa não esclarecida | Em verificação |
| D-S3-11 | O `@PreUpdate` de `VisitaAgendada` foi removido na T76; o revisor decide | Em verificação |
| D-S3-14 | Docker: o Maven Central respondeu 429 no CI; retry mesclado, falta um job verde | Em verificação |

### Backend

Testes com JUnit 5, Spring Boot Test, MockMvc, Mockito e banco H2 em memória no modo de compatibilidade PostgreSQL (executando as mesmas migrations do Flyway e validando o schema JPA):

```bash
cd backend/ClinicalStudyPB
./mvnw test
```

No Windows (PowerShell): `mvnw.cmd test`. Os testes locais usam H2; a CI roda os mesmos testes também contra PostgreSQL real (job "Backend (testes no PostgreSQL)", abaixo). O relatório de cobertura do JaCoCo é gerado em `target/site/jacoco/index.html`.

**Resultado em 13/11/2026 (`develop`):** 478 testes, 0 falhas, 0 erros e 2 ignorados de propósito (casos do contrato que dependem da T76 e da T96). Cobertura de linhas do código de negócio (domínio e serviços, a medida da regra de 80%): **99,2%**; backend inteiro, exceto a classe `main`, `config` e os DTOs: 99,1%. Ficam fora da medição a classe `main`, `config` e os DTOs. Na Release 1 (09/11/2026) eram 434 testes.

Suítes atuais:
- `ClinicalStudyPbApplicationTests`: validação do contexto Spring Boot, Flyway e Hibernate (`ddl-auto=validate`).
- `FlywayMigrationIntegrationTest`: verificação da execução das migrations `V1` a `V5` (a `V3` normaliza e-mails para minúsculas, a `V4` cria as tabelas do recrutamento e a `V5` o histórico de estados), integridade dos usuários de seed (4 perfis + hash BCrypt) e estudos clínicos iniciais.
- `OpenApiDocumentationIntegrationTest`: verificação da especificação OpenAPI 3 (`/v3/api-docs`), esquema de segurança Bearer JWT e acesso ao Swagger UI (`/swagger-ui/index.html`).
- `UsuarioDtoValidationTest`: testes unitários de validação Bean Validation dos DTOs de cadastro e atualização de usuários.
- `UsuarioIntegrationTest`: testes de integração do CRUD de usuários com autenticação simulada (`@WithMockUser`), incluindo o bloqueio da exclusão de um usuário responsável por estudos.
- `PermissaoAcessoIntegrationTest` (T26): 15 testes com tokens reais dos 4 perfis do seed, cobrindo a matriz de permissões de usuários e estudos (`200`/`201` quando permitido, `403` quando negado) e o `/api/auth/me`.
- `DominioRecrutamentoTest`: 10 testes unitários das regras de domínio (critérios de inclusão e exclusão, regra de elegibilidade, janela das visitas planejadas).
- `RecrutamentoIntegrationTest`: 11 testes com tokens reais do fluxo RF05 a RF11 (critérios e visitas, candidatos, avaliação com histórico, consentimento, inclusão, vagas esgotadas, permissões por perfil).
- `MaquinaEstadosEstudoTest`, `EstudoTransicaoServiceTest` e `EstudoTransicaoIntegrationTest` (T41): as 16 combinações de estado (só 3 válidas), as pré-condições, o histórico e a transição em banco.
- `EstudoTransicaoEndpointTest` (T42): 4 testes do endpoint de transição com tokens reais (200, 409 com cada código, 403 para coordenador e administrador, 401, 404 e 400).
- `AvaliacaoServiceTest` (T54): 8 testes do serviço de avaliação com Mockito (resposta faltando, de outro estudo ou repetida, estudo fora de recrutamento, candidato incluído, situação resultante e histórico).
- `ParticipacaoServiceTest` (T60): 8 testes da inclusão com repositórios simulados (cada pré-condição, a ordem das verificações e o limite exato de vagas).
- `AvaliacaoHistoricoTest`: regressão do histórico de avaliações lido em uma sessão nova do Hibernate (os critérios chegam como proxies).
- `CriterioDescricaoRepetidaTest` (T45): descrição repetida (ignorando maiúsculas) no mesmo tipo e estudo.
- `MigracaoSeguraTest` (T38): as migrations da Sprint 2 sobre um banco já populado pela Sprint 1 e em um banco vazio.
- `ContratoOpenApiTest` (T37): compara `docs/api/openapi-sprint2.yaml` com a API publicada em `/v3/api-docs`.
- `EstudoTransicaoCombinacoesServiceTest` e `EstudoTransicaoRf07Test` (T44): as 16 combinações de estado no serviço (Mockito) e pelo HTTP, e o 403 para coordenador, participante e administrador.
- `CriterioServiceTest`, `CriterioRequestValidacaoTest` e `CriterioEndpointTest` (T47): regras do serviço de critérios, limites do DTO e os endpoints (201, 400, 401, 403, 404 e 409). Resultado e cobertura em [T44 e T47 — resultado dos testes](<docs/sprint2/T44 e T47 — resultado dos testes.md>).
- `VisitaServiceTest`, `VisitaRequestValidacaoTest` e `VisitaEndpointTest` (T50): regras de visitas e ações (dia repetido, ordem, cascata, estado bloqueado), limites do DTO e os endpoints (201, 400, 401, 403, 404 e 409).
- `ConsentimentoServiceTest` e `ConsentimentoEndpointTest` (T59): regras do consentimento simulado (data futura, duplicidade, estado, situação do candidato) e os endpoints. Os testes de componente da seção de consentimento (T58) estão em `SecaoConsentimento.test.tsx`. O auxiliar compartilhado `support/CenarioRecrutamento` prepara estudo, candidatos, avaliação e consentimento pela API.
- `RegrasDeContaIntegrationTest`: 8 testes com tokens reais sobre a proteção das contas (administrador não exclui, desativa nem rebaixa a si mesmo; último administrador ativo protegido), responsável do estudo só pesquisador, e-mail sem diferenciar maiúsculas (cadastro e login), `400` padronizado para JSON malformado, enum e UUID inválidos e mensagens de validação de estudo em português.
- `EstudoServiceTest` (T30): 6 testes unitários das regras do serviço de estudos (datas, responsável inexistente, criação e atualização), com Mockito.
- `EstudoIntegrationTest` (T30): 8 testes de integração do CRUD de estudos (cadastro com `Location`, consulta, listagem do seed, atualização, exclusão, validações `400` e `404`).
- `AuthenticationIntegrationTest`: 13 testes de integração cobrindo login com credenciais válidas, senha incorreta, e-mail inexistente, usuário inativo, campos obrigatórios ausentes, acesso sem token, token malformado, adulterado, expirado, com emissor inválido, consumo com token válido, acesso público ao Swagger UI e compatibilidade do BCrypt (`PasswordEncoder`).

Comando para rodar exclusivamente os testes de autenticação e segurança:
```bash
./mvnw test -Dtest=AuthenticationIntegrationTest
```

#### Evidência da T22 (PBI-05 — testes de login válido, inválido e acesso não autenticado)

| Item | Resultado |
|---|---|
| Classe | `AuthenticationIntegrationTest` (`src/test/java/UEPB/ESWII/ClinicalStudyPB/`) |
| Execução em 26/10/2026 | **13 testes, 0 falhas, 0 erros, 0 ignorados** (`target/surefire-reports`) |
| Contrato testado | `POST /api/auth/login` (`email`, `senha`) → `200` com `token` e `tipo: Bearer`; credenciais inválidas → `401` com `{"erro": "Credenciais inválidas"}`; corpo inválido → `400`; `/api/**` sem token válido → `401` |
| Banco dos testes | H2 em memória (modo PostgreSQL), com as migrations Flyway `V1` a `V5`; o usuário `admin@clinicalstudy.test` vem do seed |
| Segredo JWT dos testes | Valor fictício em `src/test/resources/application.properties`, sem depender de variáveis de ambiente |
| Fora do escopo | Testes da tela de login no React: a T21 está pronta, mas a ferramenta de testes da web ainda não foi escolhida |

### Web e mobile

- **Web, componentes:** Vitest + Testing Library (`npm test` em `web/ClinicalStudyPB`, 133 testes): detalhe do estudo com abas (T39), indicador e avanço de estado (T43), critérios (T46), visitas (T49), candidatos e ficha com a avaliação (T52 e T55), consentimento (T58), inclusão e participantes (T61), o `AuthContext` (login, sessão e logout), o conversor de erros e as telas rodando sobre o Mock Service Worker (T40). Os testes E2E ficam em `e2e/` e **não** rodam no Vitest.
- **Web, E2E:** Playwright, descrito na próxima seção.
- **Mobile, componentes:** Jest + Testing Library (`npm test` em `mobile/ClinicalStudyPB`, 132 testes na Sprint 3: login, sessão, cliente HTTP, Meus estudos e detalhe); na CI roda com lint e verificação de tipos.
- **Mobile, E2E:** fluxos Maestro em `mobile/ClinicalStudyPB/.maestro/` (login, Meus estudos, detalhe e sair; recusa de outro perfil), executados **localmente em emulador** (sem CI com emulador). Como rodar: [README do app](mobile/ClinicalStudyPB/README.md#e2e-com-maestro) e [evidência](docs/sprint3/e2e-mobile-evidencia.md).

### Testes E2E (Playwright, T65)

Testes de ponta a ponta da aplicação web, rodando um navegador de verdade contra o backend e o banco reais. A suíte única reúne cenários das três sprints, com `@smoke` para o caminho principal e `@regressao` para os requisitos web. O participante usa o app mobile e fica de fora.

**Pré-requisitos:** Node 22 ou superior, JDK 21 e um PostgreSQL com o banco `clinicalstudypb` (os mesmos da seção de instalação do backend).

**1. Subir o ambiente** (três terminais):

```bash
# Terminal 1: backend na porta 8081 (com DB_PASSWORD e JWT_SECRET definidos, ver seção do backend)
cd backend/ClinicalStudyPB
./mvnw spring-boot:run

# Terminal 2: web na porta 5173
cd web/ClinicalStudyPB
npm ci
npm run dev
```

Alternativa aos dois terminais: `docker compose up --build -d --wait` na raiz do repositório sobe backend (8081) e web (5173) nas mesmas portas, com PostgreSQL próprio (ver "Ambiente completo com Docker Compose").

**2. Preparar os testes** (uma vez por máquina):

```bash
cd web/ClinicalStudyPB
npx playwright install chromium     # no Linux: npx playwright install --with-deps chromium
cp .env.e2e.example .env.e2e        # no PowerShell: Copy-Item .env.e2e.example .env.e2e
```

**3. Rodar:**

| Comando (em `web/ClinicalStudyPB`) | O que faz |
|---|---|
| `npm run test:e2e` | Roda todos os testes (Chromium sem janela) |
| `npm run test:e2e:smoke` | Roda os cenários marcados `@smoke` (login, estudo, inclusão, agendamento e painel) |
| `npm run test:e2e:regressao` | Roda todos os cenários marcados `@regressao` |
| `npx playwright test e2e/tests/login.spec.ts` | Roda só um arquivo |
| `npx playwright test -g "logout"` | Roda só os testes cujo nome contém o texto |
| `npm run test:e2e:headed` | Roda com o navegador visível |
| `npm run test:e2e:report` | Abre o relatório HTML da última execução |
| `npx playwright test --repeat-each=10` | Repete cada teste 10 vezes (checagem de estabilidade) |

**Variáveis** (arquivo `.env.e2e`, ignorado pelo Git; o `.env.e2e.example` traz valores fictícios). Se alguma faltar, o setup falha dizendo qual.

| Variável | Para que serve |
|---|---|
| `E2E_BASE_URL` | URL da aplicação web (padrão do exemplo: `http://localhost:5173`) |
| `E2E_API_URL` | URL do backend (`http://localhost:8081`) |
| `E2E_BOOTSTRAP_EMAIL` / `E2E_BOOTSTRAP_SENHA` | Administrador do seed `V2`, usado só para criar os usuários E2E |
| `E2E_<PERFIL>_EMAIL` / `E2E_<PERFIL>_SENHA` | Usuário de teste de cada perfil (`ADMINISTRADOR`, `PESQUISADOR`, `COORDENADOR`) |

**Como funciona:**
- **Setup a cada execução** (`e2e/setup/auth.setup.ts`): entra pela API como o administrador do seed, cria os usuários `e2e.*@clinicalstudy.test` (ou, se já existem, redefine senha e situação, então pode rodar quantas vezes quiser), faz login por API de cada perfil e salva o token em `e2e/.auth/<perfil>.json`. A senha fica como hash BCrypt no banco, como qualquer usuário.
- **Sessão reaproveitada:** um arquivo de teste escolhe o perfil com `test.use(comoPerfil('PESQUISADOR'))` e já abre as páginas autenticado, sem passar pela tela de login. Os testes de login não usam sessão salva.
- **Estrutura:** `e2e/pages` (page objects, sem seletores soltos nos testes; localizadores por papel e rótulo), `e2e/fixtures` (o `test` com os page objects e `comoPerfil`), `e2e/setup`, `e2e/support` (variáveis e caminhos) e `e2e/tests` (`*.spec.ts`). Para um novo cenário: crie o page object, registre-o em `e2e/fixtures/index.ts` e escreva o `*.spec.ts`; a configuração e o workflow não mudam.
- **Convenções:** cada teste é independente (contexto novo, sem depender da ordem); nada de `waitForTimeout`, só as esperas automáticas e os `expect` do Playwright; e-mails de cenários de erro são inexistentes, para não bloquear contas reais. Cenários que alteram ou encerram registros criam seus próprios dados por API.
- **Falhas:** geram captura de tela e vídeo; no CI (2 repetições) também o trace, que abre com `npx playwright show-trace <arquivo>.zip`.

Explicação detalhada de cada arquivo e do fluxo: [docs/sprint2/T65 — Implementação da infraestrutura E2E.md](<docs/sprint2/T65 — Implementação da infraestrutura E2E.md>).

**Fluxo da Release 1 (T66):** além do login, a suíte percorre o recrutamento pela interface, com o pesquisador e o coordenador em dois contextos de navegador. Os dados são únicos por execução (sufixo de data e hora) e o estado de partida é montado pela API (`e2e/support/api.ts`), então a suíte pode rodar várias vezes seguidas no mesmo banco.

| Arquivo (`e2e/tests`) | O que prova |
|---|---|
| `fluxo-completo.spec.ts` | O pesquisador cria o estudo, define critérios e visita e abre o recrutamento; o coordenador cadastra o candidato e o avalia como elegível. Segue com o consentimento, a inclusão, o participante na lista e o contador "1 de N". O caminho principal é `@smoke` e `@regressao`. |
| `vagas-esgotadas.spec.ts` | Estudo de limite 1: o primeiro candidato é incluído ("1 de 1") e o segundo é bloqueado por vagas esgotadas. |
| `regras-recrutamento.spec.ts` | Estudo sem critério/visita não avança; candidato duplicado; cadastro desabilitado fora de recrutamento; avaliação incompleta; candidato não elegível com o critério reprovador e reavaliação preservando o histórico. |
| `regressao-sprint1.spec.ts` | Cadastro de usuário (RF01) e de estudo, com validação (RF04). |
| `acesso-por-perfil.spec.ts` | O que cada perfil enxerga (RF03): abas, botão de avançar o estado e menu. |
| `agendamento.spec.ts` | Agendamento de visitas (RF12, T79): o coordenador agenda com a data sugerida, vê a visita na agenda e reagenda; data fora da janela é recusada com a janela na mensagem; o pesquisador vê Participantes e Agenda só em leitura. |
| `desfecho-visita.spec.ts` | Desfecho da visita (RF13): pela interface, registra realização, ausência e cancelamento com motivo; confirma que o cancelamento sem motivo fica bloqueado. |
| `fluxo-acompanhamento.spec.ts` | Fluxo completo de acompanhamento (RF12 a RF15, T99): agendamento, realização, resultado de avaliação e histórico nos dois perfis. |
| `resultados-visita.spec.ts` | Resultados das avaliações (RF14, T93): o pesquisador abre a visita realizada pela agenda, registra valor e unidade (selo "registrado" e contador "1 de 2"), edita o valor e confere que ficou gravado; o coordenador abre a mesma aba somente leitura; valor vazio ou só com espaços mostra o erro, desabilita o Salvar e nada é gravado (conferido na tela recarregada e pela API). Só as atividades de avaliação aparecem na aba. |
| `retirada.spec.ts` | Retirada de participante (RF16, T107): confirmação com irreversibilidade e contagem de visitas futuras, cancelamento em cascata no histórico com motivo `"retirada do estudo"`, preservação de visitas realizadas e resultados, bloqueio das ações de escrita e da aba Avaliações, manutenção das vagas e validação de motivo vazio ou curto. |
| `solicitacoes-reagendamento.spec.ts` | Atendimento de pedidos de reagendamento (RF19, T135): partida via API sem depender do perfil `demo` (contas fictícias criadas pelo administrador, vinculadas pelo coordenador e usadas pelo participante só via API); coordenador atende um pedido com a data preferida na janela e recusa outro com resposta obrigatória, conferindo situação e resposta em `GET /api/me/pedidos` como cada participante; data fora da janela exibe o erro no diálogo e mantém o pedido `PENDENTE`; pesquisador consulta em modo somente leitura sem botões de ação. |
| `retirada-voluntaria.spec.ts` | Retirada voluntária pelo app, efetivada na web (RF20, T142): partida via API sem depender do perfil `demo` (conta criada pelo administrador, vinculada pelo coordenador; o participante pede um reagendamento e depois a retirada só via API); o coordenador filtra por **Retirada**, vê que só há **Registrar retirada**, confere o diálogo preenchido com solicitante fixo e o aviso do reagendamento a recusar, e efetiva; a ficha mostra **Retirado** e, como o participante pela API, `RETIRADO`, pedido de retirada `ATENDIDA` e reagendamento `RECUSADA` com "participante retirado"; o pesquisador vê o pedido na aba e na ficha sem ação. |
| `painel.spec.ts` | Painel de indicadores e visão geral (RF21, T149): estudo montado pela API com valores conhecidos, a visita atrasada criada para hoje às 00:00 no fuso do centro; os cartões mostram os números da API e abrem a agenda filtrada; estudo sem dados; o pesquisador vê os mesmos números. |
| `relatorio.spec.ts` | Relatório do estudo (RF22, T156): partida via API sem depender do perfil `demo`; o coordenador abre pelo painel e confere funil, totais de visitas, quem gerou e quando contra a API e o painel; aplica um período (URL com as datas e período antigo sem dados); baixa os dois CSV com o período da tela e confere nome, BOM e linhas de dados, sem nome de participante; período invertido mostra a mensagem sem chamar a API; a impressão (`emulateMedia print`) esconde menu, filtros e botões e mantém o aviso; o pesquisador vê os mesmos números. |

**Estado da suíte:** 54 testes (2 de setup e 52 cenários), todos ativos. Antes de cada execução, `e2e/setup/ambiente.setup.ts` confirma que o backend responde, que a web abre e que o Mock Service Worker está desligado. As capturas dos passos-chave ficam em `test-results/capturas/` (artefato `playwright-report` no CI). Se um dia uma tela ainda não existir, os testes que dependem dela podem ser desligados em `e2e/support/pendencias.ts` (aparecem como "ignorados", com o motivo).

Explicação do que foi implementado: [docs/sprint2/T50, T55, T59, T65 e T66 — implementação.md](<docs/sprint2/T50, T55, T59, T65 e T66 — implementação.md>) (inclui as telas T58 e T61).


**No CI:** o workflow `.github/workflows/e2e-web.yml` usa PostgreSQL vazio e inicia o backend com o perfil `demo`, aplicando os dados consolidados do Flyway. Em Pull Requests para `main` executa somente `npm run test:e2e:smoke`; em push na `main`, executa `npm run test:e2e:regressao`. O Playwright usa 1 worker e até 2 retentativas no CI; o relatório e os traces são publicados em caso de falha. O job E2E histórico de `ci.yml` fica restrito a push na `develop`.

### Integração contínua (T05)

O workflow `.github/workflows/ci.yml` roda a cada push e pull request na `main` e na `develop`, com seis jobs:

| Job | Passos |
|---|---|
| Backend | JDK 21 → `./mvnw -B verify` (testes + JaCoCo) → resumo da cobertura de domínio e serviços na execução (`$GITHUB_STEP_SUMMARY`) → publica o relatório do JaCoCo (`cobertura-jacoco`) e os do Surefire como artefatos. A regra de 80% **bloqueia** o build (`COBERTURA_BLOQUEAR: 'true'` em `.github/workflows/ci.yml`; para voltar a só informar, troque para `'false'`) |
| Backend (PostgreSQL) | JDK 21 → serviço `postgres:16` → `./mvnw -B test` com `SPRING_DATASOURCE_*` apontando para o PostgreSQL, que valida as migrations e as consultas no banco de produção |
| E2E (develop) | Apenas push na `develop`; Pull Requests e `main` usam o workflow E2E Web dedicado |
| Web | Node 22 → `npm ci` → `npm run lint` → `npm test` (Vitest) → `npm run build` |
| Mobile | Node 22 → `npm ci` → `npm run lint` → `npm run typecheck` |
| Ambiente Docker (T67) | `docker compose up --build --wait` (PostgreSQL + backend + web/nginx) → `python3 scripts/verificar-ambiente.py`, que percorre o planejamento (estudo, critérios, visita, avanço de estado, permissões) e a regressão de RF01 a RF04 pela API → `python3 scripts/verificar-recrutamento.py` (T68), com o recrutamento de RF08 a RF11 nos casos de sucesso e de erro → publica os logs dos containers se falhar |

O workflow `.github/workflows/e2e-web.yml` executa a smoke nos Pull Requests para `main` e a regressão completa no push para `main`.


## 7. Documentação da API

A API é documentada no padrão **OpenAPI 3** com **springdoc-openapi** (`OpenApiConfig`), incluindo metadados do projeto, organização por tags (`Autenticação`, `Usuários`, `Estudos Clínicos`, `Estado do estudo`, `Critérios`, `Visitas planejadas`, `Candidatos`, `Elegibilidade`, `Consentimento` e `Participantes`), exemplos de requisição/resposta e suporte a autenticação **Bearer JWT** (botão **Authorize** no topo do Swagger UI).

Com o backend em execução (porta padrão `8081`):

- **Swagger UI (atalho):** `http://localhost:8081/swagger-ui.html`
- **Swagger UI (página principal):** `http://localhost:8081/swagger-ui/index.html`
- **Especificação OpenAPI 3 (JSON):** `http://localhost:8081/v3/api-docs`

Para testar endpoints protegidos no Swagger, faça o login em `POST /api/auth/login`, copie o `token` e cole em **Authorize**. Cada endpoint exige um perfil (ver a tabela de permissões na seção 2).

### Sprint 2 — endpoints do planejamento e do recrutamento (RF05 a RF11)

O contrato da Sprint 2 (RF05 a RF11) é [docs/api/openapi-sprint2.yaml](docs/api/openapi-sprint2.yaml), mantido junto com o código e comparado com a API pelo `ContratoOpenApiTest` (o rascunho inicial continua em [docs/sprint2/OpanAPI.yaml](docs/sprint2/OpanAPI.yaml)). Os caminhos canônicos permanecem em português, como no backend existente:

| Task | Uso da API |
|---|---|
| **T42** | `POST /api/estudos/{estudoId}/transicoes`, com `{"destino":"RECRUTAMENTO"}`, devolve `200` e o estudo atualizado. Só pesquisador; exige o próximo estado e, para sair de planejamento, um critério de inclusão e uma visita. Cada avanço grava usuário e data no histórico. |
| **T45** | `GET/POST /api/estudos/{estudoId}/criterios`, `PUT/DELETE .../criterios/{id}`. Tipo obrigatório e descrição de 5 a 500 caracteres após `trim`; descrição repetida no mesmo tipo/estudo é recusada ignorando maiúsculas. Título opcional, derivado da descrição quando ausente. |
| **T48** | `GET/POST /api/estudos/{estudoId}/visitas`, `PUT/DELETE .../visitas/{id}` e `POST /api/visitas/{visitaId}/acoes`, `PUT/DELETE .../acoes/{id}`. A listagem traz as visitas ordenadas pelo dia, com suas atividades em `acoes`; excluir visita remove suas atividades. |
| **T51** | `GET/POST /api/estudos/{estudoId}/candidatos` (lista paginada com `pagina`, `tamanho` e filtro `situacao`; só com o estudo em recrutamento) e `GET/PUT /api/candidatos/{id}`. O código `CAND-001...` é gerado por estudo; nome e data de nascimento repetidos → `CANDIDATO_DUPLICADO`. |
| **T53** | Testes de candidatos: regras isoladas, datas, códigos sequenciais por estudo, permissões, paginação, filtro e erros HTTP. |
| **T54** | `POST/GET /api/candidatos/{candidatoId}/avaliacoes`. A avaliação responde a todos os critérios do estudo; devolve resultado, pontuação, critérios reprovadores e o histórico (a mais recente é a vigente). Só o coordenador avalia. |
| **T57** | `POST/GET /api/candidatos/{candidatoId}/consentimento`. Registro pelo coordenador; consulta também pelo pesquisador. Corpo opcional `{"dataHora":"2026-11-01T10:30:00","versaoTermo":"TCLE-SIMULADO v1"}`; sem valores, usa agora e `app.consentimento.versao-termo`. Responsável vem do token. |
| **T60** | `GET/POST /api/estudos/{estudoId}/participantes` e `GET .../participantes/vagas`. A inclusão exige estudo em recrutamento, candidato elegível e consentido e vaga livre, com um código de erro por regra (`ESTUDO_FORA_DE_RECRUTAMENTO`, `CANDIDATO_JA_INCLUIDO`, `CANDIDATO_NAO_ELEGIVEL`, `CONSENTIMENTO_AUSENTE`, `VAGAS_ESGOTADAS`) e bloqueio do estudo para nunca passar do limite. |
| **T63** | Script repetível Flyway de demonstração, carregado somente com o perfil `demo`. |

O estudo sempre nasce em `PLANEJAMENTO`. O `PUT` comum não avança nem retrocede estados: enviar um status diferente resulta em `409 ESTADO_ALTERADO_FORA_DA_TRANSICAO`. Critérios, visitas e atividades só podem ser alterados em planejamento pelo pesquisador; o coordenador pode consultar. O consentimento exige recrutamento, não aceita data futura nem segundo registro e não depende de avaliação anterior; candidato já incluído não pode registrar consentimento.

Erros tratados pela API expõem `status`, `codigoRegra`, `mensagem` e `errosCampo` (lista de `{campo, erro}`). Os aliases `erro` e `codigo` foram preservados para os clientes existentes. Validações retornam `400`, perfil sem permissão `403`, recurso inexistente `404` e conflitos de regra `409`; ausência de token continua retornando `401` pela segurança.

**Testes do backend**, a partir de `backend/ClinicalStudyPB` (JDK 21 ou superior):

```powershell
.\mvnw.cmd test
.\mvnw.cmd '-Dtest=CandidatoServiceTest,CandidatoIntegrationTest' test
```

Em Linux/macOS, use `./mvnw` no lugar de `.\mvnw.cmd`. A suíte local usa H2; a execução contra PostgreSQL é configurada no workflow. As telas correspondentes (critérios, visitas, estado, candidatos, avaliação, consentimento e inclusão) estão descritas na seção 3, e os testes de cada requisito estão no [relatório de testes](docs/testes/relatorio-de-testes-release1.md).

**Demonstração da Release 2 (perfil `demo`):** crie um banco PostgreSQL dedicado, por exemplo `clinicalstudypb_demo`, e configure `DB_USERNAME`, `DB_PASSWORD` e `JWT_SECRET` como descrito na seção de instalação. Então, no PowerShell:

```powershell
cd backend/ClinicalStudyPB
$env:SPRING_PROFILES_ACTIVE='demo'
$env:DB_URL='jdbc:postgresql://localhost:5432/clinicalstudypb_demo'
.\mvnw.cmd spring-boot:run
```

Para reutilizar configurações locais de desenvolvimento, o perfil pode ser `dev,demo`. A localização `db/demo` é adicional às migrations comuns e não é carregada sem `demo`. Os scripts repetíveis são aplicados em ordem alfabética e podem ser reaplicados sem duplicar registros ou substituir alterações feitas durante a demonstração. Como os dados ficam no banco mesmo após desativar o perfil, mantenha o banco de demonstração separado dos demais ambientes.


| Perfil | E-mail |
|---|---|
| Administrador | `demo.admin@clinicalstudy.test` |
| Pesquisador | `demo.pesquisador@clinicalstudy.test` |
| Coordenador | `demo.coordenador@clinicalstudy.test` |
| Participante | `demo.participante@clinicalstudy.test` |
| Participante (RF19, Sprint 4) | `demo.solicitante@clinicalstudy.test` |
| Participante (RF20, Sprint 4) | Sem conta própria: `CAND-004` (pedido de retirada pendente) e `CAND-005` (retirado) do estudo "Demo - Solicitações do participante"; para o fluxo do app use `demo.solicitante@clinicalstudy.test` |

### Sprint 3 — acompanhamento do participante (RF12 a RF18)

O contrato OpenAPI da Sprint 3 está em [docs/api/openapi-sprint3.yaml](docs/api/openapi-sprint3.yaml). Ele documenta o agendamento e reagendamento de visitas, o registro de desfechos, os resultados das avaliações, o histórico do participante, a retirada e as consultas do aplicativo.

### Sprint 4 — recursos do participante e monitoramento (RF19 a RF22)

O contrato OpenAPI da Sprint 4 está em [docs/api/openapi-sprint4.yaml](docs/api/openapi-sprint4.yaml). Ele documenta a confirmação de presença, os pedidos de reagendamento e retirada voluntária, o atendimento das solicitações, o painel de indicadores e os relatórios de recrutamento e acompanhamento.

### Credenciais fictícias para demonstração (perfil `demo`)

As quatro contas abaixo e a senha compartilhada são **fictícias**, destinadas somente a este ambiente e armazenadas como hash BCrypt:

| Perfil | E-mail | Senha | Interface | Cenário pronto no banco |
|---|---|---|---|---|
| Administrador | `demo.admin@clinicalstudy.test` | `senha-de-teste` | Web | Gestão de usuários e perfis |
| Pesquisador | `demo.pesquisador@clinicalstudy.test` | `senha-de-teste` | Web | Estudos em todos os estados, avaliações, painel e relatórios |
| Coordenador | `demo.coordenador@clinicalstudy.test` | `senha-de-teste` | Web | Recrutamento, agenda, pedidos e retiradas |
| Participante | `demo.solicitante@clinicalstudy.test` | `senha-de-teste` | Mobile | Estudo ativo, visita com presença confirmada e pedido de reagendamento |

O cenário consolidado inclui estudos em planejamento, recrutamento, execução e encerrado; candidatos em diferentes etapas; visitas agendadas, realizadas, ausentes e canceladas; resultados de atividades; pedidos pendentes e atendidos; e participantes retirados sem visitas futuras ainda agendadas. A conta participante da tabela está vinculada ao cenário mobile da Sprint 4.

## 8. Releases


| Release | Sprints | Documento |
|---|---|---|
| Release 1 | Sprints 1 e 2 (13/10 a 09/11/2026) | [releases/release1/README.md](releases/release1/README.md) |
| Release 2 | Sprints 3 e 4 | [Relatório de testes da Release 2](docs/testes/release2.md); relatório consolidado da entrega em preparação em `releases/release2/README.md` |
| Release 3 | A definir | `releases/release3/README.md` (a criar) |

Cada entrega é identificada por uma tag (`release1`, `release2`, `release3`) e uma GitHub Release associada.

## 9. Estrutura do repositório

```text
ClinicalStudyPB/
├── backend/
│   └── ClinicalStudyPB/          # API REST — Java 21 + Spring Boot (Maven)
│       ├── Dockerfile            # Imagem do backend (T67)
│       ├── pom.xml
│       ├── mvnw / mvnw.cmd
│       └── src/
│           ├── main/java/UEPB/ESWII/ClinicalStudyPB/
│           │   ├── ClinicalStudyPbApplication.java
│           │   ├── config/        # OpenApiConfig (Swagger UI + Bearer JWT)
│           │   ├── controller/    # Controllers REST, DTOs e ApiExceptionHandler
│           │   ├── domain/        # Entidades JPA (model) e Enums (enums)
│           │   ├── repository/    # Interfaces Spring Data JPA
│           │   └── service/       # Regras de negócio e exceções
│           ├── main/resources/
│           │   ├── application.properties
│           │   ├── application-dev.properties.example
│           │   ├── db/migration/  # Scripts SQL versionados do Flyway (V1 a V7)
│           │   └── db/demo/       # Dados fictícios de demonstração (perfil demo, T63)
│           └── test/              # Testes de unidade, de integração, de concorrência e recursos (H2)
├── web/
│   └── ClinicalStudyPB/          # Aplicação web — React + TypeScript + Vite
│       ├── Dockerfile / nginx.conf  # Imagem da web servida por nginx (T67)
│       ├── package.json
│       ├── .env.example          # VITE_API_URL
│       └── src/
│           ├── components/       # Layout (Header, Sidebar) e componentes de formulário
│           ├── contexts/         # Sessão autenticada
│           ├── hooks/            # useCarregamento (dados da API)
│           ├── pages/            # Login, início, usuários, estudos, 404 e acesso negado
│           ├── routes/           # Rotas, menu por perfil e guards
│           ├── services/         # Cliente Axios, chamadas da API e tratamento de erros
│           └── types/            # Tipos que espelham os DTOs do backend
├── mobile/
│   └── ClinicalStudyPB/          # Aplicativo do participante — React Native + Expo (SDK 58)
│       ├── app.json
│       ├── .env.example          # EXPO_PUBLIC_API_URL
│       └── src/
│           ├── app/              # Rotas do Expo Router: login e abas (tabs)
│           ├── api/              # Cliente HTTP e armazenamento seguro do token
│           ├── components/       # Tema e componentes de interface
│           └── contexts/         # Sessão do participante
├── docs/                         # Especificação, planejamento, diagramas, design por task, imagens, relatórios de testes e rastreabilidade de erros
├── releases/                     # Documentação de cada release (release1/README.md)
├── scripts/                      # verificar-ambiente.py (T67) e verificar-recrutamento.py (T68)
├── docker-compose.yml            # Ambiente completo: PostgreSQL + backend + web (T67)
├── .env.example                  # Variáveis opcionais do docker-compose
├── .github/workflows/ci.yml      # Pipeline de CI (backend, E2E, web, mobile e Docker)
└── README.md
```

## 10. Documentos de referência

- [Especificação do projeto](docs/sprint1/especificacao-projeto.md) — escopo, perfis, requisitos funcionais, estratégia de testes e regras de entrega.
- [Documento de Arquitetura de Software (DAS)](docs/sprint1/arquitetura.md) — diagramas C4, casos de uso, matriz RBAC, classes UML, DER, máquinas de estados e sequência.
- [Planejamento da Sprint 1](docs/sprint1/sprint1-plano.md) — PBIs, tasks, responsáveis, capacidade, Definition of Done e riscos.
- [Implementação do Backend — Sprint 1](docs/sprint1/implementacao-backend-sprint1.md) — detalhamento das camadas, endpoints, migrations Flyway e documentação OpenAPI.
- [Status da Sprint 1](docs/sprint1/status-sprint1.md) — **ponto de partida para retomar o contexto**: situação das 35 tasks, responsáveis, arquivos de cada task e pendências.
- [Implementação do mobile](docs/sprint1/implementacao-mobile.md) — estrutura do app Expo, navegação, sessão e como rodar em emulador ou celular.
- [Requisitos dos protótipos mobile](docs/sprint1/prototipos-mobile.md) — telas, fluxos de navegação e roteiro de demonstração do aplicativo do participante (T33 e T34).
- [Mapeamento e complemento das tasks da Sprint 2 até 01/11](<docs/sprint2/Tasks até 01-11 — mapeamento e complemento.md>) — o que já estava feito, o que foi acrescentado, como funciona e o que ainda depende de pessoas.
- [Contrato OpenAPI da Sprint 2](docs/api/openapi-sprint2.yaml) — endpoints de recrutamento e de estado do estudo (T37).
- [Diagramas do domínio](docs/diagramas/dominio.md), [casos de uso](docs/diagramas/casos-de-uso.md), [sequência: avançar o estado](docs/diagramas/sequencia-avancar-estado.md), [sequência: incluir participante](docs/diagramas/sequencia-inclusao-participante.md) e [arquitetura](docs/diagramas/arquitetura.md) (T36 e T69).
- [Relatório de testes das Sprints 1 a 3](docs/testes/relatorio-de-testes-sprints-1-a-3.md) — resultados consolidados por sprint, cobertura atual, rastreabilidade RF × testes e situação dos testes da Sprint 3; o [registro de defeitos](docs/testes/registro-de-defeitos.md), com a lista oficial de defeitos; e a [rastreabilidade de erros e alterações](docs/rastreabilidade/rastreabilidade-erros-e-alteracoes.md), com o histórico de cada erro, a resolução e o que funciona ou não depois de cada mudança.
- [Relatório de testes da Release 1](docs/testes/relatorio-de-testes-release1.md) — estratégia, ambiente, resultados por suíte, cobertura, rastreabilidade RF × testes, defeitos, riscos e conclusão.
- [Release 1](releases/release1/README.md) — relatório da entrega: requisitos, resultados dos testes, problemas conhecidos e processo de desenvolvimento.
- [Integração do planejamento (T67)](<docs/sprint2/T67 — Integração do planejamento (ambiente Docker).md>) e [do recrutamento (T68)](<docs/sprint2/T68 — Integração do recrutamento (roteiro e correções).md>) — roteiros executáveis e defeitos encontrados.
- [Backlog da Sprint 2 para o Azure Boards](docs/azure-boards/README.md) — CSV de importação com os 10 PBIs e as 37 tasks.
- [Documentos de design da Sprint 1](docs/design/sprint1/README.md), [da Sprint 2](docs/design/sprint2/README.md) e [da Sprint 3](docs/design/sprint3/README.md) — um guia por task: o que implementar, em qual arquivo e em que ordem (as já implementadas descrevem o código existente; os da Sprint 3 são o guia das 49 tasks T73 a T121, com o [contrato compartilhado](docs/design/sprint3/00-convencoes-e-contrato-compartilhado.md) e o [planejamento](docs/sprint3/Planejamento_da_Sprint_3_ClinicalStudyPB_v2.md)).
- [Protótipo navegável do mobile (Figma)](https://www.figma.com/design/IqDUJYAEp8GvSMO6vaEoNd/Clinical-Studies-Mobile-Design?node-id=39-568&t=t88dh0uGIHa60Db9-1) — telas do aplicativo do participante com o fluxo de navegação para demonstração (T33 e T34).
- [Protótipo navegável da web no Figma](https://www.figma.com/design/e89syvyxm6LEOzBkeLUtea) — 12 telas (login, administrador, pesquisador, coordenador e acesso negado) com navegação entre elas (T32). Para navegar, abra o arquivo e use o modo *Present*, começando pelo Login.
- [Contratos OpenAPI das Sprints 2, 3 e 4](docs/api/openapi-sprint2.yaml), [Sprint 3](docs/api/openapi-sprint3.yaml) e [Sprint 4](docs/api/openapi-sprint4.yaml) — endpoints de recrutamento, acompanhamento, aplicativo do participante, painel e relatórios.
- [Diagramas atualizados da Release 2](docs/diagramas/arquitetura.md), [casos de uso RF01–RF22](docs/diagramas/casos-de-uso.md), [modelo de domínio](docs/diagramas/dominio.md) e diagramas de sequência de [agendamento, desfecho e resultado](docs/diagramas/sequencia-agendamento-desfecho-resultado.md), [reagendamento](docs/diagramas/sequencia-pedido-reagendamento.md) e [retirada voluntária](docs/diagramas/sequencia-retirada-voluntaria.md).
- [Relatório de testes da Release 2](docs/testes/release2.md) — resultados de 10/12/2026, cobertura, rastreabilidade RF01–RF22, workflows e problemas conhecidos.