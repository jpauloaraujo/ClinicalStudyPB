# T124 · Plano de implementação: regras de confirmação e de pedido de reagendamento

> **Sprint 4** · PBI-26 · RF19 · **Estimativa:** 4h · **Prazo no planejamento:** Ter 24/11/2026
> **Plano escrito em:** 30/11/2026, **revisado em:** 01/12/2026 (T122 e T123 já na `develop`) · **Situação:** implementada e testada em 01/12/2026 (ver [os testes](../../testes/testes-t124-regras-do-rf19.md))
> **Fontes:** [documento da task](T124-regras-de-confirmacao-e-de-pedido-de-reagendamento.md), [convenções da Sprint 4](00-convencoes-e-contrato-compartilhado.md), T125, T127, T130, T133 e T136 a T138, o código da branch da T122 (`4c0a8f8`) e o contrato da branch da T123 (`c4ee2f0`).

## 1. Escopo

**Entra:** regra pura `RegraSolicitacao`, `SolicitacaoParticipanteService` (confirmar, pedir reagendamento, listar), projeção dos identificadores da visita da conta e testes de regra, serviço, integração e concorrência.

**Não entra:** endpoint, DTO, `@Operation`, campos novos de `MinhaVisitaResponse` (T125), matriz por HTTP (T127), atendimento, fechamento de pedidos e `limparConfirmacao` no reagendamento (T130), pedido de retirada (T136). Nenhuma migration.

## 2. Dependências (conferidas em 01/12)

| Dependência | Tipo | Estado | Falta |
|---|---|---|---|
| T122: migration, entidade, enums, repositório e métodos de `VisitaAgendada` | Código (bloqueante) | [PR #61](https://github.com/jpauloaraujo/ClinicalStudyPB/pull/61) **integrado** na `develop` (`a7208e3`) | Nada |
| T123: códigos, ordem e mensagens de exemplo | Alinhamento | [PR #62](https://github.com/jpauloaraujo/ClinicalStudyPB/pull/62) **integrado** (`dd5723e`); `ContratoOpenApiSprint4Test.CATALOGO` disponível | Nada; o CT-08 deixa de ser condicional |
| Bloqueios de participação e visita; caminho `candidato.usuario` | Código | Na `develop` | Nada |
| T164: confirmação do ajuste 6 pelo PO (estado do estudo) | Decisão | Sem ata no repositório | Não bloqueia; vale o design |

**Conclusão:** não há dependência pendente. A T124 pode começar agora, a partir da `develop`.

**Quem depende da T124 (para o corte de escopo):** T125 (endpoints, usa as regras e o retorno do serviço), T127 (testes, estende a concorrência e o cenário), T130 e T136 (acrescentam regras e métodos no mesmo serviço, seção 5). Atrasar a T124 atrasa o PBI-26 inteiro.

Os resultados de testes locais da T122 e da T123 vêm da descrição dos PRs; não foram repetidos na elaboração deste plano.

## 3. Estratégia de branch

Criar `feat/task124-regras-confirmacao-reagendamento` a partir de `origin/develop` (a branch atual, da T122, já foi integrada; não reaproveitar). Não levar `.claude/agents/` nem `docs/tutorial-inicializacao.md` (não rastreados e fora da task); este plano entra no primeiro commit `docs(T124)`.

## 4. Desenho

### 4.1 `domain/regra/RegraSolicitacao`

Classe `final`, sem Spring, sem repositório e sem `Clock`: o instante chega por parâmetro, como na `MaquinaEstadosVisita`.

**Uma única fonte para cada sequência.** Um método privado devolve o primeiro impedimento. `validar...` o transforma em exceção e `pode...` só pergunta se ele existe. Assim os booleanos da tela não divergem do 409 (RQ-03).

```java
private record Violacao(String codigo, String mensagem) { }

/** As cinco verificações comuns, na ordem das convenções. */
private static Optional<Violacao> impedimentoDaVisita(VisitaAgendada visita, StatusEstudo estudoStatus,
        boolean participacaoRetirada, boolean retiradaPendente, LocalDateTime agora)

private static Optional<Violacao> impedimentoDaConfirmacao(...)   // comuns + PRESENCA_JA_CONFIRMADA
private static Optional<Violacao> impedimentoDoPedido(...)        // comuns + PEDIDO_REAGENDAMENTO_PENDENTE

public static void validarConfirmacao(visita, estudoStatus, participacaoRetirada, retiradaPendente, agora)
public static boolean podeConfirmar(/* mesmos parâmetros */)

/** @return o motivo aparado */
public static String validarPedidoReagendamento(visita, estudoStatus, participacaoRetirada, retiradaPendente,
        agora, haPedidoPendente, motivo, dataPreferida, hoje)
public static boolean podePedirReagendamento(visita, estudoStatus, participacaoRetirada, retiradaPendente,
        agora, haPedidoPendente)
```

- Motivo e data preferida (400) ficam **fora** de `pode...`: dependem do que o participante vai digitar.
- `validarPedidoReagendamento` devolve o motivo aparado, para o `trim` existir em um só lugar.
- As funções recebem booleanos prontos. A T125 pode calculá-los em lote, sem consulta por visita (RQ-T125-07).

| Código | Exceção | Condição de falha | Mensagem |
|---|---|---|---|
| `VISITA_NAO_ESTA_AGENDADA` | 409 | `!visita.estaAgendada()` | A visita não está mais agendada. |
| `VISITA_JA_OCORREU` | 409 | `!dataHoraAgendada.isAfter(agora)` | A data e a hora desta visita já passaram. |
| `ESTUDO_FORA_DE_RECRUTAMENTO_OU_EXECUCAO` | 409 | nem `RECRUTAMENTO` nem `EXECUCAO` | O estudo não está em recrutamento ou execução. |
| `PARTICIPANTE_RETIRADO` | 409 | `participacaoRetirada` | A sua participação neste estudo foi encerrada pela retirada. |
| `RETIRADA_PENDENTE` | 409 | `retiradaPendente` | Há um pedido de retirada pendente para esta participação. |
| `PRESENCA_JA_CONFIRMADA` | 409 | `visita.presencaConfirmada()` | A presença nesta visita já foi confirmada. |
| `PEDIDO_REAGENDAMENTO_PENDENTE` | 409 | `haPedidoPendente` | Já há um pedido de reagendamento pendente para esta visita. |
| `MOTIVO_OBRIGATORIO` | 400 | `motivo` nulo ou com menos de 5 após `trim` | O motivo deve ter ao menos 5 caracteres. |
| `DATA_PREFERIDA_NO_PASSADO` | 400 | `dataPreferida` não nula e antes de `hoje` | A data preferida não pode ser anterior a hoje. |

As mensagens de `PRESENCA_JA_CONFIRMADA`, `PEDIDO_REAGENDAMENTO_PENDENTE` e `MOTIVO_OBRIGATORIO` são as dos exemplos do YAML da T123.

**Constantes:** `public static final String` na própria classe. `MOTIVO_OBRIGATORIO` aponta para `MaquinaEstadosVisita.MOTIVO_OBRIGATORIO`. Os códigos que hoje estão em serviços são redeclarados, para o domínio não depender de classe de serviço, e um teste confere a igualdade (CT-07). Não refatorar `DesfechoVisitaService`, `RetiradaService` nem `AgendamentoVisitaService`.

**Mais de 500 caracteres:** depois do mínimo, motivo aparado acima de 500 lança 400 `VALIDACAO_CAMPOS`. Por HTTP, o `@Size` da T125 age antes; esta guarda evita que uma chamada direta termine em erro do banco (D2).

### 4.2 `AcessoParticipante.idsDaVisita`

Projeção no `VisitaAgendadaRepository`, no estilo de `ContagemPorParticipacao`:

```java
interface IdentificadoresDaVisita {
    UUID getParticipacaoId();
    UUID getVisitaAgendadaId();
}

@Query("""
        select va.participacao.id as participacaoId, va.id as visitaAgendadaId
        from VisitaAgendada va
        where va.id = :visitaAgendadaId
          and va.participacao.candidato.usuario.id = :usuarioId
        """)
Optional<IdentificadoresDaVisita> identificadoresDaVisitaDaConta(UUID visitaAgendadaId, UUID usuarioId);
```

(Com `@Param` nos dois argumentos, como no restante do repositório.)

`idsDaVisita(usuarioId, visitaAgendadaId)` devolve a projeção; id nulo ou resultado vazio lança `RecursoNaoEncontradoException` com `Visita agendada não encontrada: <id>`, a mesma mensagem para visita inexistente e de outra conta.

O construtor de `AcessoParticipante` passa a receber também o `VisitaAgendadaRepository`. **Isso quebra a compilação de `AcessoParticipanteTest`**, que não consta na lista de arquivos da task.

### 4.3 `service/SolicitacaoParticipanteService`

| Método | Transação | Retorno |
|---|---|---|
| `confirmarPresenca(usuarioId, visitaAgendadaId)` | escrita | `VisitaAgendada` |
| `pedirReagendamento(usuarioId, visitaAgendadaId, motivo, dataPreferida)` | escrita | `SolicitacaoParticipante` |
| `listar(usuarioId)` | `readOnly` | `List<SolicitacaoParticipante>` |

Dependências: `AcessoParticipante`, `ParticipacaoRepository`, `VisitaAgendadaRepository`, `SolicitacaoParticipanteRepository`, `UsuarioAutenticado` e `Clock`.

Sequência das duas escritas:

1. `acesso.idsDaVisita(...)` (projeção; nenhuma entidade carregada).
2. `participacoes.buscarComBloqueio` e **depois** `visitas.buscarComBloqueio`; vazio é 404.
3. Ler o `Clock` **depois** dos bloqueios (a espera pode atravessar o horário da visita). `hoje` sai do mesmo instante.
4. Consultar `retiradaPendente` e, no pedido, `existsByVisitaAgendadaIdAndSituacao(id, PENDENTE)`.
5. Validar com `RegraSolicitacao`. Nada é alterado antes disso.
6. Gravar com `saveAndFlush`, para o erro do banco aparecer dentro do método:
   - confirmação: `confirmarPresenca(agora)`, `alteradoPor`, `alteradoEm`;
   - pedido: solicitação nova com participação e visita **bloqueadas**, tipo `REAGENDAMENTO`, motivo aparado, data preferida e `criadoEm = agora`. A visita não é tocada.

Os passos 1 e 2 ficam em um método privado `bloquear(usuarioId, visitaAgendadaId)`, que devolve o par bloqueado; o passo 4 da retirada fica em `retiradaPendente(participacaoId)`.

**Contrato de retorno** (`spring.jpa.open-in-view=false`): antes de sair da transação, o serviço inicializa o que a T125 vai ler, com `Hibernate.initialize`, como o `EstudoTransicaoService`:

| Retorno | Já carregado |
|---|---|
| `VisitaAgendada` | `participacao`, `participacao.estudo`, `visitaPlanejada` |
| `SolicitacaoParticipante` | `participacao.estudo`, `visitaAgendada.visitaPlanejada` |
| `listar` | O mesmo, pelos `join fetch` de `listarDasParticipacoes` |

`listar` usa `acesso.participacoesDe` e devolve `List.of()` sem consultar solicitações quando não há participação. O serviço não devolve DTO, não tem `@PreAuthorize` e não conhece `Jwt` (RQ-10).

### 4.4 Concorrência

A ordem é participação → visita agendada → solicitação. A T124 só **insere** solicitação, sem bloquear linha existente dela.

| Disputa | Resultado esperado |
|---|---|
| Duas confirmações | A segunda espera e recebe `PRESENCA_JA_CONFIRMADA` |
| Dois pedidos | O segundo recebe `PEDIDO_REAGENDAMENTO_PENDENTE`; uma linha |
| Com desfecho (bloqueia só a visita) | Quem chega depois lê o estado novo: `VISITA_NAO_ESTA_AGENDADA` |
| Com retirada (bloqueia a participação) | Serializados no primeiro nível |
| Com reagendamento direto (sem bloqueio, com `@Version`) | Um dos dois pode receber `VISITA_ALTERADA_CONCORRENTEMENTE` |
| Com encerramento do estudo (bloqueia só o estudo) | **Janela aberta** (R3) |

O desenho supõe `READ COMMITTED`, o padrão do PostgreSQL e do H2: depois de esperar o bloqueio, a leitura vê o que a outra transação gravou.

## 5. Extensibilidade

Meta: **uma verificação nova entra em um só lugar** e um tipo novo de pedido não altera os caminhos que já funcionam.

| Ponto de variação | Quem estende | Como fica preparado |
|---|---|---|
| Verificação nova no RF19 | Qualquer task | Uma linha na sequência privada, na posição certa; `validar` e `pode` acompanham |
| Retirada pendente real | T136 | O parâmetro e a consulta já existem; a T136 só cria os pedidos (RQ-T124-09) |
| `validarPedidoRetirada` e `podeSolicitarRetirada` | T136 | Mesmo padrão: sequência própria que devolve `Violacao`. A ordem é outra, então **não** reaproveita a da visita |
| `pedirRetirada` | T136 | Método novo no mesmo serviço; reaproveita `retiradaPendente` e o padrão "ids, bloqueio, leitura" (bloqueia só a participação) |
| Booleanos em lote | T125 | Funções puras, sem repositório |
| Resposta da confirmação | T125 | Entidade já inicializada |
| Concorrência por HTTP | T127 | `SolicitacaoConcorrenciaTest` nasce aqui; a T127 acrescenta os casos com quatro requisições |
| Cenário com conta e visitas | T127, T130, T134 | `support/CenarioSolicitacao` |
| Atendimento e recusa | T130 | Serviço separado (`AtendimentoSolicitacaoService`); este continua só com as ações do participante |

**Limite proposital:** não entram interface de serviço, classe por verificação, *strategy* por tipo de solicitação, motor de regras nem eventos. São dois tipos de pedido, com sequências diferentes; uma abstração agora teria um uso só.

## 6. Arquivos

Caminhos relativos a `backend/ClinicalStudyPB/src`; `…` = `java/UEPB/ESWII/ClinicalStudyPB`.

| Arquivo | Ação | Na lista da task? |
|---|---|---|
| `main/…/domain/regra/RegraSolicitacao.java` | Criar | Sim |
| `main/…/service/SolicitacaoParticipanteService.java` | Criar | Sim |
| `main/…/service/AcessoParticipante.java` | Alterar | Sim |
| `main/…/repository/VisitaAgendadaRepository.java` | Alterar | Sim |
| `test/…/RegraSolicitacaoTest.java` | Criar | Sim |
| `test/…/SolicitacaoParticipanteServiceTest.java` | Criar | Sim |
| `test/…/AcessoParticipanteTest.java` | Alterar | **Não** |
| `test/…/SolicitacaoParticipanteIntegracaoTest.java` | Criar | **Não** (seção 6 da task) |
| `test/…/SolicitacaoConcorrenciaTest.java` | Criar | **Não** (seção 6 da task; a T127 previa criar) |
| `test/…/support/CenarioSolicitacao.java` | Criar | **Não** |
| `docs/testes/testes-t124-regras-do-rf19.md` | Criar | **Não** |

## 7. Passos

| Passo | Conteúdo | Tempo |
|---|---|---|
| P0 | Branch a partir da `develop` (seção 3) e `.\mvnw.cmd test` como linha de base | 15 min |
| P1 | `RegraSolicitacaoTest` (compila contra esqueletos) e `RegraSolicitacao` até ficar verde | 70 min |
| P2 | Projeção, `idsDaVisita` e ajuste de `AcessoParticipanteTest` | 30 min |
| P3 | `SolicitacaoParticipanteServiceTest` e o serviço | 70 min |
| P4 | `CenarioSolicitacao` e testes de integração | 50 min |
| P5 | Testes de concorrência e prova de sensibilidade (seção 8.5) | 45 min |
| P6 | Suíte com cobertura no H2 e suíte no PostgreSQL descartável | 25 min |
| P7 | CT-08 (a T123 já está na base) | 10 min |
| P8 | Registro dos testes, situação nos documentos e PR | 20 min |

Total de cerca de 5h30, contra 4h estimadas. A diferença são a integração e a concorrência determinística. Se o prazo apertar, cortar nesta ordem: CT-08 (passa para a T125) e CT-34 (a T127 cobre por HTTP). CT-31 a CT-33 não são cortados.

## 8. Testes

### 8.1 Regra pura · `RegraSolicitacaoTest` (sem Spring, instante fixo)

| CT | Cenário | Resultado esperado |
|---|---|---|
| CT-01 | Caso válido, em `RECRUTAMENTO` e em `EXECUCAO` | Confirmação e pedido aceitos; `pode...` verdadeiros |
| CT-02 | Um impedimento por vez: cada desfecho; visita passada; no instante exato; `PLANEJAMENTO` e `ENCERRADO`; retirado; retirada pendente | Código e exceção da tabela 4.1, nas duas operações. Um minuto no futuro passa |
| CT-03 | Confirmação já feita; pedido pendente | `PRESENCA_JA_CONFIRMADA` só na confirmação; `PEDIDO_REAGENDAMENTO_PENDENTE` só no pedido. Presença confirmada **não** impede pedir reagendamento |
| CT-04 | Ordem: começar com tudo violado e corrigir um item por vez | Confirmação percorre os 6 códigos; pedido, os 8, na ordem das convenções |
| CT-05 | Motivo nulo, vazio, só espaços, 4, 5, 4 com espaços nas pontas, 500 e 501 | `MOTIVO_OBRIGATORIO` até 4; 5 e 500 passam e voltam aparados; 501 dá `VALIDACAO_CAMPOS` |
| CT-06 | Preferência ontem, hoje, amanhã e nula | Só ontem dá `DATA_PREFERIDA_NO_PASSADO` |
| CT-07 | Constantes e mensagens | Códigos iguais aos dos serviços que já os usam; mensagem não vazia e, nos três casos do YAML, igual ao exemplo |
| CT-09 | Todas as combinações de situação, horário, estado do estudo e booleanos | `pode...` é verdadeiro **se e somente se** `validar...` não lança (motivo e preferência válidos) |

**CT-08 (T123 já na base):** a sequência **observada** no CT-04 é igual a `codigosNaOrdem` do `ContratoOpenApiSprint4Test.CATALOGO`. Fecha a lacuna atual: o teste da T123 compara o YAML com a própria lista, não com a regra.

### 8.2 Acesso e serviço com Mockito

| CT | Cenário | Resultado esperado |
|---|---|---|
| CT-10 | `idsDaVisita` com resultado, vazio e ids nulos | Devolve os ids; 404; ids nulos não consultam o banco |
| CT-11 | Ordem das chamadas nas duas escritas (`InOrder`) | ids → bloqueio da participação → bloqueio da visita → consultas → gravação |
| CT-12 | Escritas | Nunca chamam `participacoesDe`, `findById` de visita ou de participação |
| CT-13 | 404 na projeção ou em um dos bloqueios | `RecursoNaoEncontradoException`; nenhuma gravação |
| CT-14 | Confirmação válida, com `Clock` fixo | `presencaConfirmadaEm`, `alteradoPor` e `alteradoEm` corretos; situação e data iguais |
| CT-15 | Pedido válido | Todos os campos, motivo aparado, `criadoEm` do `Clock`; visita sem alteração e sem `save` |
| CT-16 | Retirada pendente | Consulta com `RETIRADA` e `PENDENTE`; `RETIRADA_PENDENTE` |
| CT-17 | Cada código de falha pelo serviço | Nenhum `save` nem `saveAndFlush`; campos intactos |
| CT-18 | `Clock` em fuso perto da meia-noite | `hoje` e `agora` saem do fuso do `Clock`, não do relógio da máquina |
| CT-19 | `listar` sem participação e com duas | Lista vazia sem consultar solicitações; ids de todas as participações |

### 8.3 Integração · `SolicitacaoParticipanteIntegracaoTest`

Sem `@Transactional` na classe, para o retorno ser lido fora da transação e o desfazimento ser real.

| CT | Cenário | Resultado esperado |
|---|---|---|
| CT-21 | Projeção com a conta dona, outra conta com visitas, conta sem participação e id inexistente | Só a dona encontra; os outros dão o mesmo 404 |
| CT-22 | Confirmar e reler do banco | Persistido; `versao` incrementada; situação e data iguais |
| CT-23 | Ler do retorno, fora da transação, tudo o que está na tabela 4.3 | Nenhuma `LazyInitializationException` nos três métodos |
| CT-24 | Pedir reagendamento e reler | Uma linha `PENDENTE`; linha da visita idêntica à anterior, inclusive `versao` |
| CT-25 | Retirada pendente inserida por SQL | Confirmar e pedir dão `RETIRADA_PENDENTE`; nada muda |
| CT-26 | Falhas contra o banco real | Contagem de solicitações e linha da visita inalteradas |
| CT-27 | `listar` com duas participações, os dois tipos e outra conta | Mais recentes primeiro; a retirada aparece; nada da outra conta |
| CT-28 | Pedido `RECUSADA` ou `ATENDIDA` na visita | Um novo pedido é aceito |

### 8.4 Concorrência · `SolicitacaoConcorrenciaTest`

Disputa **determinística**, não só duas *threads* com largada conjunta, que podem passar sem se cruzar:

1. A transação A (`TransactionTemplate`) bloqueia a participação, executa a ação e espera um sinal antes do commit.
2. A *thread* B chama o serviço. Conferir que ela **não termina** em um intervalo curto (por exemplo, 300 ms; abaixo do tempo limite de bloqueio do H2).
3. Liberar A e conferir o resultado de B.

| CT | Cenário | Resultado esperado |
|---|---|---|
| CT-31 | Duas confirmações | B recebe `PRESENCA_JA_CONFIRMADA`, e **não** `VISITA_ALTERADA_CONCORRENTEMENTE` nem exceção de versão |
| CT-32 | Dois pedidos | B recebe `PEDIDO_REAGENDAMENTO_PENDENTE`; uma única linha |
| CT-33 | A registra desfecho; B confirma | B recebe `VISITA_NAO_ESTA_AGENDADA`. A deve alterar a visita antes de B ler |
| CT-34 | Largada conjunta de duas confirmações e de dois pedidos | Um sucesso e um conflito com o código da regra |

No CT-33, A segura o bloqueio da visita, e não o da participação; B passa pelo primeiro nível e espera no segundo.

`CenarioSolicitacao` cria por SQL, no modelo do `RetiradaConcorrenciaTest`: conta de participante nova (a relação com o candidato é um para um), estudo, candidato vinculado, participação, visitas previstas e agendadas, com datas relativas ao `Clock`. O `limpar` apaga nesta ordem: solicitações, visitas agendadas, participações, candidatos, visitas previstas, estudo e usuário. Não depende de dados de demonstração.

### 8.5 Prova de sensibilidade

Um teste de concorrência que nunca falha não prova nada. Uma vez, localmente e **sem commit**:

| Mutação temporária | Teste que deve falhar |
|---|---|
| Carregar a visita com `findById` antes do bloqueio | CT-31 |
| Remover os dois bloqueios | CT-32 |

Anotar o resultado no documento de testes e desfazer. Se o teste continuar verde, ele precisa ser corrigido.

### 8.6 Execução e falhas

1. `.\mvnw.cmd test -Dtest="RegraSolicitacaoTest,SolicitacaoParticipante*Test,AcessoParticipanteTest,SolicitacaoConcorrenciaTest"`
2. `.\mvnw.cmd verify "-Djacoco.haltOnFailure=true"`. Registrar a cobertura de linhas de `RegraSolicitacao` e `SolicitacaoParticipanteService` (meta da fatia: 90% ou mais).
3. Suíte em PostgreSQL 16 **descartável**, em outra porta, com as variáveis `SPRING_DATASOURCE_*` do job `backend-postgres`. Nunca apontar para o banco da porta 5433.
4. Atenção em `AcessoParticipanteTest`, `MeusEstudos*`, `MeEndpointTest`, `MeIsolamentoEndpointTest`, `MinhasVisitas*` e nos `*Concorrencia*`.

A máquina tem JDK 23 e o projeto usa Java 21; vale o resultado do CI.

**Falhas:** registrar `D-T124-NN` em `docs/testes/registro-de-defeitos.md` e em `docs/testes/testes-t124-regras-do-rf19.md`, com a mensagem exata, a causa e se o erro é do teste ou do código, **antes** de corrigir. Nenhum teste é excluído sem registro.

## 9. Rastreabilidade

### 9.1 Requisito → passo → código → teste

A coluna Estado é atualizada durante a implementação.

| RQ | Resumo | Passo | Arquivo · símbolo | Testes | Estado |
|---|---|---|---|---|---|
| RQ-T124-01 | Ordem da confirmação | P1 | `RegraSolicitacao.validarConfirmacao` | CT-01 a 04, 07, 08 | ✅ |
| RQ-T124-02 | Ordem do pedido | P1 | `RegraSolicitacao.validarPedidoReagendamento` | CT-01 a 08 | ✅ |
| RQ-T124-03 | Booleanos com as mesmas condições | P1 | `podeConfirmar`, `podePedirReagendamento` | CT-01, 02, 03, 09 | ✅ |
| RQ-T124-04 | Mensagens em português | P1 | `Violacao` | CT-07 | ✅ |
| RQ-T124-05 | Só ids antes do bloqueio; 404 | P2, P3 | `identificadoresDaVisitaDaConta`, `idsDaVisita` | CT-10, 12, 13, 21, 31 | ✅ |
| RQ-T124-06 | Confirmar | P3 | `SolicitacaoParticipanteService.confirmarPresenca`, `bloquear` | CT-11, 14, 17, 18, 22, 23, 31, 33, 34 | ✅ |
| RQ-T124-07 | Pedir reagendamento | P3 | `pedirReagendamento` | CT-11, 15, 17, 18, 23, 24, 26, 28, 32, 34 | ✅ |
| RQ-T124-08 | Listar | P3 | `listar` | CT-19, 23, 27 | ✅ |
| RQ-T124-09 | Retirada pendente real | P3 | `retiradaPendente` | CT-16, 25 | ✅ |
| RQ-T124-10 | Sem web nem segurança; escrita transacional | P3 | serviço | CT-23, 26 e revisão dos *imports* | ✅ |

### 9.2 Origem → requisito

| Origem | Trecho atendido nesta task | RQ |
|---|---|---|
| RF19 | Confirmar presença ou pedir reagendamento (domínio; o endpoint é da T125) | 06, 07 |
| PBI-26 | Pedidos inválidos recusados com a regra violada; situação de cada pedido | 01, 02, 04, 08 |
| Regra 1 | `AGENDADA`, futura, participação ativa, sem retirada pendente, confirmação única, sem mudar a situação | 01, 06, 09 |
| Regra 2 | Motivo de 5 ou mais, preferência opcional, um pendente por visita, visita inalterada | 02, 07 |
| Regra 8 e formato de erro | Exceção com código próprio (400, 404 ou 409) | 01, 02, 05 |
| Ajuste 6 | Estudo em recrutamento ou execução | 01, 02 |
| Convenções, Concorrência | Bloquear antes de carregar; participação → visita | 05, 06, 07 |
| Regra 7 da Sprint 3 | Dado de outra conta é 404 | 05, 08 |

O texto original da task diz que cada falha "vira 409 (ou 404)". **Valem as convenções:** `MOTIVO_OBRIGATORIO` e `DATA_PREFERIDA_NO_PASSADO` são 400.

### 9.3 Critérios de aceite

| Critério | Evidência |
|---|---|
| Cada regra violada tem código próprio e a ordem é a documentada | CT-02, 04, 07, 08 |
| A confirmação é única e não muda a situação da visita | CT-03, 14, 22, 31 |
| O pedido não altera data nem situação da visita | CT-15, 24 |

### 9.4 Cenários da seção 6 da task

| Cenário pedido | CT |
|---|---|
| Visita passada e no exato minuto; cada desfecho; participante retirado; estudo encerrado | 02 |
| Já confirmada; pedido duplicado | 03, 32 |
| De outro participante | 13, 21 |
| Retirada pendente | 02, 16, 25 |
| Motivo com 4 e 5; preferência ontem, hoje e nula | 05, 06 |
| Nenhuma falha grava dados | 17, 26 |
| Segunda de duas confirmações simultâneas | 31 |

"No exato minuto": a visita aparece em próximas (`>= agora`, T116), mas não pode ser confirmada (`> agora`). É o que a task e o RQ-01 pedem.

### 9.5 Quem consome o que a T124 entrega

| Entrega | Consumidores |
|---|---|
| `confirmarPresenca`, `pedirReagendamento`, `listar` e o contrato de retorno | T125 |
| `podeConfirmar`, `podePedirReagendamento` | T125; a T126 usa pelo DTO |
| Códigos e mensagens | T125, T126, T127 |
| Parâmetro `retiradaPendente` | T136 |
| `CenarioSolicitacao` e `SolicitacaoConcorrenciaTest` | T127, T130, T134 |
| Padrão "ids, bloqueio, leitura" | T130, T136, T138 |

### 9.6 Convenção de rastro

- Javadoc das classes novas cita `T124`; cada `@DisplayName` começa com `T124 RQ-NN (CT-xx)`.
- Commits `feat(T124): ...`, `test(T124): ...` e `docs(T124): ...`.
- O PR traz a matriz 9.1, a cobertura, o resultado da prova de sensibilidade e a tabela da seção 11.
- No fim: coluna Estado, situação no documento da task e no README da Sprint 4.

## 10. Riscos

| ID | Risco | Mitigação ou destino |
|---|---|---|
| R1 | ~~PR #61 demora~~ | Resolvido: integrado em 01/12 |
| R2 | Entidade carregada antes do bloqueio por uma mudança futura | CT-12, CT-31 e Javadoc em `bloquear` |
| R3 | O encerramento bloqueia só o estudo. Um pedido em andamento pode ler o estado antigo e ficar `PENDENTE` depois de a T130 recusar os pendentes | Não bloquear o estudo aqui: criaria um nível fora da ordem das convenções e serializaria os participantes do estudo. **Levar à T130** (RQ-T130-10 e 12) |
| R4 | Até a T130 ligar `limparConfirmacao`, o reagendamento direto mantém a confirmação, e confirmar a data nova dá `PRESENCA_JA_CONFIRMADA` | Comportamento conhecido; registrar no PR e no bastão. Não corrigir fora da T130 |
| R5 | O teste determinístico fica instável por tempo (máquina com pouca memória, como no registro da T122) | A espera só afirma que B **não terminou**; o resultado vem de `get` com limite folgado. Observar o tempo limite de bloqueio do H2 |
| R6 | Passa no H2 e falha no PostgreSQL | P6; limpeza na ordem das FKs |
| R7 | `PARTICIPANTE_RETIRADO` também é usado no agendamento quando o candidato não está incluído | A T124 usa só `participacao.estaRetirada()`, como o RQ-01 define |
| R8 | Prazo de 24/11 vencido; T125 e os PBIs seguintes esperam | PR pequeno; ordem de corte na seção 7 |
| R9 | O PO muda o ajuste 6 depois | A condição está em um só ponto da sequência comum |

## 11. O que passa adiante

| # | Para | Item |
|---|---|---|
| H1 | T125 | Montar as respostas com o retorno já inicializado; `MinhaVisitaResponse` pede ainda os nomes das atividades |
| H2 | T125 | `@Size(max = 500)` no motivo, **sem** `@NotBlank`, para ausente e curto darem `MOTIVO_OBRIGATORIO` na ordem certa |
| H3 | T125 | CT-08, se não entrar aqui; mensagens iguais aos exemplos do Swagger |
| H4 | T127 | Estender `SolicitacaoConcorrenciaTest` (quatro requisições) em vez de criar; reaproveitar `CenarioSolicitacao` |
| H5 | T130 | R3 (corrida com o encerramento) e R4 (`limparConfirmacao`) |
| H6 | T136 | Seguir a seção 5 para `validarPedidoRetirada` e `pedirRetirada` |

A nota de bastão do PBI-26 é da T128.

## 12. Decisões para a revisão do PR

| # | Decisão | Alternativa descartada |
|---|---|---|
| D1 | Manter as assinaturas dos RQ-01 e 02, com booleanos soltos | Um record de contexto: leria melhor, mas muda a assinatura documentada. O risco de trocar argumentos é coberto por um impedimento por vez (CT-02) |
| D2 | Guarda de 500 caracteres na regra, com `VALIDACAO_CAMPOS` | Só o `@Size` da T125: chamada direta ao serviço terminaria em erro do banco |
| D3 | O serviço devolve entidades inicializadas | Devolver DTO (são da T125) ou ligar `open-in-view` |
| D4 | `Violacao` privada, com os códigos em constantes `String` | Enum público de erros: foge do padrão do projeto |
| D5 | Concorrência testada no serviço, de forma determinística | Esperar a T127: a task já pede a prova de leitura após o bloqueio |
| D6 | Redeclarar códigos no domínio e conferir a igualdade | Importar de serviços, ou refatorar três serviços da Sprint 3 |

## 13. Definition of Done

- [ ] RQ-01 a RQ-10 atendidos, com a matriz 9.1 atualizada
- [ ] H2 e PostgreSQL verdes, CI verde, cobertura mínima de 80% (fatia: 90%)
- [ ] Prova de sensibilidade registrada e mutações desfeitas
- [ ] Falhas registradas antes de corrigidas
- [ ] CT-08 executado
- [ ] Tabela da seção 11 no PR; revisão por I4
- [ ] RF01 a RF18 sem regressão
