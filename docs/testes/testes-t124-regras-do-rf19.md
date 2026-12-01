# Testes da T124 · Regras de confirmação e de pedido de reagendamento

> Executados em 01/12/2026, na branch `feat/task124-regras-confirmacao-reagendamento`, criada a partir de `origin/develop` (`dd5723e`, já com a T122 e a T123). Casos e matriz de requisitos: [plano da T124](../design/sprint4/T124-plano-de-implementacao.md). Máquina local com JDK 23 (o CI e o Docker usam Java 21).

## 1. Resultado

| Execução | Banco | Testes | Falhas | Erros | Ignorados |
|---|---|---|---|---|---|
| Só as classes da T124 (inclui `AcessoParticipanteTest` inteiro) | H2 | 134 | 0 | 0 | 0 |
| Suíte completa (`mvnw verify -Djacoco.haltOnFailure=true`) | H2 | 1154 | 0 | 0 | 1 (anterior à T124) |
| Classes da T124 e `SolicitacaoParticipanteRepositoryTest` | PostgreSQL 16 descartável (`postgres:16-alpine`, porta 5434; o CI usa `postgres:16`) | 169 | 0 | 0 | 0 |
| Suíte completa (`mvnw test`) | PostgreSQL 16 descartável | 1154 | 0 | 0 | 1 (o mesmo) |

- **126 testes novos** (contando cada caso parametrizado): `RegraSolicitacaoTest` 51, `SolicitacaoParticipanteServiceTest` 41, `SolicitacaoParticipanteIntegracaoTest` 21, `SolicitacaoConcorrenciaTest` 10 e 3 em `AcessoParticipanteTest`.
- O único teste ignorado é o `@Disabled("T125")` do `ContratoOpenApiSprint4Test`, que já existia e é cobrado pela T125.
- **Cobertura de linhas** (JaCoCo): `RegraSolicitacao` 45/45, `SolicitacaoParticipanteService` 56/56, `AcessoParticipante` 21/21; ramos 30/30, 2/2 e 13/14. Código de negócio no total: **99,4%** (1568 de 1578 linhas).
- **Uma falha de teste durante a implementação**, registrada antes de corrigida: [D-T124-01](registro-de-defeitos.md#d-t124-01--regrasolicitacaotestmotivocurtoouembranco-esperava-erro-para-ab--cd-que-tem-6-caracteres) (erro do teste, não do código). Nenhum teste foi excluído.
- Estes resultados são locais. O resultado do CI fica registrado no Pull Request.

## 2. O que cada classe cobre

| Classe | Casos do plano | O que prova |
|---|---|---|
| `RegraSolicitacaoTest` (novo, sem Spring) | CT-01 a CT-09 | Cada impedimento sozinho, em cada operação; ordem; motivo e data; códigos e mensagens; ordem igual à do contrato da T123; `pode...` ⇔ `validar...` |
| `AcessoParticipanteTest` (alterado) | CT-10 | `idsDaVisita`: resultado, 404 com mensagem da visita, ids nulos sem consulta ao banco |
| `SolicitacaoParticipanteServiceTest` (novo, Mockito) | CT-11 a CT-19 | Sequência das chamadas (`InOrder`), nada carregado antes do bloqueio, nada gravado nas falhas, relógio e fuso |
| `SolicitacaoParticipanteIntegracaoTest` (novo, banco real) | CT-21 a CT-28 | Persistência, isolamento entre contas, retorno legível fora da transação, desfazimento real |
| `SolicitacaoConcorrenciaTest` (novo, banco real) | CT-31 a CT-36 | Disputa determinística pelo bloqueio, e largada conjunta |
| `support/CenarioSolicitacao` (novo) | — | Cria e remove, por SQL, conta, estudo, candidato, participação, visitas e pedidos. Reaproveitável pela T127, T130 e T134 |

### Como os testes foram escritos para poder falhar

- **Um impedimento por vez** (CT-02): cada caso viola só uma regra, o que também pega argumentos trocados entre `participacaoRetirada` e `retiradaPendente`.
- **Ordem por correção progressiva** (CT-04): começa com tudo violado e corrige um item por vez; a sequência observada é comparada com a lista do contrato da T123 (CT-08), que antes era comparada só com o YAML.
- **Equivalência exaustiva** (CT-09): 4 situações × 4 horários × 2 × 4 estados do estudo × 2 × 2 × 2 = 1024 combinações; em todas, `pode...` é verdadeiro se e somente se `validar...` não lança.
- **Fronteiras**: um minuto no futuro passa e o instante exato não; motivo com 4, 5, 500 e 501 caracteres; preferência de ontem, hoje e nula; fuso com `Clock` perto da meia-noite (o mesmo instante dá "hoje" diferente em Recife e em UTC).
- **Sem `@Transactional` nos testes de integração e de concorrência**: o retorno é lido fora da transação (prova que nada é preguiçoso) e o desfazimento é real. Cada conta tem um só candidato (`uk_candidatos_usuario`), por isso "duas participações" só existe no teste com Mockito.
- **Concorrência determinística**: a transação A faz a ação, segura o bloqueio e espera um sinal; o teste confere que B **não termina** em 300 ms (abaixo do tempo limite de bloqueio do H2) e só então libera A e confere o resultado de B. Duas *threads* largando juntas (CT-34) ficam como reforço, porque podem passar sem se cruzar.

## 3. Prova de sensibilidade

Um teste de concorrência que nunca falha não prova nada. Duas mutações temporárias no serviço, aplicadas e **desfeitas** (cópia conferida com `diff`; nada foi para commit):

| Mutação | Resultado | Testes que falharam |
|---|---|---|
| Trocar os dois `buscarComBloqueio` por `findById` (sem bloqueio) | **Detectada**: 7 dos 10 testes de concorrência falharam (e 34 de 41 do serviço, que conferem a sequência) | `duasConfirmacoes`, `doisPedidos`, `confirmacoesSimultaneas`, `pedidosSimultaneos`, `confirmacaoDepoisDeDesfecho`, `pedidoDepoisDeDesfecho`, `acaoDepoisDaRetirada` |
| Carregar a visita com `findById` **antes** do bloqueio (cópia velha no Hibernate) | **Detectada**: 5 dos 10 falharam | `duasConfirmacoes`, `confirmacoesSimultaneas`, `confirmacaoDepoisDeDesfecho`, `pedidoDepoisDeDesfecho`, `confirmarEPedirSimultaneos` |

A segunda mutação mostra o erro que o desenho evita. Em vez de `PRESENCA_JA_CONFIRMADA` ou `VISITA_NAO_ESTA_AGENDADA`, o participante receberia `ObjectOptimisticLockingFailureException: Query result contains conflicting version of entity already held in persistence context`, ou seja, um 500.

Em nenhuma das duas mutações falharam `aHoraDaPrimeiraConfirmacaoPrevalece` e `outroParticipanteNaoEsperaOBloqueio`: conferem outras propriedades (a versão da visita só sobe uma vez; o bloqueio é por participação, e não do estudo). Na mutação 1, também `confirmarEPedirSimultaneos` (uma ação não impede a outra) passou.

## 4. Limites conhecidos

- **Encerramento do estudo** (R3 do plano): a ação do participante bloqueia participação e visita, e o encerramento bloqueia só o estudo. Há uma janela em que um pedido lê o estado antigo e fica `PENDENTE` depois de a T130 recusar os pendentes. Não é testável aqui e foi levada à T130 (RQ-T130-10 e 12).
- **Reagendamento direto** (R4): até a T130 ligar `limparConfirmacao`, o reagendamento feito pelo coordenador mantém a confirmação, e confirmar a data nova dá `PRESENCA_JA_CONFIRMADA`.
- **Reagendamento direto concorrente**: não bloqueia a linha e usa `@Version`; a perda de versão ao confirmar vira `VISITA_ALTERADA_CONCORRENTEMENTE` (coberto no teste com Mockito; a corrida real exige o fluxo da T130).
- Os testes de concorrência dependem do tempo (300 ms de espera). A espera só afirma que B **não terminou**; o resultado vem de `get` com limite de 30 s.
- Não há teste por HTTP: endpoint, DTO e autorização são da T125, e a matriz por HTTP, da T127.

## 5. Falhas registradas

| ID | Teste | Causa | Estado |
|---|---|---|---|
| D-T124-01 | `RegraSolicitacaoTest.motivoCurtoOuEmBranco[7]` | Erro do teste: `"ab  cd"` tem 6 caracteres depois do `trim`. O valor passou a um caso **válido**; nada foi excluído | Fechado |

Detalhes no [registro de defeitos](registro-de-defeitos.md).
