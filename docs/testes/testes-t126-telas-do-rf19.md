# Testes da T126 · Telas do app: confirmar presença e pedir reagendamento

> Executados em 01/12/2026, na branch `feat/task126-telas-rf19-no-app`, criada a partir de `feat/task125-endpoints-me-rf19`. Plano: [T126-plano-de-implementacao.md](../design/sprint4/T126-plano-de-implementacao.md). A matriz completa de componentes do RF19 é da T127-app; aqui está o mínimo de cada peça.

## 1. Resultado

| Execução | Testes | Falhas | Ignorados |
|---|---|---|---|
| App: `npm test` (27 suítes) | 333 | 0 | 0 |
| App: `npm run typecheck` e `npm run lint` | — | 0 erros | — |

- **122 testes novos** (211 da T125 → 333): funções puras 44 (`solicitacoes` 26 e `datas-digitadas` 18), mocks 13, API real 5, componentes 23 e telas 37 (detalhe 13, reagendar 12, pedidos 8 com o Perfil, selos e foco 4).
- **Cobertura do app** (`npm test -- --coverage`): 95,9% das instruções, 97,4% das linhas. Arquivos novos: `utils/solicitacoes.ts` 100%, `utils/datas.ts` 100%, `AcoesDaVisita`, `SelosDaVisita`, `FormularioReagendamento` 100% das linhas, `ListaPedidos` 88,9%, `useEnvio` e `useConsulta` com as linhas cobertas.
- Resultado local; o do CI fica no Pull Request. Não houve execução em emulador nem contra a API real (ver seção 4).

## 2. O que cada arquivo cobre

| Arquivo | Requisitos | O que prova |
|---|---|---|
| `utils/__tests__/solicitacoes.test.ts` | RQ-05, 07, 08, 09 | Texto do mapa para cada um dos 7 códigos de 409; código novo cai na mensagem do servidor; "Erro 500 na API." vira o texto genérico; sem conexão; `erroDeCampo` (motivo, data, `VALIDACAO_CAMPOS`, e os casos que não são de campo); selos (nenhum, um, dois, ordem estável); descrição lida pelo leitor de tela; rótulos com valor desconhecido; aviso entre telas lido uma só vez |
| `utils/__tests__/datas-digitadas.test.ts` | RQ-03 | Máscara `dd/mm/aaaa`; data vazia; válida; 29/02; formato errado; dia e mês inexistentes; ontem recusado, hoje aceito em qualquer hora; `formatarDataSimples` sem efeito de fuso |
| `api/__tests__/mocks-solicitacoes.test.ts` | RQ-11 | As três rotas do mock: 200, 201, 409 duplicado, 400 motivo e data, 404, 401, 500 simulado, lista ordenada, visita fixa que sempre dá `VISITA_JA_OCORREU`, reinício do estado |
| `api/__tests__/solicitacoes-api.test.ts` | RQ-09 | Método, caminho, corpo e token das três chamadas; sem id de participante; 409 vira `ErroApi` com o código; 401 e 403 acionam o cliente |
| `components/__tests__/solicitacoes-componentes.test.tsx` | RQ-01, 03, 05, 07, 10 | Os 4 pares de booleanos nos botões; desabilitado no envio; selos; formulário (contador, limite de 500, motivo curto, trim, data com barras e convertida, data inexistente ou passada, data incompleta só cobrada ao enviar, erro do servidor, bloqueio no envio); cartão de pedido (pendente, atendido, recusado, resposta, retirada sem visita, tipo e situação desconhecidos) |
| `telas/__tests__/detalhe-visita-acoes.test.tsx` | RQ-01, 02, 04, 08, 09 | Botões pelos booleanos; abrir o formulário; sem recarga no primeiro foco; confirmar com toque duplo (uma chamada) e texto "Presença confirmada em ..."; 409 com mensagem do mapa e recarga; visita que sai das próximas; código novo; sem conexão e nova tentativa; volta do formulário com aviso e selo vindos do servidor; recarga com falha silenciosa; nova ação limpa o aviso |
| `telas/__tests__/reagendar.test.tsx` | RQ-03, 04, 09 | Envio só com motivo, com data (aaaa-mm-dd), sem histórico de navegação; toque duplo; 400 no campo (motivo, data, `VALIDACAO_CAMPOS`); 409; sem conexão mantendo o texto; erro anterior some; sem dados da visita |
| `telas/__tests__/pedidos.test.tsx` | RQ-07 | Carregando, vazio, três estados com resposta e na ordem da API, erro genérico e "Tentar de novo", sem conexão, puxar para atualizar, falha com lista na tela; botão "Meus pedidos" no Perfil |
| `telas/__tests__/proximas-selos-e-foco.test.tsx` | RQ-05, 06 | Selos nos cartões e no rótulo de acessibilidade; recarrega a cada foco; recarga com falha mantém a lista |

## 3. Testes antigos alterados (registro)

| Arquivo | Mudança | Motivo |
|---|---|---|
| `app/__tests__/visitas.test.tsx` | O teste "não tem os botões de confirmar presença e reagendar (RF19, Sprint 4)" passou a usar uma visita com `podeConfirmar` e `podePedirReagendamento` falsos. O `jest.mock('expo-router')` ganhou `useFocusEffect` | A premissa do T117 (o detalhe nunca tem ações) deixou de valer **por desenho da T126**: os botões seguem os booleanos do servidor. O teste não foi excluído: continua provando que, sem permissão, não há botão |
| `telas/__tests__/identificadores-visitas-e2e.test.tsx` | O mock de `expo-router` ganhou `useFocusEffect` | `ListaProximas` agora recarrega no foco (RQ-06) |

Nenhuma asserção antiga foi enfraquecida. Os arquivos `estudos`, `identificadores-e2e`, `inicio-e-perfil` e `login` aparecem como modificados no Git só por fim de linha (nenhum conteúdo mudou) e não entram no commit.

## 4. Defeitos e falhas durante a implementação

- **D-T126-01 (teste, fechado):** a primeira execução do teste "desabilita durante o envio, ignora o toque duplo..." do detalhe estourou o tempo (30 s). Causa: `aoConfirmar` recebia a função assíncrona diretamente, então o `onPress` devolvia uma promessa pendente e o `fireEvent` assíncrono do Testing Library esperava por ela. Correção: a tela passa `() => void confirmar()`, o mesmo padrão dos demais botões. Não era defeito do usuário final, mas a correção deixa o código mais robusto. **Registro feito depois da correção** (a falha foi vista e corrigida na mesma rodada, antes de ser escrita aqui).
- Primeira execução da suíte inteira: 33 testes antigos falharam porque o mock de `expo-router` dos testes de visitas não tinha `useFocusEffect` (o app passou a usá-lo). Corrigido no mock, sem mudar asserções (seção 3). Um teste antigo falhou por causa da premissa descrita na seção 3.

## 5. O que não foi verificado

- Fluxo em emulador ou dispositivo e contra a API real (critério de aceite da task): **pendente**. O app foi exercitado só com testes e com os mocks. É o passo 9 do plano.
- O comportamento real de `router.back()` com o aviso entre telas depende do foco do Expo Router; foi coberto com o mock do `useFocusEffect`, não no navegador real.
- O Expo Router tem `dismissTo`, mas o plano foi alterado para `back()` com aviso por módulo (ver o plano, seção 13).
