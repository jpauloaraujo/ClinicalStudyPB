# Testes da T123: contrato OpenAPI do RF19 no app

> Plano: [T123-plano-de-implementacao](../design/sprint4/T123-plano-de-implementacao.md) · Guia: [T123](../design/sprint4/T123-contrato-openapi-do-rf19-no-app.md)
> Branch: `feat/task123-contrato-openapi-rf19-app`, criada de `origin/develop` (`b3cad0f`) em uma worktree separada (`ClinicalStudyPB-T123`), porque a pasta principal tinha trabalho não commitado da T122.
> Regra seguida: nenhum teste é excluído nem alterado para passar; toda falha é registrada aqui **antes** de qualquer correção.

**Situação em 30/11/2026:** implementação concluída e verificada localmente (seção 4.2); faltam commit, PR e CI do GitHub.

## 1. Falhas registradas

### D-T123-01 · App: tempo esgotado na linha de base (30/11/2026)

- **Quando:** linha de base, antes de qualquer mudança no app. `npm test` em `mobile/ClinicalStudyPB`.
- **Resultado:** 17 suítes passaram e 1 falhou; 210 testes passaram e 1 falhou.
- **Teste:** `componentes base › Carregando expõe o texto acessível` (`src/components/__tests__/componentes.test.tsx`).
- **Mensagem:** `thrown: "Exceeded timeout of 5000 ms for a test.`
- **Hipótese, ainda não confirmada:** máquina sobrecarregada (instalação de dependências e Maven na mesma janela).

### D-T123-02 · Web: tempos esgotados na linha de base (30/11/2026)

- **Quando:** linha de base, antes de qualquer mudança na web. `npm test` em `web/ClinicalStudyPB`, logo depois do app, com um `mvnw test` em parte do mesmo intervalo.
- **Resultado:** 13 arquivos falharam e 14 passaram; 318 testes passaram e 19 falharam; 1 erro não tratado.
- **Mensagens:** 18 vezes `Error: Test timed out in 5000ms.`; 1 vez `AssertionError: expected [ Array(2) ] to have a length of 1 but got 2`; erro não tratado `[vitest-pool]: Failed to start forks worker` (`IndicadorEstado.test.tsx`), causado por `Timeout waiting for worker to respond`.
- **Arquivos com falha:** `mocks.test.tsx`, `EstudoDetalhePage`, `AbaCandidatos`, `AbaParticipantes`, `AbaAgenda`, `AgendamentoParticipantePage`, `AreaAcoesParticipante`, `DesfechoRegistrado`, `DialogoDesfecho`, `FichaParticipantePage`, `FichaCandidatoPage`, `SecaoConsentimento` e `SecaoInclusao`.
- **Hipótese, ainda não confirmada:** a mesma de D-T123-01. A asserção pode ser efeito de um teste anterior interrompido pelo tempo, o que também precisa ser confirmado.

### D-T123-03 · App: tipos gerados desatualizados desde antes da T123 (30/11/2026)

- **Quando:** P5, em `npm run api:tipos`. O plano (seção 8, passo 3) esperava que `schema.d.ts` e `schema-sprint3.d.ts` não mudassem.
- **Resultado:** no app, `schema-sprint3.d.ts` muda (436 linhas a mais e 11 a menos, sem contar fim de linha) e `schema.d.ts` ganha o campo `situacao` (5 linhas). Na web, a diferença é só de fim de linha.
- **Causa, confirmada no histórico do Git:** o último commit do `schema-sprint3.d.ts` do app é `7851e42` (T115, 21/11). O YAML mudou depois, até `6879861` (T104, 23/11), que regenerou só o da web. Faltam no app os caminhos e schemas da retirada e do vínculo da conta. Os YAML das Sprints 2 e 3 não foram alterados pela T123.
- **Defeito do teste ou do código:** de nenhum dos dois. É um arquivo gerado desatualizado; a expectativa do plano estava errada. O CI não confere os tipos gerados.
- **Decisão:** os quatro arquivos antigos foram restaurados, para o PR conter só a T123. **Continua aberto:** atualizar os tipos do app em uma mudança própria, com `typecheck` e testes. Até lá, `npm run api:tipos` volta a produzir essa diferença: não incluí-la no commit da T123.

### D-T123-04 · Verificação final interrompida por falta de memória (30/11/2026)

- **Quando:** P6, verificação completa em segundo plano (backend, depois app e web, em sequência).
- **O que ocorreu:** o Claude Code encerrou o comando porque o sistema estava com pouca memória. O Maven e o processo de teste continuaram rodando (0,7 GB livres de 7,7 GB) e foram encerrados manualmente, depois de conferido que eram desta worktree.
- **Efeito no log:** `BUILD FAILURE`, com `The forked VM terminated without properly saying goodbye` e código de saída -1, durante `MeIsolamentoEndpointTest`. A causa é o encerramento manual; não é falha de asserção.
- **Estado:** a verificação **não foi repetida**.

## 2. Linha de base

| Verificação (antes da T123) | Resultado |
|---|---|
| Contratos das Sprints 2 e 3 | 61 testes (3 e 58), 0 falhas |
| App: `lint` e `typecheck` | Concluídos sem erro |
| App: `npm test` | 210 passaram, 1 falhou (D-T123-01) |
| Web: `lint` e `build` | Concluídos sem erro |
| Web: `npm test` | 318 passaram, 19 falharam e 1 erro (D-T123-02) |
| Suíte completa do backend | Não executada |

## 3. Execuções durante a implementação

| Etapa | Resultado | Leitura |
|---|---|---|
| Prova do `$ref` externo (P0), no scratchpad | `MinhaVisitaResponse` e `SituacaoVisita` entram em `components.schemas` | Plano B dispensado |
| Fase vermelha (P3), sem o YAML | 80 testes: 17 erros, todos `NoSuchFileException` do `openapi-sprint4.yaml`; 1 ignorado | Falha **esperada**. Passaram os 61 antigos, já com o regex novo, e o CT-11, que não lê o YAML |
| Com o YAML (P4) | 80 testes, 0 falhas, 0 erros, 1 ignorado (CT-10) | 58 da Sprint 3, 19 da Sprint 4 e 3 da Sprint 2 |

### Prova de que os testes detectam defeitos

Como a classe nova passou na primeira execução com o YAML, quatro defeitos foram introduzidos de propósito, juntos, em uma execução só da classe: 22 casos, **9 falhas**. Os arquivos foram restaurados e conferidos byte a byte (`cmp`).

| Defeito temporário | Detectado por |
|---|---|
| Ordem dos códigos trocada na confirmação | CT-04 |
| `$ref` externo para um schema inexistente | CT-05 (e CT-03) |
| Descrição divergente no schema `Erro` | CT-06 |
| Operação já publicada, incluída no catálogo como pendente | CT-11 (e CT-01, CT-03, CT-04 e CT-08, porque ela não está no YAML) |

O CT-09 e o CT-10 **não** foram provados assim: ainda não existe endpoint da Sprint 4 na API.

## 4. Verificação final

### 4.1 Primeira tentativa (interrompida)

Backend interrompido (D-T123-04), com 54 classes concluídas, 659 testes e nenhuma falha até ali. Cobertura não medida; app e web não executados. A geração de tipos já tinha sido concluída nos dois projetos, com `schema-sprint4.d.ts` igual nos dois.

### 4.2 Segunda execução: jobs do CI reproduzidos localmente (30/11/2026)

Pedida depois da interrupção. Comandos do `.github/workflows/ci.yml`, um por vez e em primeiro plano. Memória livre no início: 0,7 GB de 7,7 GB. Nenhum código nem teste foi alterado entre as duas tentativas.

| Job do CI | Passo | Resultado |
|---|---|---|
| Backend (Java 21 + Maven) | `mvnw -B verify -Djacoco.haltOnFailure=true` (H2) | ✅ 992 testes, 0 falhas, 0 erros, 1 ignorado (CT-10); cobertura mínima atendida |
| idem | Cobertura de linhas de `domain` e `service`, calculada do `jacoco.csv` | ✅ 1190 de 1196 (99,5%) |
| Backend (testes no PostgreSQL) | `mvnw -B test` com as variáveis `SPRING_DATASOURCE_*` | ✅ 992 testes, 0 falhas, 0 erros, 1 ignorado |
| Web (React + Vite) | `npm run lint` | ✅ sem erro |
| idem | `npm test` | ✅ 28 arquivos, 345 testes, 0 falhas (79 s) |
| idem | `npm run build` | ✅ concluído |
| Mobile (Expo) | `npm run lint` | ✅ sem erro |
| idem | `npm run typecheck` | ✅ sem erro |
| idem | `npm test` | ✅ 18 suítes, 211 testes, 0 falhas (22 s) |
| E2E (Playwright) | não executado | ⬜ As portas 8081 e 5173 estavam ocupadas pelo ambiente local; a T123 não muda código de execução |
| Ambiente Docker (T67) | **não executado, de propósito** | ⬜ O job termina em `docker compose down -v`, que apaga o volume; o banco local é a base prevista como evidência da T122 |

O PostgreSQL foi um container `postgres:16` descartável (`t123-pg-teste`, porta 55432, sem volume nomeado), removido ao fim. O log não mostra conexão com o banco local da porta 5433. Os containers do projeto não foram parados.

**Diferenças em relação ao CI:** JDK 23 local (o CI usa Java 21), Node 24 (o CI usa 22), Windows (o CI usa Linux) e sem repetir o `npm ci`, feito na linha de base. O CI do GitHub **não foi executado**: ainda não há commit, push nem PR.

### 4.3 Encerramento das falhas

| ID | Estado | Base |
|---|---|---|
| D-T123-01 | Fechado: não se reproduziu | 211 de 211, em 22 s contra 235 s na linha de base |
| D-T123-02 | Fechado: não se reproduziu | 345 de 345, em 79 s contra 298 s, sem tempo esgotado, asserção falha ou erro de processo |
| D-T123-03 | **Aberto** | Tipos antigos do app seguem desatualizados |
| D-T123-04 | Fechado | O `verify` terminou com `BUILD SUCCESS` |

Para D-T123-01 e 02, passar sem mudança de código e em muito menos tempo é compatível com a sobrecarga da primeira execução. A causa não foi isolada em um experimento, e os testes podem voltar a estourar os 5 s em uma máquina carregada.

## 5. Alterações da T123 (rastreabilidade)

Caminhos relativos à raiz. `…` = `backend/ClinicalStudyPB/src/test/java/UEPB/ESWII/ClinicalStudyPB`.

| Arquivo | Tipo | O que mudou | RQ |
|---|---|---|---|
| `docs/api/openapi-sprint4.yaml` | novo | Três operações, schemas do pedido, `Erro`, `$ref` para `MinhaVisitaResponse` | 01 a 06 |
| `…/support/ContratoOpenApi.java` | novo | Leitura de contrato: `$ref` local e externo, `allOf`, operações da API | 09 |
| `…/ContratoOpenApiSprint4Test.java` | novo | Catálogo de operações e CT-01 a CT-11 | 01 a 06, 08, 09 |
| `…/ContratoOpenApiSprint3Test.java` | alterado | Regex de `me/` restrito; `SPRINT3` visível no pacote, para o CT-02 | 08 |
| `mobile/ClinicalStudyPB/package.json` e `web/ClinicalStudyPB/package.json` | alterados | `api:tipos` gera também `schema-sprint4.d.ts` | 10 |
| `schema-sprint4.d.ts` (app e web) | novos | Gerados, sem edição manual | 10 |
| `mobile/ClinicalStudyPB/README.md` | alterado | Linha do `api:tipos` | 10 |
| `docs/design/sprint4/` | alterado e novo | Plano; situação ✅ no guia da task e no README da sprint | nenhum |

## 6. Matriz RQ × teste

| RQ | Evidência | Estado |
|---|---|---|
| 01 | CT-01, CT-05, CT-06 | ✅ |
| 02, 03 | CT-01, CT-03, CT-08 | ✅ |
| 04 | CT-01, CT-03, CT-08 e `listaDosPedidosDocumentaAOrdem` | ✅ |
| 05 | CT-07 (dois casos) | ✅ |
| 06 | CT-04 | ✅ |
| 07 | Passa para a T125; o teste da Sprint 3 continua verde | ➡️ T125 |
| 08 | CT-02 e a suíte da Sprint 3 | ✅ |
| 09 | CT-01 a CT-11; CT-10 com `@Disabled("T125")` | ✅ |
| 10 | Tipos gerados; `typecheck` do app e `build` da web concluídos depois da geração (seção 4.2) | ✅ |

## 7. Diferenças em relação ao plano

| Plano | O que foi feito | Motivo |
|---|---|---|
| Registrar falhas também em `registro-de-defeitos.md` | Registro só neste documento | O registro geral e a rastreabilidade **nunca** vão na branch de uma task |
| Branch na pasta principal | Worktree separada | Havia trabalho não commitado da T122 |
| Tipos antigos inalterados no passo 3 | Mudaram no app e foram restaurados | D-T123-03 |
| Teste só do conjunto de respostas | O CT-03 confere também o schema de sucesso, e o CT-08, o corpo | Cobrir os RQ-02 a 04 |
| `ContratoOpenApi` sem acesso à raiz | Método `raiz()` | O CT-06 confere versão e `bearerAuth` |

## 8. Pendências

| # | Pendência | Onde resolver |
|---|---|---|
| 1 | Commit, PR para a `develop` e CI do GitHub, incluindo os jobs de E2E e Docker | Quando solicitado |
| 2 | Levar D-T123-01 a 04 para o registro de defeitos e a rastreabilidade geral | Branch própria de documentação |
| 3 | Atualizar os tipos antigos do app (D-T123-03) | Mudança própria |
| 4 | Itens H1 a H5 da seção 7 do plano | T125 |
