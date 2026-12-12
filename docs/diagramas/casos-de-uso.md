
# Casos de uso da Release 2 (RF01 a RF22)

Este diagrama reúne os quatro perfis do sistema e os requisitos funcionais das Sprints 1 a 4. As permissões representam o comportamento implementado nos controllers, por meio de `@PreAuthorize` e das constantes de `security/Permissoes`.

- **Administrador:** gerencia usuários e acessa a autenticação.
- **Pesquisador:** configura estudos, acompanha o recrutamento e a execução, registra resultados e consulta indicadores e relatórios.
- **Coordenador:** executa as operações de recrutamento, agendamento, desfecho e retirada, além de consultar os dados do estudo.
- **Participante:** utiliza o aplicativo mobile para consultar seus estudos e visitas, confirmar presença e enviar solicitações.

```mermaid
flowchart TB
    ADM(["Administrador"])
    PES(["Pesquisador"])
    COO(["Coordenador"])
    PAR(["Participante<br/>aplicativo mobile"])

    subgraph BASE["Módulo A — acesso e estudos"]
        RF01("RF01 Gerenciar usuários")
        RF02("RF02 Autenticação")
        RF03("RF03 Controle de acesso por perfil")
        RF04("RF04 Cadastrar estudos")
    end

    subgraph PLAN["Módulo B — planejamento"]
        RF05("RF05 Critérios de inclusão e exclusão")
        RF06("RF06 Visitas previstas e atividades")
        RF07("RF07 Estados do estudo")
    end

    subgraph RECR["Módulo C — recrutamento"]
        RF08("RF08 Cadastrar candidatos")
        RF09("RF09 Avaliar elegibilidade")
        RF10("RF10 Registrar consentimento")
        RF11("RF11 Incluir participantes")
    end

    subgraph ACOMP["Módulo D — acompanhamento"]
        RF12("RF12 Agendar visitas")
        RF13("RF13 Registrar desfecho da visita")
        RF14("RF14 Registrar resultados das avaliações")
        RF15("RF15 Consultar histórico do participante")
        RF16("RF16 Registrar retirada do participante")
    end

    subgraph APP["Módulo E — aplicativo do participante"]
        RF17("RF17 Consultar estudos")
        RF18("RF18 Consultar próximas visitas e histórico")
        RF19("RF19 Confirmar presença e pedir reagendamento")
        RF20("RF20 Solicitar retirada voluntária")
    end

    subgraph GESTAO["Módulo F — gestão e relatórios"]
        RF21("RF21 Painel do estudo")
        RF22("RF22 Relatório de recrutamento e acompanhamento")
    end

    ADM --> RF01
    ADM --> RF02
    PES --> RF02
    COO --> RF02
    PAR --> RF02

    ADM -.-> RF03
    PES -.-> RF03
    COO -.-> RF03
    PAR -.-> RF03

    PES -->|escreve| RF04
    COO -.->|lê| RF04

    PES -->|escreve| RF05
    COO -.->|lê| RF05
    PES -->|escreve| RF06
    COO -.->|lê| RF06
    PES -->|avança estados| RF07
    COO -.->|lê| RF07

    COO -->|escreve| RF08
    PES -.->|lê| RF08
    COO -->|escreve| RF09
    PES -.->|lê| RF09
    COO -->|escreve| RF10
    PES -.->|lê| RF10
    COO -->|escreve| RF11
    PES -.->|lê| RF11

    COO -->|escreve| RF12
    PES -.->|lê| RF12
    COO -->|escreve| RF13
    PES -.->|lê| RF13
    PES -->|escreve| RF14
    COO -.->|lê| RF14
    PES -.->|lê| RF15
    COO -.->|lê| RF15
    COO -->|escreve| RF16
    PES -.->|lê| RF16

    PAR --> RF17
    PAR --> RF18
    PAR -->|confirma ou solicita| RF19
    PES -.->|consulta| RF19
    COO -->|consulta e atende| RF19
    PAR -->|solicita| RF20
    PES -.->|consulta| RF20
    COO -->|consulta e efetiva| RF20

    PES -.->|consulta| RF21
    COO -.->|consulta| RF21
    PES -.->|consulta| RF22
    COO -.->|consulta| RF22

    RF02 -.-> RF03
    RF07 -.-> RF08
    RF08 --> RF09
    RF09 --> RF11
    RF10 --> RF11
    RF11 --> RF12
    RF12 --> RF13
    RF13 --> RF14
    RF14 --> RF15
    RF17 --> RF18
    RF18 --> RF19
    RF18 --> RF20
    RF19 --> RF21
    RF20 --> RF21
    RF21 --> RF22
```

Legenda:
- Seta cheia: o perfil executa operações de escrita ou solicitações.
- Seta tracejada: o perfil possui acesso de leitura.
- As operações de atendimento e efetivação na web são exclusivas do coordenador.

## Matriz resumida de permissões

| Requisito | Administrador | Pesquisador | Coordenador | Participante |
|---|:---:|:---:|:---:|:---:|
| RF01 — Usuários | Escreve | — | — | — |
| RF02 — Autenticação | Acessa | Acessa | Acessa | Acessa |
| RF03 — Controle de acesso | Conforme perfil | Conforme perfil | Conforme perfil | Conforme perfil |
| RF04 — Estudos | — | Escreve | Lê | — |
| RF05 — Critérios | — | Escreve | Lê | — |
| RF06 — Visitas previstas | — | Escreve | Lê | — |
| RF07 — Estados do estudo | — | Avança | Lê | — |
| RF08 — Candidatos | — | Lê | Escreve | — |
| RF09 — Elegibilidade | — | Lê | Escreve | — |
| RF10 — Consentimento | — | Lê | Escreve | — |
| RF11 — Participantes | — | Lê | Escreve | — |
| RF12 — Agendamento | — | Lê | Escreve | — |
| RF13 — Desfecho | — | Lê | Escreve | — |
| RF14 — Resultados | — | Escreve | Lê | — |
| RF15 — Histórico | — | Lê | Lê | — |
| RF16 — Retirada | — | Lê | Escreve | — |
| RF17 — Estudos do participante | — | — | — | Consulta |
| RF18 — Visitas e histórico mobile | — | — | — | Consulta |
| RF19 — Confirmação e reagendamento | — | Consulta | Consulta e atende | Solicita |
| RF20 — Retirada voluntária | — | Consulta | Consulta e efetiva | Solicita |
| RF21 — Painel | — | Consulta | Consulta | — |
| RF22 — Relatórios | — | Consulta | Consulta | — |

O administrador não possui acesso às operações de estudos, recrutamento e acompanhamento. O participante acessa somente os recursos próprios, identificados pelo token de autenticação.
