# Testes da T122 · Modelo e migration da confirmação e dos pedidos do participante

> Executados em 30/11/2026, na branch `feat/task122-modelo-migration-pedidos-participante`, criada a partir de `origin/develop` (`b3cad0f`). Casos e matriz de requisitos: [plano da T122](../design/sprint4/T122-plano-de-implementacao.md). Máquina local com JDK 23 (o CI e o Docker usam Java 21).

## 1. Resultado

| Execução | Banco | Testes | Falhas | Erros |
|---|---|---|---|---|
| Linha de base, antes de qualquer alteração (`mvnw test`) | H2 | 973 | 0 | 0 |
| Só os testes da T122 e de migration | H2 | 39 | 0 | 0 |
| Suíte completa (`mvnw verify -Djacoco.haltOnFailure=true`) | H2 | 1009 | 0 | 0 |
| Suíte completa (`mvnw test`) | PostgreSQL 16 descartável (`postgres:16-alpine`, porta 5434; o CI usa `postgres:16`) | 1009 | 0 | 0 |

- Os 36 testes novos são 35 de `SolicitacaoParticipanteRepositoryTest` (contando cada caso parametrizado) e 1 de `MigracaoSeguraTest` (CT-15).
- Cobertura de linhas do código de negócio (domínio e serviços): **99,5%** (1220 de 1226).
- **Nenhum teste falhou** durante a implementação; por isso não há defeito `D-T122-NN`.
- Estes resultados são locais. O resultado do CI fica registrado no Pull Request.

## 2. O que cada classe cobre

| Classe | Casos do plano |
|---|---|
| `SolicitacaoParticipanteRepositoryTest` (novo) | CT-01 a CT-13 e CT-16, mais o preenchimento de `criadoEm` e a conferência de que a linha base dos casos negativos é válida |
| `MigracaoSeguraTest` (alterado) | CT-14 (passou a conferir a tabela nova) e CT-15 (novo) |

Nos casos negativos, o teste confere o **nome da constraint** ou da coluna na causa do erro, para não passar por outra violação. No CT-05 da situação, a data de resposta é preenchida junto, porque uma situação desconhecida sem data também violaria `chk_solicitacoes_resposta`.

**Limites:**

- `MigracaoSeguraTest` usa um endereço H2 fixo: **CT-14 e CT-15 não rodam no PostgreSQL**, nem no CI. No PostgreSQL, o banco vazio é coberto pela suíte no banco descartável e o banco populado, pelo CT-17.
- O CT-16 não prova que o bloqueio serializa transações concorrentes. Essa prova é da T124 e da T130.

## 3. CT-17 · RQ-T122-12: banco populado pela Sprint 3

Volume local `clinicalstudypb_dados-postgres`, PostgreSQL 16.15, migrado pela aplicação anterior até `6.24.1`. Backup com `pg_dump -Fc` antes de tudo, guardado fora do repositório. Comando: `docker compose up --build -d --wait`, só depois de a suíte passar nos dois bancos.

| Item | Antes | Depois |
|---|---|---|
| Última versão do Flyway | 6.24.1 | **7.26.1** (`success = true`, 251 ms) |
| `usuarios` / `estudos` / `candidatos` | 9 / 10 / 16 | 9 / 10 / 16 |
| `participacoes` / `visitas_agendadas` | 10 / 10 | 10 / 10 |
| `retiradas_participacao` / `resultados_atividade` | 1 / 2 | 1 / 2 |
| Hash (MD5) de todas as colunas antigas das visitas | `fc486fa3290a8f3499799718875363e0` | `fc486fa3290a8f3499799718875363e0` |
| Visitas com `presenca_confirmada_em` | coluna inexistente | 0 de 10 |
| Linhas em `solicitacoes_participante` | tabela inexistente | 0 |

`\d solicitacoes_participante` mostrou a chave primária, os três índices, os quatro `CHECK`s e as três chaves estrangeiras com `ON DELETE RESTRICT`. O backend subiu com `ddl-auto=validate`. Depois de um reinício, o Flyway informou o esquema atualizado, e o login de participante, `/api/me/estudos`, `/api/me/visitas/proximas`, `/api/me/visitas/historico`, o Swagger, a web e o Expo responderam 200.

## 4. Observação de ambiente: subida lenta do backend

No Docker local, a subida do backend, que antes da T122 levou 14 s, levou 118 s, 78 s e 238 s nas três medições feitas depois. Na última, o container ficou `unhealthy` por passar do prazo do healthcheck e voltou a `healthy` sozinho, sem reinício automático nem falta de memória no container.

- A máquina tinha de 0,6 a 0,7 GB de RAM livre, de 7,7 GB, com 1,5 GB em memória comprimida.
- Com o **mesmo código** (já com a T122), o primeiro contexto de teste subiu em 100 s na suíte H2 e em 16 s na suíte PostgreSQL seguinte. Antes da T122, na linha de base H2, foram 33 s.
- Sem migration pendente, a subida continuou lenta, e o tempo da JVM antes do início do Spring também cresceu.

**Conclusão:** os indícios apontam para falta de memória na máquina, e não para a T122. Não foi feita comparação direta no Docker com a imagem anterior, que já havia sido substituída. Conferir o tempo do job `Ambiente Docker` no CI.
