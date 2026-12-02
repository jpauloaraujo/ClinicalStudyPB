# T126 · Plano de implementação: telas do app para confirmar presença e pedir reagendamento

> **Sprint 4** · PBI-26 · RF19 · **Estimativa:** 4h · **Prazo no planejamento:** Qua 25/11/2026
> **Plano escrito em:** 01/12/2026 · **Situação:** implementado em 01/12/2026 (ver a seção 13, com o que mudou em relação ao plano); falta a verificação em emulador e contra a API real, o Pull Request e a revisão
> **Fontes:** [documento da task](T126-telas-do-app-confirmar-presenca-e-pedir-reagendamento.md), [convenções](00-convencoes-e-contrato-compartilhado.md), [plano da T125](T125-plano-de-implementacao.md), [T127](T127-testes-de-backend-e-de-componente-do-rf19-no-app.md), [T128](T128-e2e-mobile-capturas-dados-de-demonstracao-e-passagem-de-bastao.md), [T139](T139-tela-do-app-solicitar-retirada.md) e o código atual de `mobile/ClinicalStudyPB/src`.

## 1. Escopo

**Entra (11 requisitos, RQ-T126-01 a 11):** módulo de API das três operações, detalhe da visita com botões e selos, formulário de reagendamento, "Meus pedidos" (acesso pelo Perfil), selos nos cartões, recarga das próximas ao voltar o foco, mapa de mensagens por código, mocks das três rotas e os testes mínimos de cada peça.

**Não entra:** botão e tela de retirada (T139), matriz completa de testes de componente (T127), E2E Maestro e capturas (T128), qualquer mudança de backend, biblioteca de seletor de data.

## 2. Dependências

| Dependência | Estado | Consequência |
|---|---|---|
| **T125** (endpoints, tipos gerados, campos novos de `MinhaVisita`) | **Integrada na branch**: `schema-sprint4.d.ts` e `dados.ts` já têm `podeConfirmar`, `pedidoPendente` etc. | Nada a esperar. Os tipos de `MinhaSolicitacaoResponse` e `PedidoReagendamentoRequest` já existem |
| **T127-app** (testes de componente) | Depende **desta** | Ver seção 9: a T126 não cria os dois arquivos de teste que a T127 lista, para as duas sessões não colidirem |
| **T128** (Maestro, capturas) | Depende desta | Os `testID` da seção 8 são contrato com a T128 |
| **T139** (retirada) | Posterior | Reaproveita `solicitacoesApi`, `useEnvio`, `CartaoSolicitacao` e o mapa de mensagens (seção 4) |

**Paralelismo com a T127-backend:** sem arquivos em comum (esta task só mexe em `mobile/`). Usar worktree ou branch própria. A alteração de `SolicitacaoMeEndpointTest.java` (teste dos 409) que está sem commit na branch atual é da T127 e **não deve entrar** nos commits da T126.

## 3. Estratégia de branch

- `feat/task126-telas-rf19-no-app`, a partir de `feat/task125-endpoints-me-rf19` (a T125 ainda não está na `develop`). Rebasear na `develop` depois do merge da T125.
- Não levar `.claude/agents/` nem `docs/tutorial-inicializacao.md`. Este plano entra no primeiro commit `docs(T126)`.
- Commits `feat(T126)`, `test(T126)`, `docs(T126)`, um por passo da seção 10.

## 4. Desenho

### 4.1 Camadas

```
telas (src/app)           só orquestram: leem parâmetros, chamam hooks, desenham componentes
  ├─ visitas/[visitaId]   detalhe: AcoesDaVisita + SelosDaVisita + aviso
  ├─ visitas/reagendar    FormularioReagendamento
  ├─ pedidos              ListaPedidos → CartaoSolicitacao
  └─ (tabs)/visitas       ListaProximas (recarrega no foco)
componentes               sem regra e sem chamada de API (recebem dados e callbacks)
hooks/useEnvio            estado de envio (enviando, erro, tentar), reaproveitável por qualquer ação
hooks/useConsulta         carregar, erro, puxar para atualizar, tentar de novo (para as telas novas)
utils/solicitacoes.ts     funções puras: rótulos, tons, selos, mensagens por código, erro de campo
utils/datas.ts            + mascararData, converterDataDigitada (função pura, "hoje" injetável)
api/solicitacoes.ts       solicitacoesApi: confirmar, pedirReagendamento, listar
api/mocks/solicitacoes.ts handler stateful das três rotas, plugado em mocks/index.ts
```

Regra de ouro (seção 5 da task): **a tela não recalcula regra**. Visibilidade dos botões vem de `podeConfirmar` e `podePedirReagendamento`; a verdade sobre o estado vem do servidor.

### 4.2 Pontos de extensão (por que o código fica extensível)

| Ponto | Como estende | Quem usa depois |
|---|---|---|
| `MENSAGEM_POR_CODIGO` (`utils/solicitacoes.ts`) | Um `Record<string,string>`; código novo é uma linha. Código desconhecido cai na mensagem do servidor | T139 acrescenta `PEDIDO_RETIRADA_PENDENTE`, `CIENCIA_OBRIGATORIA`, etc. |
| `ROTULO_*`/`TOM_*` com fallback | Mesmo padrão de `utils/visitas.ts`: valor desconhecido aparece como veio | Novos tipos e situações |
| `selosDaVisita(visita)` | Devolve uma lista `{id, rotulo, tom}`; `SelosDaVisita` só desenha a lista. "Retirada solicitada" ou outro selo é um item novo na função, sem tocar nos cartões | T139 e sprints futuras |
| `DETALHES_POR_TIPO` (`CartaoSolicitacao`) | Mapa `tipo → função que devolve as linhas de detalhe`. `REAGENDAMENTO` mostra visita e preferência; `RETIRADA` mostra só motivo. O backend já devolve `RETIRADA` em `/me/pedidos` | T139 ajusta uma entrada em vez de reescrever o cartão |
| `solicitacoesApi` | Objeto único; `pedirRetirada` entra como mais um método | T139 |
| `useEnvio(acao)` | Genérico: trava toque duplo, expõe `enviando`, converte falha em mensagem e em erro de campo | T139 e qualquer botão futuro |
| `mocks/solicitacoes.ts` | Tabela de rotas própria; `mocks/index.ts` só delega | T139 acrescenta a rota de retirada |
| Mock do `expo-router` compartilhado (`src/test/expo-router.ts`) | Um módulo com `useRouter`, `useLocalSearchParams` e `useFocusEffect` controláveis | Todos os testes de tela, inclusive os da T127 |

### 4.3 Contrato do módulo de API (`api/solicitacoes.ts`)

```ts
export type MinhaSolicitacao = components['schemas']['MinhaSolicitacaoResponse'];
export type PedidoReagendamento = components['schemas']['PedidoReagendamentoRequest'];

export const solicitacoesApi = {
  confirmar: (visitaId: string) =>
    requisitar<MinhaVisita>(`/api/me/visitas/${visitaId}/confirmacao`, { method: 'POST' }),
  pedirReagendamento: (visitaId: string, corpo: PedidoReagendamento) =>
    requisitar<MinhaSolicitacao>(`/api/me/visitas/${visitaId}/pedidos-reagendamento`,
      { method: 'POST', body: JSON.stringify(corpo) }),
  listar: () => requisitar<MinhaSolicitacao[]>('/api/me/pedidos'),
};
```

Tipos vêm de `schema-sprint4.d.ts` (a verdade do contrato), sem redeclarar campos à mão. Nenhuma chamada leva id de participante.

### 4.4 Mensagens por código (RQ-T126-08 e 09)

`mensagemDaSolicitacao(erro)`: se `erro.codigo` está em `MENSAGEM_POR_CODIGO`, usa o texto do mapa; senão usa `mensagemDaConsulta(erro)` (servidor ou genérica; sem conexão usa `MSG_SEM_CONEXAO`).

| Código | Texto para o participante |
|---|---|
| `VISITA_NAO_ESTA_AGENDADA` | Esta visita não está mais agendada. |
| `VISITA_JA_OCORREU` | A data e a hora desta visita já passaram. |
| `ESTUDO_FORA_DE_RECRUTAMENTO_OU_EXECUCAO` | O estudo não está em recrutamento ou execução. |
| `PARTICIPANTE_RETIRADO` | Sua participação neste estudo foi encerrada. |
| `RETIRADA_PENDENTE` | Há um pedido de retirada em análise; por isso esta ação está bloqueada. |
| `PRESENCA_JA_CONFIRMADA` | Sua presença nesta visita já foi confirmada. |
| `PEDIDO_REAGENDAMENTO_PENDENTE` | Já existe um pedido de reagendamento aguardando resposta para esta visita. |

`erroDeCampo(erro)` separa o que aparece **no campo** (RQ-09): `MOTIVO_OBRIGATORIO` → `motivo`; `DATA_PREFERIDA_NO_PASSADO` → `dataPreferida`; `VALIDACAO_CAMPOS` → o `campo` de `errosCampo`. Qualquer outro erro fica como aviso da tela. `401` e `403` não são tratados aqui: o cliente já os trata.

### 4.5 Estado da visita no detalhe (RQ-T126-02, 04 e 08)

Problema: o detalhe recebe a visita em parâmetro (JSON do cartão) e fica velho depois de uma ação (seção 8 da task).

Solução, em um hook `useVisitaAtual(inicial)` usado só pelo detalhe:

1. `useState` começa com a visita do parâmetro.
2. **Confirmar:** a resposta do `POST` já é a `MinhaVisita` atualizada → substitui o estado e mostra "Presença confirmada em <data e hora>" (vem de `presencaConfirmadaEm`, não de aviso).
3. **Voltar do formulário:** `useFocusEffect` recarrega a visita (`visitasApi.proximas()` e procura pelo `id`). **A primeira vez que a tela ganha foco não recarrega** (evita chamada extra e mantém os testes atuais do detalhe).
4. **Erro 409:** recarrega do mesmo modo, porque a situação mudou.
5. Se a visita **não aparece mais** nas próximas (ganhou desfecho), mantém o último estado conhecido, desliga as ações e mostra "Esta visita não está mais entre as próximas."
6. O aviso "Pedido enviado. Aguarde a resposta do coordenador." chega pelo parâmetro `aviso=pedido-enviado` na volta (ver 4.6); o selo "Reagendamento solicitado" vem do `pedidoPendente` recarregado, nunca do aviso.

### 4.6 Navegação do formulário

`/visitas/reagendar?visitaId=...&visita=<json>` (os mesmos parâmetros do detalhe). No sucesso: `router.dismissTo({ pathname: '/visitas/[visitaId]', params: { visitaId, visita, aviso: 'pedido-enviado' } })`, sem empilhar outro detalhe. **Passo 0 do plano:** conferir na documentação do Expo Router da SDK 58 (`docs.expo.dev/versions/v58.0.0/`, como manda o `AGENTS.md` do app) que `dismissTo` existe e como se comporta; se não existir, usar `router.back()` e um módulo mínimo de avisos (`publicar`/`consumir`) lido no foco do detalhe. A escolha fica isolada em uma função `voltarAoDetalheComAviso` para trocar a técnica sem mexer na tela.

### 4.7 Formulário (RQ-T126-03)

`FormularioReagendamento` é um componente de apresentação com `aoEnviar({motivo, dataPreferida})`, `enviando`, `erroMotivo`, `erroData`:

- Motivo: `TextInput` multilinha, `maxLength={500}`, contador "n/500", validação local de **5 a 500 depois do trim** (a mesma regra do servidor, só para não gastar chamada; o servidor continua a autoridade).
- Data preferida (opcional): `mascararData` insere as barras enquanto digita; `converterDataDigitada(texto, hoje)` devolve `{ iso }` ou `{ erro }` (formato, dia inexistente como 31/02, data anterior a hoje). Vazio vira "sem preferência" e o campo é omitido do corpo.
- Botão `botao-enviar-pedido` desabilitado durante o envio e enquanto o motivo está inválido; alvos de 44 pontos (`Botao` já garante); erros em texto, não só em cor.
- Fuso: "hoje" é o do aparelho; o servidor usa o de Recife. Diferença de até um dia na virada é aceita, o servidor é a autoridade e o erro dele aparece no campo.

### 4.8 Mocks (RQ-T126-11)

`mocks/solicitacoes.ts` mantém estado em memória (cópia de `proximasVisitasMock` e lista de pedidos) com `reiniciarMocks()` para isolar testes:

- `POST .../confirmacao`: 200 com a visita atualizada (`presencaConfirmadaEm`, `podeConfirmar=false`); segunda chamada dá 409 `PRESENCA_JA_CONFIRMADA`.
- `POST .../pedidos-reagendamento`: valida motivo (400 `MOTIVO_OBRIGATORIO`) e data (400 `DATA_PREFERIDA_NO_PASSADO`); cria pedido pendente, 201, e atualiza a visita (`pedidoPendente`, `podePedirReagendamento=false`); segundo pedido dá 409.
- `GET /api/me/pedidos`: do mais recente para o mais antigo; inclui um pedido ATENDIDO e um RECUSADO com resposta, para as telas aparecerem completas em demonstração.
- Uma visita fixa do mock responde sempre 409 `VISITA_JA_OCORREU` (demonstra o erro sem depender do relógio).
- Respeita `provocarErro()` e o 403 de perfil, como as demais rotas `/api/me/*`.

## 5. Arquivos

| Arquivo (`mobile/ClinicalStudyPB/src/`) | Ação |
|---|---|
| `api/solicitacoes.ts` | Criar |
| `api/mocks/solicitacoes.ts` | Criar (e `mocks/index.ts` delega) |
| `utils/solicitacoes.ts` | Criar |
| `utils/datas.ts` | Alterar: `mascararData`, `converterDataDigitada` |
| `utils/visitas.ts` | Alterar: `descricaoDaVisita` inclui os selos (RQ-05) |
| `hooks/useEnvio.ts`, `hooks/useConsulta.ts`, `hooks/useVisitaAtual.ts` | Criar |
| `components/SelosDaVisita.tsx`, `AcoesDaVisita.tsx`, `FormularioReagendamento.tsx`, `CartaoSolicitacao.tsx`, `ListaPedidos.tsx` | Criar |
| `components/CartaoVisita.tsx` | Alterar: usa `SelosDaVisita` |
| `app/visitas/[visitaId].tsx` | Alterar: botões, selos, aviso, estado atualizado |
| `app/visitas/reagendar.tsx`, `app/pedidos.tsx` | Criar |
| `app/(tabs)/visitas.tsx` | Alterar: `useFocusEffect` em `ListaProximas` |
| `app/(tabs)/perfil.tsx` | Alterar: botão `link-meus-pedidos` |
| `app/_layout.tsx` | Alterar: registrar `visitas/reagendar` e `pedidos` com `telaInterna` |
| `test/expo-router.ts` | Criar: mock compartilhado |

`ListaProximas` e `ListaHistoricoVisitas` repetem a lógica de carregar/atualizar/erro. As telas novas usam `useConsulta`; **não refatorar as antigas agora** (fora do escopo e arriscado). Fica registrado como melhoria futura.

## 6. Requisitos x onde são atendidos

| RQ | Onde |
|---|---|
| 01 | `AcoesDaVisita` (booleanos do servidor) |
| 02 | `useEnvio` + `useVisitaAtual` + texto de `presencaConfirmadaEm` |
| 03 | `FormularioReagendamento` + `converterDataDigitada` |
| 04 | `reagendar.tsx` (`dismissTo` com aviso) + recarga no foco do detalhe |
| 05 | `selosDaVisita` + `SelosDaVisita` + `descricaoDaVisita` |
| 06 | `useFocusEffect` em `ListaProximas` |
| 07 | `pedidos.tsx` + `ListaPedidos` + `CartaoSolicitacao` + `link-meus-pedidos` |
| 08 | `mensagemDaSolicitacao` + recarga da visita no 409 |
| 09 | `erroDeCampo`, `mensagemDaConsulta`, cliente (401/403) |
| 10 | `Botao` e cartões com `minHeight: 44`; textos de estado sempre com palavra |
| 11 | `mocks/solicitacoes.ts` |

## 7. Testes

Princípios: funções puras testadas sem renderizar; componentes sem API (callbacks `jest.fn`); telas com `visitasApi`/`solicitacoesApi` simulados por `jest.spyOn` (padrão de `visitas.test.tsx`); datas com fuso fixo do `jest.config.js` e `jest.useFakeTimers().setSystemTime` para "hoje". Nada depende de rede.

| Arquivo de teste (a criar) | Cobre | Casos principais |
|---|---|---|
| `utils/__tests__/solicitacoes.test.ts` | RQ-05, 08, 09, 10 | Cada código do mapa devolve o texto previsto; código desconhecido usa a mensagem do servidor; sem conexão usa `MSG_SEM_CONEXAO`; `erroDeCampo` para os 3 casos e `null` nos demais; `selosDaVisita` (nenhum, confirmada, reagendamento, ambos, ordem estável); rótulos/tons com fallback; `descricaoDaVisita` inclui os selos |
| `utils/__tests__/datas.test.ts` (acrescentar) | RQ-03 | `mascararData` ("1"→"1", "1011"→"10/11", só dígitos, corta em 8); `converterDataDigitada`: válida → ISO, vazia → sem preferência, 31/02, mês 13, ano 0000, ontem, hoje, formato incompleto |
| `api/__tests__/mocks.test.ts` (acrescentar) | RQ-11 | As três rotas via `requisitar` com mocks: 200, 201, 409 duplicado, 400 motivo, 400 data, lista ordenada, 403 de perfil, 500 simulado |
| `components/__tests__/solicitacoes-componentes.test.tsx` | RQ-01, 03, 05, 07, 10 | `AcoesDaVisita` mostra só o que os booleanos permitem e desabilita com `enviando`; `FormularioReagendamento`: motivo curto bloqueia envio, contador, `maxLength`, data inválida mostra erro no campo, corpo enviado sem `dataPreferida` quando vazia e com ISO quando preenchida; `CartaoSolicitacao`: pendente/atendido/recusado, resposta do coordenador, tipo `RETIRADA` sem campos de visita; `SelosDaVisita` com texto e tom |
| `app/__tests__/detalhe-visita-acoes.test.tsx` | RQ-01, 02, 04, 08 | Confirmar: botão desabilita durante o envio, toque duplo gera uma chamada, tela passa a mostrar "Presença confirmada em ..." e some o botão; 409 mostra a mensagem do mapa e recarrega a visita; visita some das próximas → ações desligadas; voltar com `aviso` mostra "Pedido enviado..." e o selo "Reagendamento solicitado" |
| `app/__tests__/reagendar.test.tsx` | RQ-03, 04, 09 | Envio feliz navega ao detalhe com o aviso; 400 de motivo aparece no campo; sem conexão mostra o texto padrão e mantém o texto digitado; 409 mostra a mensagem; envio desabilitado enquanto aguarda |
| `app/__tests__/pedidos.test.tsx` | RQ-07 | Carregando, vazio ("Você ainda não fez pedidos."), erro com "Tentar de novo", lista com os três estados, puxar para atualizar |
| `app/__tests__/visitas.test.tsx` (acrescentar/ajustar) | RQ-05, 06 | Cartão mostra os selos; `ListaProximas` recarrega quando o foco volta; falha na recarga mantém a lista anterior; o mock do `expo-router` passa a trazer `useFocusEffect` |
| `telas/__tests__/identificadores-e2e.test.tsx` (acrescentar) | RQ-01, 03, 07 | Os `testID` da seção 8 existem (contrato com a T128) |

**Cobertura:** meta de linhas dos arquivos novos acima de 85% (`npm test -- --coverage`; a pasta `coverage/` já existe). `npm run lint`, `npm run typecheck` e `npm test` verdes, e nenhum teste antigo alterado além do mock do `expo-router`.

## 8. Identificadores (contrato com a T128 e a T127)

`botao-confirmar-presenca`, `botao-pedir-reagendamento`, `campo-motivo`, `campo-data-preferida`, `botao-enviar-pedido`, `link-meus-pedidos`, `lista-pedidos`, `cartao-solicitacao`, `selo-presenca-confirmada`, `selo-reagendamento-solicitado`, `aviso-visita`.

## 9. Como evitar colisão com a T127

A T127 lista dois arquivos de teste do app para criar: `telas/__tests__/solicitacoes.test.tsx` e `api/__tests__/solicitacoes.test.ts`. A T126 **não** cria esses nomes: seus testes mínimos ficam nos arquivos da seção 7. A T127-app depois consolida e completa (matriz de estados, todos os códigos, "Meus pedidos" em todos os estados), reaproveitando `src/test/expo-router.ts` e os dados de `mocks`. Assim as duas sessões podem andar em paralelo sem conflito de arquivo.

## 10. Ordem de implementação (cada passo termina com lint, typecheck e testes verdes)

| # | Passo | Commit |
|---|---|---|
| 0 | Ler a documentação do Expo Router SDK 58 (`useFocusEffect`, `dismissTo`); `git status` limpo de arquivos da T127 | n/a |
| 1 | Funções puras: `utils/solicitacoes.ts`, `datas.ts`, `visitas.ts` + testes | `feat(T126)` |
| 2 | `api/solicitacoes.ts`, `mocks/solicitacoes.ts`, `mocks/index.ts` + testes de mock | `feat(T126)` |
| 3 | `test/expo-router.ts`, `hooks/*` + testes | `test(T126)` |
| 4 | Componentes de apresentação + testes | `feat(T126)` |
| 5 | Detalhe da visita (botões, selos, aviso, estado) + `_layout.tsx` | `feat(T126)` |
| 6 | Formulário `reagendar.tsx` | `feat(T126)` |
| 7 | `ListaProximas` com foco, cartões com selos | `feat(T126)` |
| 8 | `pedidos.tsx`, `link-meus-pedidos` no Perfil | `feat(T126)` |
| 9 | Verificação manual com `EXPO_PUBLIC_USE_MOCKS=true` (fluxo completo, 409 e erro 500); se houver emulador, contra a API real | n/a |
| 10 | `docs(T126)`: registro dos testes, defeitos encontrados (registrar a falha **antes** de corrigir) e marcar a task como implementada nos índices | `docs(T126)` |

## 11. Riscos e decisões

| Risco | Tratamento |
|---|---|
| `dismissTo` indisponível ou diferente na SDK 58 | Passo 0; fallback isolado em `voltarAoDetalheComAviso` |
| Mock do `expo-router` dos testes atuais não tem `useFocusEffect` | `src/test/expo-router.ts` compartilhado; ajuste só no mock, não nas asserções |
| Recarga extra no detalhe quebrar testes atuais | Primeira entrada em foco não recarrega |
| Toque duplo gerar duas confirmações | `useEnvio` ignora chamadas enquanto `enviando`; o servidor ainda responde 409 |
| Divergência de fuso na data preferida | Servidor é a autoridade; erro dele aparece no campo |
| Servidor mudar o texto das mensagens | O app usa o **código**, nunca o texto, e cai na mensagem do servidor se o código for novo |
| Visita listada deixar de existir entre listagem e ação (404) | `404` cai no texto genérico do servidor e dispara a recarga; a lista volta sem a visita |

## 12. Critérios de aceite (da task) e Definition of Done

- [ ] Confirmar e pedir reagendamento funcionam com mocks e, se houver emulador, com a API real.
- [ ] Botões somem quando a regra não permite; selos aparecem nas próximas e no detalhe.
- [ ] "Meus pedidos" mostra situação e resposta do coordenador, com os quatro estados.
- [ ] `npm run lint`, `npm run typecheck` e `npm test` verdes; cobertura registrada no PR.
- [ ] Nenhuma biblioteca nova; nenhum arquivo de `ios/` ou `android/`.
- [ ] Registro de testes em `docs/testes/testes-t126-telas-do-rf19.md` (padrão das T124 e T125), PR sem coautoria, `docs` e índices atualizados.

## 13. O que mudou em relação ao plano (registrado na implementação)

| Plano | Implementação | Motivo |
|---|---|---|
| Voltar do formulário com `router.dismissTo` e o aviso como parâmetro (seção 4.6) | `router.back()` e o aviso por um módulo mínimo, `utils/avisos.ts` (`publicarAviso` e `consumirAviso`), lido no foco do detalhe | O Expo Router da SDK 58 tem `dismissTo`, mas ele só garante chegar à rota; não está documentado que atualiza os parâmetros da tela já aberta. O módulo é determinístico e testável. A troca fica restrita a `reagendar.tsx` e `useVisitaAtual.ts` |
| Testes das telas em `app/__tests__/` | Em `telas/__tests__/` | `src/app` é a pasta de rotas: o Expo Router já listava `/__tests__/visitas.test` como rota, e arquivo de teste novo ali viraria rota nova |
| Acrescentar a `datas.test.ts` e `mocks.test.ts` | Arquivos novos: `datas-digitadas.test.ts` e `mocks-solicitacoes.test.ts`; mais `api/__tests__/solicitacoes-api.test.ts` (nome diferente do da T127) | Evita conflito com a sessão da T127 e mantém cada assunto junto |
| `situacaoMudou` não existia | Criada em `utils/solicitacoes.ts`: 409 e 404 recarregam a visita | O 404 de visita que sumiu também deixa a tela velha (risco da seção 11) |
| Mock de `expo-router` só nos testes novos | Também entrou em `visitas.test.tsx` e `identificadores-visitas-e2e.test.tsx` | `ListaProximas` passou a usar `useFocusEffect` |
| `useVisitaAtual` e `useEnvio` do plano | Como planejados; `useEnvio` devolve `null` no toque duplo | Sem mudança de desenho |

Pontos de atenção para a revisão:

- O texto do teste antigo "não tem os botões de confirmar presença e reagendar" foi reescrito, não removido (ver `docs/testes/testes-t126-telas-do-rf19.md`, seção 3).
- Fica pendente o critério de aceite "funciona contra a API real no emulador" (passo 9 do plano).
- Os identificadores da seção 8 existem nas telas; `lista-pedidos`, `cartao-solicitacao`, `selo-*`, `aviso-visita` e os de formulário são usados pelos testes, que servem de contrato para a T128.
