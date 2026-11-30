# T122 · Plano de implementação: modelo e migration da confirmação e dos pedidos do participante

> **Sprint 4** · PBI-26 · RF19 · **Estimativa:** 3h · **Prazo no planejamento:** Ter 24/11/2026
> **Plano escrito em:** 30/11/2026 · **Situação:** implementado em 30/11/2026; o Pull Request para a `develop` aguarda CI e revisão ([resultado dos testes](../../testes/testes-t122-modelo-e-migration-dos-pedidos.md)). As seções 2 e 3 descrevem o estado **antes** da implementação
> **Fontes:** [documento da task](T122-modelo-e-migration-da-confirmacao-e-dos-pedidos-do-participante.md) e [convenções da Sprint 4](00-convencoes-e-contrato-compartilhado.md), lidos de `origin/develop` (commit `b3cad0f`). A `main` ainda não tem a pasta `sprint4`, então os links acima só funcionam a partir da `develop`.

## 1. Escopo

**Entra:** migration `V7_26_1`, dois enums, entidade `SolicitacaoParticipante`, três métodos e um campo em `VisitaAgendada`, repositório, testes e diagrama.

**Não entra:** endpoint, DTO, código de erro, regra de negócio (T124), contrato OpenAPI (T123), limpeza da confirmação no reagendamento (T130, RQ-T130-04), dados de demonstração (T128), consultas paginadas, contagens e projeções (T129, T130, T144).

## 2. Pré-condições

| # | Pré-condição | Estado em 30/11 |
|---|---|---|
| E1 | T73 (`visitas_agendadas`) e T109 na base | Atendida: `V6_19_1` e `/api/me` presentes na `main` |
| E2 | Migrations até `V6_24_1` | Atendida no repositório e no banco local |
| E3 | T164: ata do Planning com as respostas do PO | **Sem evidência:** `docs/sprint4/ata-planning-sprint4.md` não está na `develop`. Não bloqueia a T122: os ajustes 5 a 8 (PO) mudam comportamento da T124 em diante, e a regra 5 (retirada nunca recusada) entra em um `CHECK` daqui |
| E4 | Branch a partir de `origin/develop` | A fazer: `feat/task122-modelo-migration-pedidos-participante`. O checkout atual é a `main` |

## 3. Estado de partida verificado

- Ambiente no ar em 30/11: `db`, `backend` e `web` *healthy*; `/v3/api-docs`, Swagger, web e Expo (porta 8082, aberto desde 24/11) responderam 200; o login de `participante@clinicalstudy.test` respondeu 200. O app **não** foi testado em celular nem emulador.
- PostgreSQL 16.15 local: última versão `6.24.1`, todas as linhas do histórico com sucesso.
- Linha de base para o RQ-12: 9 usuários, 10 estudos, 16 candidatos, 10 participações, 10 visitas agendadas, 1 retirada, 2 resultados.
- A suíte de testes do backend **não** foi executada na elaboração deste plano. É o passo 0.

## 4. Passos

| Passo | Conteúdo | Tempo |
|---|---|---|
| P0 | Criar a branch; fazer o backup do banco local (seção 7, antes do passo 1); rodar `.\mvnw.cmd test` como linha de base. **Não** subir o Docker com a migration ainda em edição | 15 min |
| P1 | Migration | 25 min |
| P2 | Enums e entidade | 30 min |
| P3 | `VisitaAgendada` | 10 min |
| P4 | Repositório | 20 min |
| P5 | Testes de repositório e de domínio | 40 min |
| P6 | Teste de migration sobre banco populado | 20 min |
| P7 | Suíte no H2 e no PostgreSQL descartável | 20 min |
| P8 | RQ-12 no volume populado | 10 min |
| P9 | Diagrama, documento de testes e PR para a `develop` | 20 min |

O total é de cerca de 3h30, um pouco acima das 3h estimadas, sem contar correção de falhas.

### P1 · `V7_26_1__participant_requests.sql`

Proposta, no estilo da `V6_23_1`:

```sql
-- T122 (Sprint 4, PBI-26 a PBI-28): confirmação de presença e pedidos do participante.
-- Nenhum dado é apagado e nenhuma chave estrangeira usa ON DELETE CASCADE.

ALTER TABLE visitas_agendadas
    ADD COLUMN IF NOT EXISTS presenca_confirmada_em TIMESTAMP;

CREATE TABLE IF NOT EXISTS solicitacoes_participante (
    id                  UUID         NOT NULL,
    participacao_id     UUID         NOT NULL,
    tipo                VARCHAR(20)  NOT NULL,
    visita_agendada_id  UUID,
    motivo              VARCHAR(500),
    data_preferida      DATE,
    situacao            VARCHAR(20)  NOT NULL DEFAULT 'PENDENTE',
    resposta            VARCHAR(500),
    respondido_por_id   UUID,
    criado_em           TIMESTAMP    NOT NULL,
    respondido_em       TIMESTAMP,
    versao              BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT pk_solicitacoes_participante PRIMARY KEY (id),
    CONSTRAINT fk_solicitacoes_participacao FOREIGN KEY (participacao_id)
        REFERENCES participacoes (id) ON DELETE RESTRICT,
    CONSTRAINT fk_solicitacoes_visita_agendada FOREIGN KEY (visita_agendada_id)
        REFERENCES visitas_agendadas (id) ON DELETE RESTRICT,
    CONSTRAINT fk_solicitacoes_respondido_por FOREIGN KEY (respondido_por_id)
        REFERENCES usuarios (id) ON DELETE RESTRICT,
    CONSTRAINT chk_solicitacoes_tipo CHECK (tipo IN ('REAGENDAMENTO', 'RETIRADA')),
    CONSTRAINT chk_solicitacoes_situacao CHECK (situacao IN ('PENDENTE', 'ATENDIDA', 'RECUSADA')),
    CONSTRAINT chk_solicitacoes_campos_por_tipo CHECK (
        (tipo <> 'REAGENDAMENTO' OR (visita_agendada_id IS NOT NULL AND motivo IS NOT NULL))
        AND (tipo <> 'RETIRADA' OR (visita_agendada_id IS NULL AND data_preferida IS NULL))
    ),
    CONSTRAINT chk_solicitacoes_resposta CHECK (
        ((situacao = 'PENDENTE' AND respondido_em IS NULL)
            OR (situacao <> 'PENDENTE' AND respondido_em IS NOT NULL))
        AND (situacao <> 'RECUSADA' OR resposta IS NOT NULL)
        AND (tipo <> 'RETIRADA' OR situacao <> 'RECUSADA')
    )
);

CREATE INDEX IF NOT EXISTS idx_solicitacoes_participacao
    ON solicitacoes_participante (participacao_id);
CREATE INDEX IF NOT EXISTS idx_solicitacoes_visita
    ON solicitacoes_participante (visita_agendada_id);
CREATE INDEX IF NOT EXISTS idx_solicitacoes_situacao_tipo
    ON solicitacoes_participante (situacao, tipo);
```

Sem índice único parcial: o H2 não suporta. A unicidade do pedido pendente fica no bloqueio do serviço (T124).

### P2 · Enums e entidade

- `TipoSolicitacao { REAGENDAMENTO, RETIRADA }` e `SituacaoSolicitacao { PENDENTE, ATENDIDA, RECUSADA }`.
- `SolicitacaoParticipante`, no estilo de `RetiradaParticipacao`:
  - `participacao`: `@ManyToOne(LAZY, optional = false)`, `updatable = false`. É `ManyToOne`, e não `OneToOne`, porque há vários pedidos por participação.
  - `visitaAgendada` e `respondidoPor`: `@ManyToOne(LAZY)`, opcionais. Todas as relações com `@JsonIgnore`.
  - `tipo` e `situacao` com `@Enumerated(STRING)`, `length = 20`; `motivo` e `resposta` com `length = 500`.
  - `@Version @Column(nullable = false) private Long versao;`
  - `@PrePersist` preenche `criadoEm` só quando nulo; os serviços devem informar o valor com o `Clock`.
  - `situacao` começa em `PENDENTE`. `situacao`, `resposta`, `respondidoPor` e `respondidoEm` com `@Setter(AccessLevel.NONE)`, como `Participacao.situacao`.
- `pendente()`, `atender(usuario, agora)` e `recusar(resposta, usuario, agora)`. Os dois últimos lançam `IllegalStateException` se o pedido não estiver pendente, **antes** de alterar qualquer campo.

### P3 · `VisitaAgendada`

Campo `presencaConfirmadaEm` (`presenca_confirmada_em`) com `@Setter(AccessLevel.NONE)`, mais `confirmarPresenca(quando)`, `limparConfirmacao()` e `presencaConfirmada()`. Nenhum deles toca em `situacao`. A auditoria (`alteradoPor`, `alteradoEm`) continua no serviço.

### P4 · `SolicitacaoParticipanteRepository`

| Método | Retorno | Observação |
|---|---|---|
| `existsByVisitaAgendadaIdAndSituacao` | `boolean` | |
| `existsByParticipacaoIdAndTipoAndSituacao` | `boolean` | |
| `findByVisitaAgendadaIdAndSituacao` | `List` | Com `Optional`, uma duplicata viraria erro 500, já que o banco não garante a unicidade |
| `findByParticipacaoIdAndSituacao` | `List` | |
| `listarDasParticipacoes(ids)` | `List` | Consulta abaixo |
| `buscarComBloqueio(id)` | `Optional` | `@Lock(PESSIMISTIC_WRITE)`, **sem** `join fetch` |

```java
@Query("""
        select s from SolicitacaoParticipante s
        join fetch s.participacao p
        join fetch p.estudo
        left join fetch s.visitaAgendada v
        left join fetch v.visitaPlanejada
        where p.id in :participacoes
        order by s.criadoEm desc, s.id desc
        """)
List<SolicitacaoParticipante> listarDasParticipacoes(@Param("participacoes") Collection<UUID> participacoes);
```

Os dois `left join fetch` são obrigatórios: com junção interna, todo pedido de `RETIRADA` (sem visita) sumiria da lista. Como em `proximasDasParticipacoes`, quem chama não deve passar coleção vazia.

## 5. Rastreabilidade do código

### 5.1 Requisito → passo → arquivo → teste

Caminhos relativos a `backend/ClinicalStudyPB/src`. `…` = `java/UEPB/ESWII/ClinicalStudyPB`. A coluna Estado é atualizada durante a implementação.

| RQ | Passo | Arquivo · símbolo | Testes | Estado |
|---|---|---|---|---|
| RQ-T122-01 | P1, P3 | `main/resources/db/migration/V7_26_1__participant_requests.sql` · coluna `presenca_confirmada_em` | CT-14, CT-15 | ✅ |
| RQ-T122-02 | P1 | idem · `solicitacoes_participante`, `NOT NULL` e padrões | CT-03, CT-04, CT-15 | ✅ |
| RQ-T122-03 | P1 | idem · `pk_` e três `fk_` `ON DELETE RESTRICT` | CT-08 | ✅ |
| RQ-T122-04 | P1 | idem · `chk_solicitacoes_tipo`, `chk_solicitacoes_situacao` | CT-05 | ✅ |
| RQ-T122-05 | P1 | idem · `chk_solicitacoes_campos_por_tipo` | CT-06 | ✅ |
| RQ-T122-06 | P1 | idem · `chk_solicitacoes_resposta` | CT-07 | ✅ |
| RQ-T122-07 | P1 | idem · três índices | CT-15 e consulta ao catálogo em P8 | ✅ |
| RQ-T122-08 | P2 | `main/…/domain/model/SolicitacaoParticipante.java`; `domain/enums/TipoSolicitacao.java`; `domain/enums/SituacaoSolicitacao.java` | CT-01, CT-02 | ✅ |
| RQ-T122-09 | P2 | `SolicitacaoParticipante` · `pendente`, `atender`, `recusar` | CT-09, CT-10 | ✅ |
| RQ-T122-10 | P3 | `main/…/domain/model/VisitaAgendada.java` | CT-11 | ✅ |
| RQ-T122-11 | P4 | `main/…/repository/SolicitacaoParticipanteRepository.java` | CT-12, CT-13, CT-16 | ✅ |
| RQ-T122-12 | P8 | Execução, sem código; evidência no PR | CT-17 | ✅ evidência no PR |

### 5.2 Origem → requisito

| Origem | Trecho atendido nesta task | RQ |
|---|---|---|
| RF19 e PBI-26 | Guardar a confirmação e o pedido, com situação e resposta | 01, 02, 08 |
| Regra 1 | Guarda data e hora e não muda a situação da visita. A confirmação **única** fica na T124 | 01, 10 |
| Regra 2 | Motivo obrigatório (presença no banco; mínimo de 5 caracteres na T124); preferência opcional; a visita não muda | 05, 08 |
| Regra 5 | Retirada nunca é recusada | 06 |
| Regra 8, com o ajuste 1 | Faixa `V7_`, não `V4_` | 01 |
| Ajuste 3 | Nomes em português; nome do arquivo em inglês | 02, 08 |
| Convenções, seção 4 (Concorrência) | `buscarComBloqueio` e ordem participação → visita → solicitação | 11 |
| Convenções, seção 5 | Sem `CASCADE`; teste em banco vazio e populado | 03, 12 |

### 5.3 Quem consome o que a T122 entrega

| Entrega | Consumidores |
|---|---|
| `presencaConfirmadaEm` e `confirmarPresenca` | T124, T125, T133, T144 |
| `limparConfirmacao` | T130 (RQ-T130-04) |
| `existsByParticipacaoIdAndTipoAndSituacao` | T124 (RQ-T124-09), T136 |
| `listarDasParticipacoes` | T124 (RQ-T124-08), T125 |
| `atender` e `recusar` | T130, T138 |
| `buscarComBloqueio` | T130, T138 |
| Tabela com o tipo `RETIRADA` | T136, T137, T138 (sem nova migration) |
| Repositório (ampliado depois) | T129, T130, T144 |
| Tabela para dados de demonstração | T128 |

### 5.4 Convenção para manter o rastro

- Javadoc das classes novas e comentário do SQL citam `T122`.
- Cada `@DisplayName` começa com `T122 RQ-NN`.
- Commits: `feat(T122): ...` e `test(T122): ...`. O PR lista os RQ e traz a evidência do RQ-12.
- No fim: atualizar a coluna Estado, a situação no documento da task e no README da Sprint 4.

## 6. Testes e rastreabilidade de testes

### 6.1 Casos

`SolicitacaoParticipanteRepositoryTest` (novo; `@SpringBootTest @Transactional`, com `CenarioVisitaAgendada`):

| CT | Cenário | Resultado esperado |
|---|---|---|
| CT-01 | Salvar `REAGENDAMENTO` com visita, motivo e preferência, e recarregar | Campos e relações iguais; `PENDENTE`, `criadoEm` preenchido, `versao` 0 |
| CT-02 | Salvar `RETIRADA` sem visita, com e sem motivo | Os dois aceitos |
| CT-03 | `INSERT` por SQL omitindo `situacao` e `versao` | `PENDENTE` e 0 |
| CT-04 | `NULL` em cada coluna obrigatória | `DataIntegrityViolationException` |
| CT-05 | `tipo` ou `situacao` fora do enum (SQL) | Recusado |
| CT-06 | `REAGENDAMENTO` sem visita; sem motivo; `RETIRADA` com visita; com `data_preferida` | Quatro recusas |
| CT-07 | `PENDENTE` com `respondido_em`; `ATENDIDA` sem; `RECUSADA` sem `respondido_em`; `RECUSADA` sem `resposta`; `RETIRADA` `RECUSADA` | Cinco recusas |
| CT-08 | Cada FK com id inexistente; apagar visita que tem pedido | Recusado; a visita permanece |
| CT-09 | `atender` e `recusar` em pedido pendente, e gravar | Situação, autor, data e resposta corretos; passa no `CHECK` |
| CT-10 | `atender` ou `recusar` em pedido já respondido (as quatro combinações) | `IllegalStateException`, sem alterar campos |
| CT-11 | `confirmarPresenca`, recarregar, `limparConfirmacao` | Persiste e limpa; `situacao` continua `AGENDADA` |
| CT-12 | Os dois `exists` e os dois `findBy`, com positivo e negativo (outra visita, participação, tipo e situação) | Só o par certo é encontrado |
| CT-13 | `listarDasParticipacoes` com os dois tipos e duas participações, fora de ordem; limpar o contexto antes de ler | A `RETIRADA` aparece; ordem decrescente; participação de fora excluída; estudo e visita prevista já carregados |
| CT-16 | `buscarComBloqueio` com id existente e inexistente | Encontra e devolve vazio |

Cuidados:

- CT-04 a CT-08 usam **uma violação por método** (ou `@ParameterizedTest`). No PostgreSQL, a primeira falha aborta a transação e as asserções seguintes falhariam pelo motivo errado.
- Cada caso negativo deve partir de uma linha **válida** e mudar um só campo. Quando possível, conferir o nome da constraint na causa, para não passar por outra violação.
- Combinações inválidas são montadas por `JdbcTemplate`, porque a entidade não permite criá-las.

`MigracaoSeguraTest` (alterar):

| CT | Cenário | Resultado esperado |
|---|---|---|
| CT-14 | Banco vazio até `latest` (teste existente, mais a conferência da tabela nova) | Sucesso |
| CT-15 | Migrar até `6.24.1`, popular (candidato, participação, visita prevista e visita agendada), migrar até `latest` | Contagens iguais; `presenca_confirmada_em` nula; tabela nova vazia |

Seguir o teste da T101: `SingleConnectionDataSource`, que conserva a sessão usada para os `CHECK`s do H2. Para conferir índices, não usar `information_schema.indexes`, que não existe no PostgreSQL (defeito D-T111-06); usar `DatabaseMetaData.getIndexInfo`.

CT-17 (manual): o procedimento da seção 7.

### 6.2 Matriz inversa e critérios de aceite

| Critério de aceite | Evidência |
|---|---|
| Aplica em banco vazio e populado, no H2 e no PostgreSQL | H2: CT-14 e CT-15. PostgreSQL: vazio pela suíte em banco descartável; populado pelo CT-17. O `MigracaoSeguraTest` usa endereço H2 fixo e não roda no PostgreSQL |
| A tabela já aceita `RETIRADA` | CT-02, CT-07, CT-09 |
| `ddl-auto=validate` passa | Inicialização do contexto na suíte e do backend no CT-17 |

| CT | RQ cobertos |
|---|---|
| 01, 02 | 02, 05, 08 |
| 03, 04 | 02 |
| 05, 06, 07 | 04, 05, 06 |
| 08 | 03 |
| 09, 10 | 09 |
| 11 | 01, 10 |
| 12, 13, 16 | 11 |
| 14, 15 | 01, 02, 07 |
| 17 | 12 |

**Limite:** o CT-16 não prova que o bloqueio serializa transações concorrentes. A prova de concorrência é da T124 e da T130.

### 6.3 Execução e regressão

1. `.\mvnw.cmd test -Dtest="SolicitacaoParticipanteRepositoryTest,MigracaoSeguraTest"`
2. `.\mvnw.cmd verify "-Djacoco.haltOnFailure=true"` (H2 e cobertura mínima de 80%).
3. Suíte no PostgreSQL 16 em container **descartável**, em outra porta e com banco vazio, usando as variáveis `SPRING_DATASOURCE_*` do job `backend-postgres`. **Nunca** apontar os testes para o banco da porta 5433.
4. Atenção em `VisitaAgendadaRepositoryTest`, `FlywayMigrationIntegrationTest`, `RetiradaParticipacaoRepositoryTest`, nos testes `*Concorrencia*` e nos `Demo*`.

A máquina tem JDK 23 e o projeto usa Java 21, o mesmo do CI e do Docker. O resultado local não substitui o CI.

**Falhas:** registrar `D-T122-NN` em `docs/testes/registro-de-defeitos.md` e em `docs/testes/testes-t122-modelo-e-migration-dos-pedidos.md` (novo), com a mensagem exata, a causa e se o erro é do teste ou do código, **antes** de corrigir.

## 7. RQ-T122-12: banco populado pela Sprint 3

O volume `clinicalstudypb_dados-postgres` está em `6.24.1` com dados, que é o cenário pedido.

1. **No P0:** salvar um `pg_dump` fora do repositório e anotar as contagens da seção 3. Gerar o arquivo dentro do container e copiá-lo com `docker compose cp`, porque o redirecionamento `>` do PowerShell 5.1 regrava o texto em outra codificação.
2. **Só com o SQL final:** `docker compose up --build -d --wait`.
3. Conferir: `7.26.1` com `success = t` em `flyway_schema_history`; contagens iguais; `presenca_confirmada_em` nula em todas as visitas; `\d solicitacoes_participante` mostrando constraints e índices; backend *healthy* e sem erro de validação no log.
4. Colar no PR o antes e o depois.

**Não usar `docker compose down -v`:** isso apaga a base que serve de evidência.

**Volta atrás:** antes do merge, se o SQL precisar mudar depois de aplicado, restaurar o backup. Não usar `flyway repair` para esconder a diferença de checksum. Depois do merge, corrigir só com uma migration nova.

## 8. Riscos

P = probabilidade; I = impacto (A alto, M médio, B baixo).

| ID | Risco | P | I | Mitigação | Sinal de alerta |
|---|---|---|---|---|---|
| R01 | **Prazo vencido:** a T122 era para 24/11 e o PBI-26 para 25/11; hoje é 30/11. Pela ordem de integração, os PBIs 27 em diante esperam, e a Release 2 está prevista para 07/12 | A | A | Entregar a T122 em PR próprio e pequeno, liberando T123 e T124; avisar I4 e I2; replanejar as janelas ou aplicar a ordem de corte. Confirmar no Azure Boards o andamento real, que não foi consultado | Nenhum PR da Sprint 4 na `develop` |
| R02 | `join fetch` interno no RQ-11 esconde os pedidos de `RETIRADA` | M | A | `left join fetch`; CT-13 | Lista sem retiradas no PBI-28 |
| R03 | O SQL muda depois de aplicado no banco local: o *checksum* diverge e o backend não sobe | M | M | Aplicar no volume só no P8; backup no P0 | `Migration checksum mismatch` |
| R04 | Migration atrasada com versão menor que `7.26.1` (por exemplo, uma correção `V6_*` de *carry-over*): com `outOfOrder` desligado, o Flyway a recusa em bancos que já têm a `V7_26_1` | B | A | Depois do merge, toda migration nova usa versão maior; conferir PRs abertos antes do merge | PR com `V6_*.sql` |
| R05 | Teste passa no H2 e falha no PostgreSQL (já ocorreu: D-T111-06 e D-S3-09) | M | M | Passo 3 da seção 6.3; consultas portáveis; uma violação por método | Job PostgreSQL vermelho |
| R06 | Os `CHECK`s do H2 em teste de migration fora do Spring dependem da sessão que os criou | M | B | `SingleConnectionDataSource`, como no teste da T101 | Erro ao inserir depois de migrar |
| R07 | Sem índice único parcial, o banco aceita dois pedidos pendentes para a mesma visita | M | M | Decisão do design: bloqueio e verificação na T124, com teste de concorrência; os `findBy` devolvem lista | Duplicata no mesmo par |
| R08 | O banco não garante que a visita do pedido pertence à participação do pedido | B | A | A T124 obtém os dois ids por projeção filtrada pela conta. Registrar na nota de bastão. FK composta está fora do design | Pedido ligado à visita de outra pessoa |
| R09 | Reagendamento direto mantém a confirmação antiga até a T130 ligar o `limparConfirmacao` | A | M | Registrar no PR e no bastão; não publicar o selo de confirmação como definitivo antes da T130 | Data nova com presença confirmada |
| R10 | Confirmar presença incrementa `versao` da visita, e uma edição simultânea do coordenador recebe conflito de concorrência | B | M | Comportamento esperado do bloqueio otimista; a T124 bloqueia antes de carregar | `VISITA_ALTERADA_CONCORRENTEMENTE` |
| R11 | O `@Setter` da classe permite mudar situação ou confirmação sem passar pelo método de domínio | M | M | `@Setter(AccessLevel.NONE)` nos campos controlados | `setSituacao` em um pedido |
| R12 | `IF NOT EXISTS` pula em silêncio um objeto já existente com formato diferente (banco usado por branch experimental) | B | M | Conferir o catálogo no P8; o `validate` não verifica `CHECK`, FK nem índice | Constraint ausente no `\d` |
| R13 | `criadoEm` pelo `@PrePersist` usa o relógio da JVM (UTC no container), e não o fuso `America/Recife` | M | M | Os serviços informam o valor com o `Clock`; o *fallback* fica só como proteção | Horário com 3 h de diferença |
| R14 | A nova FK `RESTRICT` quebra limpezas de testes futuros que apagam visitas ou participações | M | B | Os testes da T122 são `@Transactional`; testes sem transação criados depois apagam os pedidos primeiro | Violação de FK em `@AfterEach` |
| R15 | T164 sem ata: o PO pode mudar a regra 5, que está em um `CHECK` | B | M | Pedir a confirmação antes do merge; mudança posterior exige migration nova | PO admite recusar retirada |

## 9. Decisões

Propostas deste plano, onde o documento da task não detalha. Confirmar na revisão do PR.

| # | Questão | Proposta |
|---|---|---|
| D1 | Retorno de `findByVisitaAgendadaIdAndSituacao` | `List` (R07) |
| D2 | `recusar` em pedido de `RETIRADA`: o RQ-09 só cita o estado não pendente | Não acrescentar regra no domínio. O `CHECK` protege (CT-07) e a T130 devolve `RETIRADA_NAO_PODE_SER_RECUSADA`. Se a revisão preferir falhar antes, lançar `IllegalStateException` e registrar |
| D3 | `CHECK` não exige `resposta` e `respondido_por_id` nulos em `PENDENTE`, nem `respondido_por_id` preenchido nos respondidos | Seguir o RQ-06 ao pé da letra; a entidade mantém a coerência |
| D4 | `confirmarPresenca` sobre visita já confirmada | O método só grava o valor; a recusa `PRESENCA_JA_CONFIRMADA` é da T124 |

## 10. Diagrama e Definition of Done

`docs/diagramas/dominio.md`: nova seção 8, "Solicitação do participante (Sprint 4 · T122)", com diagrama de classes, tabela, `CHECK`s e ciclo `PENDENTE → ATENDIDA | RECUSADA`; atualizar o título, o diagrama da seção 1 (inclusive `presencaConfirmadaEm`), a seção 5 e a tabela de nomes (`ParticipantRequest` → `SolicitacaoParticipante`). Conferir se o Mermaid renderiza no GitHub.

- [x] RQ-01 a RQ-12 atendidos, com a matriz da seção 5.1 atualizada
- [ ] H2 e PostgreSQL verdes, cobertura de 80% ou mais e CI verde (local: 1009 testes nos dois bancos e 99,5%; CI pendente)
- [x] Evidência do RQ-12 no PR
- [x] Falhas registradas antes de corrigidas (nenhum teste falhou)
- [ ] PR para a `develop`, revisado por I4 (dono do PBI seguinte)
- [ ] RF01 a RF18 sem regressão

A nota de bastão do PBI-26 é da T128. O PR da T122 deve registrar R08 e R09 para ela.
