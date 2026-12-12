
# Release 2 — ClinicalStudyPB

Sistema de Gestão de Estudos Clínicos (Engenharia de Software II, UEPB, 2026.2). Todos os dados utilizados são fictícios.

## 1. Objetivo e sprints abrangidas

| Item | Definição |
|---|---|
| **Objetivo** | Entregar o acompanhamento dos participantes, o aplicativo do participante e os recursos de monitoramento dos estudos clínicos. |
| **Sprints** | Sprint 3 (10/11 a 23/11/2026) e Sprint 4 (24/11 a 10/12/2026, prorrogada). |
| **Requisitos** | RF12 a RF22, mantendo as funcionalidades RF01 a RF11 da Release 1. |
| **Tag** | `release2` — criação condicionada à confirmação da versão final. |
| **README principal** | [README do projeto](../../README.md). |
| **Execução** | `docker compose up --build -d --wait`. Consulte as instruções completas no README principal. |
| **Dados** | Somente dados fictícios de demonstração. |

A Release 2 amplia o sistema com o acompanhamento de visitas e resultados, o aplicativo do participante, a retirada voluntária, o painel de indicadores e os relatórios de recrutamento.

## 2. Situação dos requisitos

A tabela apresenta a situação funcional dos requisitos RF12 a RF22, considerando a implementação e as evidências de validação disponíveis.

| RF | Requisito | Situação | Observação |
|---|---|---|---|
| RF12 | Agendamento e reagendamento de visitas e agenda do estudo | Concluído | Sprint 3; agenda, agendamento e reagendamento disponíveis na web. |
| RF13 | Registro do desfecho da visita (realizada, ausente ou cancelada) | Concluído | Sprint 3; existe uma falha em um cenário E2E de regressão. |
| RF14 | Registro e consulta de resultados fictícios das avaliações | Concluído | Sprint 3; registro, edição e consulta dos resultados. |
| RF15 | Histórico do participante e acompanhamento das visitas | Concluído | Sprint 3; histórico e acompanhamento disponíveis. |
| RF16 | Retirada de participante e cancelamento das visitas futuras | Concluído | Sprint 3; retirada e histórico do participante. |
| RF17 | Vínculo da conta, meus estudos e detalhes no aplicativo | Parcial na validação | Funcionalidade implementada; execução E2E mobile pendente. |
| RF18 | Próximas visitas e histórico de comparecimento no aplicativo | Parcial na validação | Funcionalidade implementada; execução E2E mobile pendente. |
| RF19 | Confirmação de presença e pedidos de reagendamento | Parcial na validação | Funcionalidade implementada; execução E2E mobile pendente. |
| RF20 | Pedido de retirada voluntária e efetivação pelo coordenador | Parcial na validação | Funcionalidade implementada; execução E2E mobile pendente. |
| RF21 | Painel de indicadores do estudo e visão geral | Concluído | Sprint 4; indicadores e visão geral disponíveis na web. |
| RF22 | Relatórios de recrutamento e acompanhamento | Concluído | Sprint 4; relatório em tela, exportação CSV e impressão. |

Os requisitos RF01 a RF11 permanecem implementados conforme a Release 1. Os testes de regressão correspondentes estão contemplados no relatório de testes da Release 2.

**Observação sobre os requisitos parciais:** RF17 a RF20 possuem implementação e testes de componentes, mas a validação integrada do aplicativo por meio do Maestro não foi concluída com sucesso. Por isso, não são apresentados como integralmente validados.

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

A validação automatizada integrada no emulador ainda possui pendência registrada no relatório de testes.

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

Os resultados foram consolidados em 10/12/2026 no documento [Relatório de Testes da Release 2](../../docs/testes/release2.md).

| Suíte | Resultado |
|---|---:|
| Backend — H2 | 1.700 aprovados |
| Backend — PostgreSQL | 1.700 aprovados |
| Web — Vitest | 467 aprovados |
| Mobile — Jest | 397 aprovados |
| E2E Web — Playwright | 53 aprovados e 1 falha |
| E2E Mobile — Maestro | Não executado com sucesso |

Os testes de backend em H2 e PostgreSQL representam a mesma suíte em ambientes diferentes e não devem ser somados como casos únicos.

**Total de casos únicos contabilizados:** 2.618, sendo 2.617 aprovados e 1 reprovado.

### Cobertura

| Indicador | Resultado | Meta |
|---|---:|---:|
| Cobertura de linhas do código de negócio do backend | 99,6% (1.889/1.896) | 80% |

A cobertura do backend superou a meta mínima estabelecida para o projeto.

### Situação da integração contínua

Os jobs de backend, PostgreSQL, web, mobile e ambiente Docker foram aprovados na execução registrada.

Entretanto:

- O E2E Web apresentou uma falha no cenário de desfecho de visita (RF13).
- O workflow E2E Mobile não conseguiu executar o fluxo Maestro por erro na resolução do caminho do arquivo.

Portanto, a regressão completa da Release 2 não deve ser declarada integralmente aprovada.

## 6. Problemas conhecidos e pendências

| Identificador | Problema | Impacto | Situação registrada |
|---|---|---|---|
| D-S4-01 | Falha no cenário E2E de desfecho de visita | Um cenário de RF13 não passa | Pendente de correção e nova execução |
| D-S4-02 | Workflow Maestro não executa o fluxo mobile | Não há evidência de aprovação do E2E mobile | Pendente de ajuste e nova execução |

As evidências e orientações de correção estão no [relatório de testes](../../docs/testes/release2.md) e na [triagem de defeitos T162](../../docs/design/sprint4/T162-triagem-e-correcao-de-defeitos-da-release-2.md).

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
| I1 | Scrum Master, arquitetura e DevOps |
| I2 | Product Owner, testes e documentação |
| I3 | Backend: domínio, persistência e estudos |
| I4 | Backend: usuários, segurança e autorização |
| I5 | Frontend React: autenticação e integração |
| I6 | Frontend React: estudos e protótipos |
| I7 | Mobile, protótipos e testes |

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
