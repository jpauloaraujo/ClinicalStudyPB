# Conteúdo do relatório de recrutamento e acompanhamento (RF22)

> **Sprint 4** · PBI-30 · T150 · Responsável: I3
> **Situação:** conteúdo e contrato **escritos** e **confirmados pelo PO** em 09/12/2026 (seção 9).
> Contrato: operações 12 a 14 do [`openapi-sprint4.yaml`](../api/openapi-sprint4.yaml) · DTO `RelatorioEstudoResponse` · base: [regra 7 do planejamento](Planejamento_Sprint_4_ClinicalStudyPB.md) e [convenções da Sprint 4](../design/sprint4/00-convencoes-e-contrato-compartilhado.md) (ajustes 10, 11, 12 e 22).

Este documento é a fonte única do que o relatório mostra. As consultas (T151), os CSV (T152), os endpoints (T153), a tela e a impressão (T154), os testes (T155) e o E2E (T156) seguem estas seções, fórmulas e colunas sem reescrevê-las. Onde o número coincide com o painel, a definição é a de [`indicadores-do-painel.md`](indicadores-do-painel.md).

## 1. Visão geral

| Saída | Operação | Formato | Quem usa |
|---|---|---|---|
| Relatório em tela e para impressão | 12 · `GET /api/estudos/{estudoId}/relatorio?de&ate` | JSON (`RelatorioEstudoResponse`) | Web (T154) |
| Recrutamento em CSV | 13 · `GET /api/estudos/{estudoId}/relatorio/recrutamento.csv?de&ate` | `text/csv` | Botão "Exportar recrutamento" |
| Acompanhamento em CSV | 14 · `GET /api/estudos/{estudoId}/relatorio/acompanhamento.csv?de&ate` | `text/csv` | Botão "Exportar acompanhamento" |

- **Gerado na hora, sem armazenar** (regra 7). Cada pedido calcula tudo de novo, com **um único "agora"** lido uma vez do `Clock` da aplicação (regra C1 do painel). Esse instante sai em `cabecalho.geradoEm` e é o mesmo nas três saídas de um mesmo pedido.
- **Perfis:** pesquisador e coordenador (`Permissoes.LEITURA`); administrador e participante recebem 403.
- **Nenhum nome de participante.** O relatório e os CSV trazem só o **código** (`CAND-005`). O nome fictício do candidato não aparece em nenhuma seção, nem nas retiradas (RQ-T150-07).
- **Aviso fixo** em todas as saídas: "Dados fictícios, gerados para fins acadêmicos." (`RelatorioEstudoResponse.AVISO_DADOS_FICTICIOS`).

## 2. Cabeçalho (`cabecalho`)

| Campo | Conteúdo | Origem |
|---|---|---|
| `estudoId`, `titulo` | Identificação do estudo | `Estudo` |
| `status` | Estado do estudo (`PLANEJAMENTO`, `RECRUTAMENTO`, `EXECUCAO`, `ENCERRADO`) | `Estudo.status` |
| `responsavel` | Nome do responsável pelo estudo | `Estudo.responsavel.nome` |
| `dataInicio`, `dataFim` | Datas previstas do estudo | `Estudo` |
| `periodoDe`, `periodoAte` | Período pedido; **nulos** sem período | parâmetros `de` e `ate` |
| `geradoPor` | Nome do usuário que gerou (o do token) | usuário autenticado |
| `geradoEm` | Instante da geração, no fuso do centro | `Clock` |
| `aviso` | "Dados fictícios, gerados para fins acadêmicos." | constante |

O estudo não tem código (ajuste 11): ele é identificado pelo título e pelo id.

## 3. Recrutamento (`recrutamento`)

### 3.1 Funil

Sem período, os cinco números saem da contagem por situação do `PainelService`, **pela mesma fórmula do funil do painel** (T146), para o relatório e o painel nunca divergirem (RQ-T150-02):

| Etapa | Campo | Fórmula (sobre as contagens por `SituacaoCandidato`) |
|---|---|---|
| Cadastrados | `cadastrados` | `total` = soma das seis situações |
| Avaliados | `avaliados` | `elegivel + naoElegivel + consentido + incluido` |
| Elegíveis | `elegiveis` | `elegivel + consentido + incluido` |
| Com consentimento | `comConsentimento` | `consentido + incluido` |
| Incluídos | `incluidos` | `incluido` |

Sem período, o funil é **decrescente** (cada etapa contém a seguinte).

### 3.2 Critérios que causaram inelegibilidade (`criteriosDeInelegibilidade`)

- Contam só candidatos cuja **avaliação vigente** é `REPROVADO`; avaliações antigas (substituídas por uma reavaliação) não contam.
- Cada critério que reprovou o candidato conta **1** para aquele critério, pela mesma lógica da `RegraElegibilidade`: critério de **inclusão** determinante não atendido e critério de **exclusão** que se aplica. Um candidato reprovado por dois critérios conta nos dois.
- Ordem: `quantidade` decrescente e, no empate, título em ordem alfabética (sem diferenciar maiúsculas e minúsculas). Só aparecem critérios com `quantidade ≥ 1`; sem reprovações, a lista é vazia.
- Cada item traz `criterioId`, `titulo`, `tipo` (`INCLUSAO` ou `EXCLUSAO`) e `quantidade`.

## 4. Acompanhamento (`acompanhamento`)

### 4.1 Visitas por visita prevista (`visitas` e `totais`)

Uma linha para **cada visita prevista** do estudo, na ordem da visita (`ordem` a partir de 1), mesmo que ninguém a tenha agendado. As colunas usam as definições do painel (seção 4 de `indicadores-do-painel.md`), aplicadas a uma visita prevista de cada vez:

| Coluna | Definição | Participações |
|---|---|---|
| `realizadas` | `situacao = 'REALIZADA'` | todas |
| `ausentes` | `situacao = 'AUSENTE'` | todas |
| `canceladas` | `situacao = 'CANCELADA'`, inclusive pela retirada | todas |
| `pendentes` | `AGENDADA` com data e hora `>= agora` | só `ATIVO` |
| `atrasadas` | `AGENDADA` com data e hora `< agora` | só `ATIVO` |
| `naoAgendadas` | participantes ativos que ainda não têm essa visita agendada (em qualquer situação) | só `ATIVO` |

`atrasadas` e `naoAgendadas` são o **ajuste 12**: sem elas os totais não seriam iguais aos do painel. `totais` é a soma de cada coluna; **sem período, `totais` é igual a `visitas.*` do painel** (`realizadas`, `ausentes`, `canceladas`, `pendentes`, `atrasadas`, `naoAgendadas`), o que a T155 confere.

### 4.2 Taxa de comparecimento (`taxaComparecimento`)

`round(100 × realizadas ÷ (realizadas + ausentes))`, **inteiro de 0 a 100**, calculada sobre os totais. Sem nenhuma realizada nem ausente, é `null` (a tela e o CSV mostram "—"). Canceladas, pendentes e atrasadas não entram. É a mesma taxa do app (T118).

### 4.3 Retiradas (`retiradas`)

Uma linha para cada retirada do estudo, da **mais antiga para a mais recente** (empate: código do participante): `participanteCodigo`, `dataRetirada`, `motivo` e `solicitante` (`PARTICIPANTE`, `PESQUISADOR` ou `COORDENACAO`). Só o código, nunca o nome.

### 4.4 Pedidos do participante (`pedidos`)

Solicitações do estudo contadas por **tipo** (`reagendamento`, `retirada`) e **situação**: `pendentes` (`PENDENTE`), `atendidos` (`ATENDIDA`) e `recusados` (`RECUSADA`). Sem período, `pendentes` é igual a `pedidos.reagendamentoPendentes` e `pedidos.retiradaPendentes` do painel.

## 5. Período (`de` e `ate`)

`de` e `ate` são **opcionais**, **inclusivos** e em `aaaa-mm-dd`. O `ate` inclui o **dia inteiro** (até 23:59:59). Um só deles vale como limite aberto do outro lado. `de` posterior a `ate`, ou data malformada, é 400 `PARAMETRO_INVALIDO`.

Cada número é filtrado pela data do **fato que ele conta** (RQ-T150-04):

| O que é contado | Data usada no período |
|---|---|
| Cadastrados, avaliados, elegíveis, com consentimento e critérios de inelegibilidade | Data de **cadastro** do candidato (`candidatos.criado_em`, ajuste 10) |
| Incluídos | Data de **inclusão** da participação |
| Realizadas, ausentes, canceladas, pendentes e atrasadas | Data **agendada** da visita |
| Não agendadas | Data **sugerida**: inclusão do participante + dia previsto da visita |
| Retiradas | Data da **retirada** |
| Pedidos (por tipo e situação) | Data de **criação** do pedido |

Consequências que o relatório e a tela devem explicar (seção 8 do design):

- **O funil com período pode não ser decrescente.** Cadastrados, avaliados, elegíveis e com consentimento olham os candidatos cadastrados no período; incluídos olha as inclusões no período, que podem ser de candidatos cadastrados antes. Por isso, com período, `incluidos` pode ser maior que `comConsentimento`. A tela mostra uma nota com essa explicação (T154).
- **Candidato antigo sem data de cadastro** (`criado_em` nulo, RQ-T150-05) **entra só no relatório sem período**. Com qualquer `de` ou `ate`, ele não é contado em nenhuma etapa do funil nem nos critérios.
- A taxa de comparecimento e os totais usam apenas as visitas do período.
- O cabeçalho repete `periodoDe` e `periodoAte`; sem período, ambos são `null` e o relatório vale para o estudo inteiro (os números do painel).

## 6. CSV

Formato comum (RQ-T152): UTF-8 **com BOM**, separador `;`, fim de linha `\r\n`, cabeçalhos em português, datas `dd/mm/aaaa` e data e hora `dd/mm/aaaa HH:mm`. Campos com `;`, aspas ou quebra de linha são cercados de aspas (aspas duplicadas). Campo de **texto** que começa com `=`, `+`, `-`, `@`, tabulação ou retorno recebe um `'` antes, para o Excel não tratar um motivo livre como fórmula (ajuste 22). Taxa nula aparece como "—".

Nome do arquivo (ajuste 11): `relatorio-<recrutamento|acompanhamento>-<8 primeiros caracteres do id do estudo>-<aaaa-mm-dd>.csv`.

**Bloco de abertura** (igual nos dois arquivos), uma informação por linha, e depois uma linha em branco:

1. `Dados fictícios, gerados para fins acadêmicos.`
2. `Estudo; <título>`
3. `Período; <dd/mm/aaaa a dd/mm/aaaa | a partir de … | até … | Estudo inteiro>`
4. `Gerado por; <nome>`
5. `Gerado em; <dd/mm/aaaa HH:mm>`

### 6.1 CSV de recrutamento (`seção; item; quantidade`)

| seção | item | quantidade |
|---|---|---|
| `Funil` | `Cadastrados` | `cadastrados` |
| `Funil` | `Avaliados` | `avaliados` |
| `Funil` | `Elegíveis` | `elegiveis` |
| `Funil` | `Com consentimento` | `comConsentimento` |
| `Funil` | `Incluídos` | `incluidos` |
| `Critérios de inelegibilidade` | `<título> (<Inclusão|Exclusão>)` | `quantidade`, uma linha por critério, na ordem da seção 3.2 |

### 6.2 CSV de acompanhamento

Quatro blocos, separados por uma linha em branco, cada um com a sua linha de cabeçalho:

1. **Visitas**: `visita; realizadas; ausentes; canceladas; pendentes; atrasadas; não agendadas`, uma linha por visita prevista (na ordem) e a última linha `Total`.
2. **Comparecimento**: `indicador; valor` com a linha `Taxa de comparecimento; <n>%` (ou `—`).
3. **Retiradas**: `participante; data da retirada; motivo; solicitante`, uma linha por retirada. O solicitante sai em português (`Participante`, `Pesquisador`, `Coordenação`).
4. **Pedidos**: `tipo; pendentes; atendidos; recusados`, uma linha para `Reagendamento` e outra para `Retirada`.

Bloco sem linhas (por exemplo, sem retiradas) mantém o cabeçalho e não tem linhas de dados.

## 7. Exemplo com os dados de demonstração

Estudo "Demo - Solicitações do participante" (banco novo com `R__demo_26` e `R__demo_28`, sem período), com os números da seção 7 de `indicadores-do-painel.md`:

- **Funil:** cadastrados 5, avaliados 5, elegíveis 5, com consentimento 5, incluídos 5 (os cinco candidatos estão `INCLUIDO`).
- **Visitas:** realizadas 1, ausentes 0, canceladas 1, pendentes 5, atrasadas 1, não agendadas 5. Taxa de comparecimento: `round(100 × 1 ÷ (1 + 0))` = **100**.
- **Retiradas:** `CAND-005`, solicitada pelo `PARTICIPANTE`.
- **Pedidos:** reagendamento 2 pendentes; retirada 1 pendente e 1 atendida.

O JSON completo está no exemplo do schema `RelatorioEstudoResponse` do contrato. Os números valem no dia da carga; depois de alguns dias as visitas futuras viram atrasadas.

## 8. Fora do relatório

Pedidos individuais, visitas por participante, notas de resultados das avaliações e qualquer dado que identifique o participante além do código ficam de fora: o relatório é um resumo (RF22, "relatório simplificado").

## 9. Validação do PO (RQ-T150-08)

**Situação: confirmada.** O conteúdo acima segue o texto do planejamento (T150) e as definições já confirmadas do painel. O PO confirmou os cinco pontos abaixo como propostos, sem mudança no planejamento.

| # | Pergunta | Decisão |
|---|---|---|
| 1 | As seções (cabeçalho, recrutamento, acompanhamento) e as colunas bastam para o relatório simplificado? | **Sim**, como nas seções 2 a 4 |
| 2 | O período filtra cada número pela data do fato (tabela da seção 5), e candidato antigo sem data de cadastro só aparece sem período? | **Sim** |
| 3 | Aceita-se que, com período, o funil deixe de ser decrescente, com uma nota na tela? | **Sim.** A fórmula dos incluídos (data de inclusão) não muda: o funil segue como o planejamento organizou |
| 4 | A taxa de comparecimento desconsidera canceladas e fica "—" sem realizadas nem ausentes? | **Sim** |
| 5 | O relatório mostra só o código do participante, nunca o nome? | **Sim** |

| Data | Quem | Resposta | Mudou alguma definição? |
|---|---|---|---|
| 09/12/2026 | PO, informado pelo responsável da T150 (I3) | Confirmou os cinco pontos como propostos | Não |

Uma mudança futura em qualquer definição entra **neste arquivo, no contrato e no `RelatorioService` no mesmo Pull Request**, junto com os testes.

## 10. Implementação (T151)

`RelatorioService` (`service/RelatorioService.java`) monta o relatório e a `Candidato.criadoEm` (migration `V7_30_1`) guarda a data de cadastro. Cada bloco usa o `PainelService` sem período e as mesmas definições, com limites de data, com período:

| Bloco | Sem período | Com período |
|---|---|---|
| Funil | `PainelService.candidatos` e a fórmula por situação da seção 3.1 | `CandidatoRepository.contarPorSituacaoNoEstudoCadastradosEntre` (cadastro em `[de, ate]`); incluídos por `ParticipacaoRepository.contarIncluidosEntre` (data de inclusão) |
| Critérios | `AvaliacaoElegibilidadeRepository.reprovadasVigentesDoEstudo` e a própria `RegraElegibilidade` sobre as respostas | idem, só candidatos cadastrados no período |
| Visitas por visita prevista | `VisitaAgendadaRepository.contarParaORelatorio` (mesmos `SUM(CASE)` do painel, agrupado por visita prevista); `totais` vêm de `PainelService.visitas` | a mesma consulta com a data agendada em `[de, ate]`; `totais` é a soma das linhas |
| Não agendadas | pares participante ativo × visita prevista sem agendamento (`listarNaoAgendadasDeAtivos`) | os mesmos pares, filtrados em memória pela data sugerida (`inclusão + dia previsto`) |
| Retiradas | `RetiradaParticipacaoRepository.listarDoEstudoParaORelatorio`, por data e código | idem, com a data da retirada em `[de, ate]` |
| Pedidos | `contarPorTipoESituacaoNoEstudo`; as pendentes são as de `PainelService.pedidos` | idem, com a data de criação em `[de, ate]` |

- O "agora" é lido **uma vez** (`PainelService.agora()`), vai para todas as consultas e para `geradoEm`.
- **Número de consultas fixo** (RQ-T151-12): independe de participantes, candidatos e visitas agendadas; o `RelatorioServiceTest` confere com e sem período.
- Sem período, `totais` e funil são **iguais aos do painel** (o teste compara os dois serviços); com período, as definições são as mesmas e só os limites mudam.
- `de` posterior a `ate`: `ValidacaoRegraException` com `PARAMETRO_INVALIDO`; estudo inexistente: `RecursoNaoEncontradoException` (404). Os endpoints chegam na T153.
- **Data de cadastro** (`V7_30_1`): `candidatos.criado_em`, preenchida para os antigos com a menor data entre a avaliação mais antiga, o consentimento e a inclusão (nula se não houver nenhuma); candidato novo recebe a data do `Clock` em `CandidatoService.criar`, e a API não a aceita nem a devolve. Os candidatos de demonstração são datados no fim de `R__demo_28_pedidos_retirada.sql`.
- Testes: `RelatorioServiceTest`, `MigracaoSeguraTest` (`V7_30_1`), `CandidatoServiceTest` e `DemoCadastroDosCandidatosTest`.

