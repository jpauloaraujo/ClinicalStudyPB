
# Arquitetura da Release 2

Visão geral da arquitetura do ClinicalStudyPB ao final da Release 2, contemplando as Sprints 1 a 4, os módulos web e mobile, a API REST, a persistência e a integração contínua.

## 1. Visão geral dos componentes

```mermaid
flowchart TB
    subgraph CLIENTES["Camada de apresentação"]
        WEB["Aplicação Web<br/>React 19 + TypeScript + Vite<br/>Administrador, Pesquisador e Coordenador"]
        MOBILE["Aplicativo Mobile<br/>React Native + Expo<br/>Participante"]
    end

    subgraph CONTRATO["Contrato e integração"]
        API["API REST<br/>OpenAPI 3"]
        YAML2["openapi-sprint2.yaml"]
        YAML3["openapi-sprint3.yaml"]
        YAML4["openapi-sprint4.yaml"]
        TYPES["Tipos TypeScript gerados<br/>schema-sprint3.d.ts<br/>schema-sprint4.d.ts"]
        MSW["Mock Service Worker<br/>uso em desenvolvimento e testes"]
    end

    subgraph BACKEND["Backend — Java 21 + Spring Boot"]
        AUTH["Autenticação e autorização<br/>JWT + RBAC + @PreAuthorize"]
        CTRL["Controllers REST<br/>/api/..."]
        SERVICES["Services<br/>regras de negócio e transações"]
        DOMAIN["Domínio<br/>entidades, enums e regras"]
        REPO["Repositórios<br/>Spring Data JPA"]
        AUTH --> CTRL
        CTRL --> SERVICES
        SERVICES --> DOMAIN
        SERVICES --> REPO
    end

    DB[("PostgreSQL 16<br/>persistência relacional")]
    MIG["Flyway<br/>migrations V1 a V7"]
    
    WEB -->|"HTTPS + Bearer JWT"| API
    MOBILE -->|"HTTPS + Bearer JWT"| API
    API --> AUTH

    YAML2 --> API
    YAML3 --> API
    YAML4 --> API
    YAML3 --> TYPES
    YAML4 --> TYPES
    TYPES --> WEB
    TYPES --> MOBILE
    MSW -.-> WEB

    REPO --> DB
    MIG --> DB

    subgraph CI["Integração contínua — GitHub Actions"]
        CI1["Backend<br/>Maven + testes + JaCoCo"]
        CI2["Backend com PostgreSQL<br/>integração e migrations"]
        CI3["Web<br/>lint + Vitest + build"]
        CI4["E2E Web<br/>Playwright"]
        CI5["Mobile<br/>lint + verificação de tipos"]
        CI6["Ambiente Docker<br/>backend + web + banco"]
    end

    CI1 -.-> BACKEND
    CI2 -.-> DB
    CI3 -.-> WEB
    CI4 -.-> WEB
    CI4 -.-> BACKEND
    CI5 -.-> MOBILE
    CI6 -.-> DB
```

## 2. Responsabilidade das camadas

| Camada | Responsabilidade |
|---|---|
| Web | Interface da equipe do estudo: administração, planejamento, recrutamento, acompanhamento, painel e relatórios. |
| Mobile | Interface do participante: consulta de estudos e visitas, confirmação de presença, pedido de reagendamento e pedido de retirada. |
| API REST | Comunicação entre os clientes e o backend, com contrato documentado em OpenAPI 3. |
| Controllers | Receber requisições HTTP, validar dados de entrada, aplicar autorização e encaminhar operações aos serviços. |
| Services | Executar regras de negócio, coordenar operações e controlar transações. |
| Domínio | Representar entidades, enums, estados e regras de negócio do sistema. |
| Repositórios | Persistir e consultar entidades usando Spring Data JPA. |
| PostgreSQL | Armazenar usuários, estudos, candidatos, participações, visitas, resultados e solicitações. |
| Flyway | Controlar a evolução do banco por migrations versionadas. |

## 3. Módulos funcionais

| Módulo | Requisitos | Principais responsabilidades |
|---|---|---|
| Acesso e estudos | RF01–RF04 | Usuários, autenticação, autorização e cadastro de estudos. |
| Planejamento | RF05–RF07 | Critérios, visitas previstas, atividades e estados do estudo. |
| Recrutamento | RF08–RF11 | Candidatos, elegibilidade, consentimento e inclusão. |
| Acompanhamento | RF12–RF16 | Agendamento, desfecho, resultados, histórico e retirada. |
| Aplicativo do participante | RF17–RF20 | Estudos, visitas, confirmação de presença e solicitações. |
| Gestão e relatórios | RF21–RF22 | Indicadores do estudo e relatórios de recrutamento e acompanhamento. |

## 4. Segurança e autorização

A API utiliza autenticação por JWT e autorização baseada nos perfis do sistema.

- Administrador: gerenciamento de usuários.
- Pesquisador: planejamento, consulta de dados, registro de resultados e consulta de indicadores e relatórios.
- Coordenador: recrutamento, agendamento, desfechos, retirada e atendimento das solicitações.
- Participante: acesso restrito aos próprios dados pelo aplicativo.

As permissões são aplicadas nos controllers por meio de `@PreAuthorize` e das constantes da classe `security/Permissoes`.

Respostas de segurança:
- `401`: usuário não autenticado ou token inválido.
- `403`: perfil sem permissão para a operação.

## 5. Persistência e evolução do banco

O PostgreSQL armazena os dados do sistema. O Flyway executa migrations versionadas para criar e alterar as estruturas.

As migrations da Release 2 utilizam a sequência `V7_*`, pois o banco já possuía migrations da Sprint 3 na faixa `V6_*`.

Os dados fictícios de demonstração ficam em scripts repetíveis no diretório `backend/ClinicalStudyPB/src/main/resources/db/demo/` e são carregados pelo perfil `demo`.

## 6. Contrato da API

A API segue o padrão OpenAPI 3 e possui contratos separados por evolução das entregas:

- `docs/api/openapi-sprint2.yaml`
- `docs/api/openapi-sprint3.yaml`
- `docs/api/openapi-sprint4.yaml`

O Swagger UI permite consultar as operações e testar endpoints autenticados utilizando Bearer JWT.

Os tipos utilizados pelos clientes TypeScript são gerados a partir dos contratos OpenAPI.

## 7. Testes e qualidade

A integração contínua é executada pelo GitHub Actions.

| Verificação | Objetivo |
|---|---|
| Testes do backend | Validar regras de negócio, serviços e endpoints. |
| JaCoCo | Medir a cobertura de linhas e ramos do código de negócio. |
| Backend com PostgreSQL | Verificar migrations e consultas no banco real. |
| Vitest | Testar componentes e funcionalidades da aplicação web. |
| Playwright | Executar testes ponta a ponta da aplicação web. |
| Mobile | Verificar lint e tipos do aplicativo. |
| Docker | Validar a inicialização integrada do banco, backend e web. |

O projeto adota meta mínima de 80% de cobertura de linhas do código de negócio do backend, configurada para bloquear o CI quando não atingida.

## 8. Tecnologias principais

| Parte | Tecnologias |
|---|---|
| Backend | Java 21, Spring Boot, Maven, Spring Security, Spring Data JPA |
| Web | React 19, TypeScript, Vite |
| Mobile | React Native, Expo |
| Banco de dados | PostgreSQL 16 |
| Migrações | Flyway |
| Contrato da API | OpenAPI 3, Swagger UI |
| Testes backend | JUnit, Spring Boot Test, JaCoCo |
| Testes web | Vitest, Playwright |
| Integração contínua | GitHub Actions |
| Ambiente integrado | Docker Compose |

## 9. Organização do repositório

```text
ClinicalStudyPB/
├── backend/
│   └── ClinicalStudyPB/
│       └── src/
│           ├── main/java/UEPB/ESWII/ClinicalStudyPB/
│           │   ├── config/
│           │   ├── controller/
│           │   ├── domain/
│           │   ├── repository/
│           │   ├── security/
│           │   └── service/
│           └── main/resources/
│               └── db/
│                   ├── migration/
│                   └── demo/
├── web/
│   └── ClinicalStudyPB/
├── mobile/
│   └── ClinicalStudyPB/
├── docs/
│   ├── api/
│   ├── diagramas/
│   ├── design/
│   ├── sprint3/
│   ├── sprint4/
│   └── testes/
├── releases/
├── scripts/
├── docker-compose.yml
└── .github/
    └── workflows/
```
