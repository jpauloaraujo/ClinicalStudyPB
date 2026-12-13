# Execução em clone limpo · Release 2 (T161)

**Resultado: parcial.** Os testes das três camadas passaram a partir de um clone novo. A subida do sistema com Docker Compose **não foi executada**.

| Item | Registro |
|---|---|
| Data | 12/12/2026 |
| Código | Clone novo da `develop`, commit `4f6c280` |
| Ambiente | Windows 11, Java 21.0.5, Node 24.14.0, Python 3.12.2 |
| Limitação | A máquina **não é limpa** (ferramentas já instaladas). O clone era novo, e Maven (`maven.repo.local`) e npm começaram com cache vazio |

## Passos executados

| Passo | Comando | Resultado |
|---|---|---|
| Backend | `.\mvnw.cmd -B verify` | 1.700 testes, 0 falhas, meta de cobertura atendida (226 s) |
| Web | `npm ci`, `npm run lint`, `npm test`, `npm run build` | Sem erros; 467 testes |
| App | `npm ci`, `npm run lint`, `npm run typecheck`, `npm test` | Sem erros; 397 testes |
| Arquivos sensíveis | Busca por `.env` e `application-dev.properties` versionados | Nenhum |

## Falhas encontradas

| Passo | Causa | Como contornar |
|---|---|---|
| `./mvnw` no **Git Bash do Windows** | O wrapper não conseguiu gravar o download do Maven (`wget: Failed to fetch`) | No Windows, usar `.\mvnw.cmd` no PowerShell, como o README indica |
| Docker Desktop | Não iniciou: erro ao remover o arquivo de socket `%LOCALAPPDATA%\Docker\run\dockerInference`. É um problema desta máquina, não do projeto | Pendente |

## Não executado

| Requisito | O que falta |
|---|---|
| RQ-T161-02 | Docker Compose, banco, execução do backend e da web, app no emulador e login com cada perfil |
| RQ-T161-05 | Comandos em Linux ou macOS |
| RQ-T161-10 | Repetição em outro clone |

O job "Ambiente Docker" do CI passou em `a7b5936`, o que cobre a subida dos contêineres, mas não substitui o teste de uma pessoa seguindo o README.
