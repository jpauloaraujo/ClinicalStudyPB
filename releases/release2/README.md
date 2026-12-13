
# Release 2 — ClinicalStudyPB

Sistema de Gestão de Estudos Clínicos (Engenharia de Software II, UEPB, 2026.2). Todos os dados utilizados são fictícios.

## 1. Objetivo e sprints abrangidas

| Item | Definição |
|---|---|
| **Objetivo** | Entregar o acompanhamento dos participantes, o aplicativo do participante e os recursos de monitoramento dos estudos clínicos. |
| **Sprints** | Sprint 3 (10/11 a 23/11/2026) e Sprint 4 (24/11 a 10/12/2026, prorrogada). |
| **Requisitos** | RF12 a RF22, mantendo as funcionalidades RF01 a RF11 da Release 1. |
| **Tag** | `release2`, anotada, sobre o commit da `main` com o CI verde. |
| **README principal** | [README do projeto](../../README.md). |
| **Execução** | `docker compose up --build -d --wait`. Consulte as instruções completas no README principal. |
| **Dados** | Somente dados fictícios de demonstração. |

A Release 2 amplia o sistema com o acompanhamento de visitas e resultados, o aplicativo do participante, a retirada voluntária, o painel de indicadores e os relatórios de recrutamento.

## 2. Situação dos requisitos

A tabela apresenta a situação funcional dos requisitos RF12 a RF22, considerando a implementação e as evidências de validação disponíveis.

| RF | Requisito | Situação | Observação |
|---|---|---|---|
| RF12 | Agendamento e reagendamento de visitas e agenda do estudo | Concluído | Sprint 3; agenda, agendamento e reagendamento disponíveis na web. |
| RF13 | Registro do desfecho da visita (realizada, ausente ou cancelada) | Concluído | Sprint 3; registro do desfecho; o cenário E2E que falhava em 10/12 foi corrigido. |
| RF14 | Registro e consulta de resultados fictícios das avaliações | Concluído | Sprint 3; registro, edição e consulta dos resultados. |
| RF15 | Histórico do participante e acompanhamento das visitas | Concluído | Sprint 3; histórico e acompanhamento disponíveis. |
| RF16 | Retirada de participante e cancelamento das visitas futuras | Concluído | Sprint 3; retirada e histórico do participante. |
| RF17 | Vínculo da conta, meus estudos e detalhes no aplicativo | Concluído | Sprint 3; testes de componentes e fluxo Maestro no emulador aprovado no CI. |
| RF18 | Próximas visitas e histórico de comparecimento no aplicativo | Concluído | Sprint 3; testes de componentes e fluxo Maestro no emulador aprovado no CI. |
| RF19 | Confirmação de presença e pedidos de reagendamento | Concluído | Sprint 4; testes de componentes e fluxo Maestro no emulador aprovado no CI. |
| RF20 | Pedido de retirada voluntária e efetivação pelo coordenador | Concluído | Sprint 4; testes de componentes e fluxo Maestro no emulador aprovado no CI. |
| RF21 | Painel de indicadores do estudo e visão geral | Concluído | Sprint 4; indicadores e visão geral disponíveis na web. |
| RF22 | Relatórios de recrutamento e acompanhamento | Concluído | Sprint 4; relatório em tela, exportação CSV e impressão. |

Os requisitos RF01 a RF11 permanecem implementados conforme a Release 1. Os testes de regressão correspondentes estão contemplados no relatório de testes da Release 2.

**Sobre a validação do aplicativo:** o fluxo Maestro `e2e-release2.yaml` passou no emulador em 12/12/2026. No RF19, ele confere no app os estados já gravados nos dados de demonstração (presença confirmada e reagendamento pendente), sem repetir a confirmação nem o pedido; essas ações são cobertas pelos testes de backend e de componentes.

## 3. Funcionalidades desenvolvidas

As imagens abaixo estão armazenadas no repositório e representam capturas das funcionalidades implementadas.

### 3.1 Acompanhamento de participantes — Sprint 3

**RF12 — Agendamento de visitas**

O coordenador pode consultar a agenda, agendar visitas dentro da janela permitida e reagendar visitas ainda agendadas.

![Agenda do estudo](../../docs/imagens/sprint3/rf12-agenda.png)

![Agendamento realizado](../../docs/imagens/sprint3/rf12-agendamento-sucesso.png)

![Erro de janela de agendamento](../../docs/imagens/sprint3/rf12-agendamento-erro-janela.png)

**RF13 — Desfecho das visitas**

O coordenador registra se uma visita foi realizada, se o participante esteve ausente ou se a visita foi cancelada.

**RF14 — Resultados das avaliações**

O pesquisador registra e consulta os resultados fictícios das avaliações das visitas.

![Resultado registrado](../../docs/imagens/sprint3/rf14-resultado-registrado.png)

![Resultado editado](../../docs/imagens/sprint3/rf14-resultado-editado.png)

**RF15 — Histórico do participante**

O sistema disponibiliza o histórico das visitas e informações de acompanhamento do participante.

![Histórico do participante](../../docs/imagens/sprint3/rf15-historico.png)

**RF16 — Retirada de participante**

O coordenador pode registrar a retirada do participante, com cancelamento das visitas futuras e registro no histórico.

![Confirmação da retirada](../../docs/imagens/sprint3/rf16-retirada-confirmacao.png)

![Histórico após retirada](../../docs/imagens/sprint3/rf16-retirada-historico.png)

### 3.2 Aplicativo do participante e solicitações — Sprint 4

**RF17 e RF18 — Aplicativo do participante**

O aplicativo permite consultar estudos, detalhes, próximas visitas e histórico de comparecimento.

O fluxo integrado no emulador (Maestro) consulta o estudo, as próximas visitas e o histórico.

**RF19 — Confirmação e reagendamento**

O participante pode confirmar presença ou solicitar reagendamento. O coordenador consulta e atende as solicitações pela web.

![Solicitações de reagendamento](../../docs/imagens/sprint4/rf19-solicitacoes.png)

![Atendimento de solicitação](../../docs/imagens/sprint4/rf19-atendimento.png)

![Recusa de solicitação](../../docs/imagens/sprint4/rf19-recusa.png)

**RF20 — Retirada voluntária**

O participante solicita a retirada pelo aplicativo, e o coordenador pode efetivar a solicitação pela interface web.

![Solicitação de retirada](../../docs/imagens/sprint4/rf20-solicitacao-web.png)

![Retirada efetivada](../../docs/imagens/sprint4/rf20-efetivada.png)

### 3.3 Monitoramento — Sprint 4

**RF21 — Painel de indicadores**

O painel apresenta indicadores de candidatos, participantes, vagas e visitas, além de uma visão geral dos estudos.

![Painel do estudo](../../docs/imagens/sprint4/rf21-painel.png)

![Visão geral dos estudos](../../docs/imagens/sprint4/rf21-visao-geral.png)

**RF22 — Relatório de recrutamento e acompanhamento**

O relatório apresenta informações do recrutamento e do acompanhamento dos participantes, com possibilidade de exportação CSV e impressão.

![Relatório](../../docs/imagens/sprint4/rf22-relatorio.png)

![Exportação CSV](../../docs/imagens/sprint4/rf22-csv.png)

![Impressão](../../docs/imagens/sprint4/rf22-impressao.png)

## 4. Alterações de arquitetura e tecnologia

A Release 2 manteve a Stack A da Release 1:

- Backend: Java 21 e Spring Boot.
- Web: React, TypeScript e Vite.
- Mobile: React Native e Expo.
- Banco de dados: PostgreSQL.
- Persistência: Spring Data JPA e Flyway.
- Testes: JUnit, Mockito, MockMvc, Vitest, Testing Library, Jest, Playwright e Maestro.
- CI: GitHub Actions.
- Gestão: Azure DevOps e GitHub.

### Principais evoluções

**Backend e banco de dados**

- Novas entidades e tabelas para visitas agendadas, desfechos, resultados e solicitações dos participantes.
- Migrations Flyway V6 e V7.
- Regras de negócio para agendamento, reagendamento, desfechos, retirada e confirmação de presença.
- Consultas agregadas para o painel de indicadores.
- Geração de relatórios e exportação CSV.

**Aplicação web**

- Agenda do estudo e agendamento de visitas.
- Registro de desfechos e resultados das avaliações.
- Histórico de acompanhamento dos participantes.
- Atendimento das solicitações de reagendamento e retirada.
- Painel de indicadores e relatórios.

**Aplicativo mobile**

- Evolução do aplicativo do participante.
- Consulta de estudos e visitas.
- Confirmação de presença.
- Solicitação de reagendamento e retirada voluntária.

**Contratos e documentação**

- Contratos OpenAPI das Sprints 3 e 4.
- Diagramas atualizados de arquitetura, domínio, casos de uso e sequência.
- Dados fictícios consolidados para demonstração.
- Documentação de instalação, testes e passagem de bastão.

## 5. Resultados dos testes e cobertura

Resultados do commit [`a7b5936`](https://github.com/jpauloaraujo/ClinicalStudyPB/commit/a7b593661006f0fcaf18196142a1a007898d9a8e) da `main`, verificados em 12/12/2026. O histórico da verificação anterior está no [Relatório de Testes da Release 2](../../docs/testes/release2.md).

| Suíte | Resultado | Execução |
|---|---|---|
| Backend — H2 | Aprovado (1.700 testes) | [CI](https://github.com/jpauloaraujo/ClinicalStudyPB/actions/runs/49022388042) |
| Backend — PostgreSQL | Aprovado (mesma suíte) | [CI](https://github.com/jpauloaraujo/ClinicalStudyPB/actions/runs/49022388042) |
| Web — Vitest | Aprovado (467 testes) | [CI](https://github.com/jpauloaraujo/ClinicalStudyPB/actions/runs/49022388042) |
| Mobile — Jest | Aprovado (397 testes) | [CI](https://github.com/jpauloaraujo/ClinicalStudyPB/actions/runs/49022388042) |
| Ambiente Docker | Aprovado | [CI](https://github.com/jpauloaraujo/ClinicalStudyPB/actions/runs/49022388042) |
| E2E Web — Playwright | Aprovado (54 testes) | [E2E Web](https://github.com/jpauloaraujo/ClinicalStudyPB/actions/runs/49022388077) |
| E2E Mobile — Maestro | Aprovado | [E2E Mobile](https://github.com/jpauloaraujo/ClinicalStudyPB/actions/runs/49022388105) |

As quantidades de testes de backend, web e mobile são as contabilizadas em 10/12/2026; as alterações posteriores não acrescentaram nem removeram casos. Os testes em H2 e PostgreSQL são a mesma suíte e não devem ser somados.

### Cobertura

| Indicador | Resultado | Meta |
|---|---:|---:|
| Cobertura de linhas do código de negócio do backend | 99,6% (1.889/1.896) | 80% |

A cobertura, medida em 10/12/2026, superou a meta mínima do projeto. O código do backend não mudou desde então.

## 6. Problemas conhecidos e pendências

| Identificador | Problema | Situação |
|---|---|---|
| D-S4-01 | Falha no cenário E2E de desfecho de visita (RF13) | Resolvido: cenário ajustado e aprovado na regressão de 12/12/2026 |
| D-S4-02 | Workflow do Maestro não executava o fluxo mobile | Resolvido: fluxo aprovado no emulador em 12/12/2026 |

Não há falha de teste em aberto nas verificações de 12/12/2026. O histórico está no [registro de defeitos](../../docs/testes/registro-de-defeitos.md). A correção de D-S4-01 foi feita no cenário de teste (data da visita e fuso do navegador de teste), sem alterar o sistema.

## 7. Processo de desenvolvimento

A Release 2 foi desenvolvida em duas sprints, utilizando Scrum, Azure Boards para acompanhamento do backlog e GitHub para versionamento, revisão e integração do código.

### 7.1 Sprint 3 — Acompanhamento dos participantes

**Período:** 10/11 a 23/11/2026.

**Backlog:** 7 PBIs, 49 tasks e 146 horas planejadas.

| PBI | Entrega | Responsável planejado | Tasks |
|---|---|---|---|
| PBI-19 | Agendamento de visitas (RF12) | I1 | T73–T79 |
| PBI-20 | Desfecho das visitas (RF13) | I3 | T80–T86 |
| PBI-21 | Resultados das avaliações (RF14) | I6 | T87–T93 |
| PBI-22 | Histórico e acompanhamento (RF15) | I2 | T94–T100 |
| PBI-23 | Retirada de participante (RF16) | I4 | T101–T107 |
| PBI-24 | Aplicativo: acesso e estudos (RF17) | I7 | T108–T114 |
| PBI-25 | Aplicativo: visitas e histórico (RF18) | I5 | T115–T121 |

**Organização da equipe:** um PBI por integrante, em janelas sequenciais de dois dias, com revisão cruzada e passagem de bastão entre os responsáveis.

**Papéis planejados:**

| Integrante | Papel/foco |
|---|---|
| I1 — João Victor | Scrum Master, arquitetura e DevOps |
| I2 — Neto | Product Owner, testes e documentação |
| I3 — Carlos | Backend: domínio, persistência e estudos |
| I4 — João Roberto | Backend: usuários, segurança e autorização |
| I5 — Johnattan | Frontend React: autenticação e integração |
| I6 — Paulo | Frontend React: estudos e protótipos |
| I7 — Julio | Mobile, protótipos e testes |

As atribuições acima reproduzem o planejamento. Não representam uma confirmação individual de autoria das tasks executadas.

**Burndown:** Average burndown 11; Remaining Work inicial aproximado de 144 e final igual a zero. O gráfico registra o período de 10/11 a 23/11/2026.

![Burndown da Sprint 3](../../docs/sprint3/burndown-final.png)

**Análise:** o trabalho restante diminuiu ao longo do período e chegou a zero na data final exibida. O planejamento previa 146 horas em 49 tasks; o valor aproximado de 144 no primeiro ponto do gráfico é uma leitura visual e não substitui a estimativa planejada.

**Revisão e retrospectiva:** os documentos disponíveis registram o checkpoint de 17/11 e as evidências técnicas da sprint. Não foram disponibilizadas anotações da Review e Retrospectiva final; por isso, decisões e ações específicas dessa reunião não são atribuídas à equipe neste relatório.

**Melhoria de processo:** a passagem de bastão foi formalizada como prática de acompanhamento entre os PBIs, com transmissão do estado das entregas, pendências e orientações para o próximo responsável. Essa prática foi mantida no planejamento da Sprint 4.

Documentos:
- [Planejamento da Sprint 3](../../docs/sprint3/Planejamento_da_Sprint_3_ClinicalStudyPB_v2.md)
- [Processo de desenvolvimento da Sprint 3](../../docs/sprint3/processo-de-desenvolvimento-sprint3.md)
- [Checkpoint de 17/11](../../docs/sprint3/checkpoint-17-11.md)

### 7.2 Sprint 4 — Aplicativo, painel e relatórios

**Período planejado:** 24/11 a 07/12/2026.

**Período efetivo registrado:** 24/11 a 10/12/2026, após prorrogação da sprint.

**Backlog:** 7 PBIs, 49 tasks e 146 horas planejadas.

| PBI | Entrega | Responsável planejado | Tasks |
|---|---|---|---|
| PBI-26 | Confirmação e reagendamento no app (RF19) | I7 | T122–T128 |
| PBI-27 | Atendimento de reagendamentos na web (RF19) | I4 | T129–T135 |
| PBI-28 | Pedido e efetivação da retirada (RF20) | I5 | T136–T142 |
| PBI-29 | Painel do estudo (RF21) | I6 | T143–T149 |
| PBI-30 | Relatório de recrutamento (RF22) | I3 | T150–T156 |
| PBI-31 | Qualidade, regressão e preparação da Release 2 | I1 | T157–T163 |
| PBI-32 | Planejamento, acompanhamento e entrega da Release 2 | I2 | T164–T170 |

**Organização da equipe:** foi mantida a sequência de PBIs, com passagens de bastão, revisão cruzada e checkpoint previsto no planejamento.

**Papéis planejados:** os focos dos integrantes seguiram a distribuição definida na organização da equipe da Sprint 3, com as responsabilidades específicas de cada PBI registradas no planejamento da Sprint 4.

**Burndown:** Average burndown 9; Remaining Work inicial aproximado de 140 e final igual a zero. O gráfico registra o período de 24/11 a 10/12/2026.

![Burndown da Sprint 4](../../docs/sprint4/burndown-final.png)

**Análise:** o trabalho restante diminuiu ao longo do período e chegou a zero em 10/12/2026. O prazo originalmente planejado era 07/12; o encerramento efetivo foi prorrogado até 10/12.

O gráfico também apresenta "Completed 0%", apesar de Remaining Work chegar a zero. O percentual foi preservado como exibido, sem ser interpretado como taxa efetiva de conclusão.

**Revisão e retrospectiva:** os resultados técnicos e os problemas conhecidos estão registrados no relatório de testes e na passagem de bastão do PBI-31 para o PBI-32. Não foram disponibilizadas anotações da Review e Retrospectiva final, portanto não são atribuídas decisões específicas à reunião.

Documentos:
- [Planejamento da Sprint 4](../../docs/sprint4/Planejamento_Sprint_4_ClinicalStudyPB.md)
- [Processo de desenvolvimento da Sprint 4](../../docs/sprint4/processo-de-desenvolvimento-sprint4.md)
- [Passagem de bastão do PBI-31 para o PBI-32](../../docs/sprint4/bastao-pbi-31.md)

### 7.3 Contribuições da equipe

As tabelas de PBIs apresentam os responsáveis planejados para cada entrega. A confirmação das contribuições efetivas de cada integrante depende da validação dos históricos do Azure Boards e do GitHub com os próprios integrantes.

Não foram atribuídas contribuições individuais além das responsabilidades registradas nos planejamentos.

## 8. Documentos de referência

- [README principal](../../README.md)
- [Planejamento da Sprint 3](../../docs/sprint3/Planejamento_da_Sprint_3_ClinicalStudyPB_v2.md)
- [Planejamento da Sprint 4](../../docs/sprint4/Planejamento_Sprint_4_ClinicalStudyPB.md)
- [Processo de desenvolvimento da Sprint 3](../../docs/sprint3/processo-de-desenvolvimento-sprint3.md)
- [Processo de desenvolvimento da Sprint 4](../../docs/sprint4/processo-de-desenvolvimento-sprint4.md)
- [Relatório de testes da Release 2](../../docs/testes/release2.md)
- [Diagramas da Release 2](../../docs/diagramas/)
- [OpenAPI da Sprint 3](../../docs/api/openapi-sprint3.yaml)
- [OpenAPI da Sprint 4](../../docs/api/openapi-sprint4.yaml)
- [Release 1](../release1/README.md)
