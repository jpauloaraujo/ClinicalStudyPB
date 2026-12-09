# Testes da T127 (app) · RF19: conferência de lacunas do RQ-T127-07

> Conferência feita em 01/12/2026 sobre a branch `feat/task126-telas-rf19-no-app` (`2496fcf`), em um worktree limpo (`ClinicalStudyPB-t126`). Complementa o [registro do backend](testes-t127-backend.md). Plano: [T127 (backend)](../design/sprint4/T127-backend-plano-de-implementacao.md); task: [T127](../design/sprint4/T127-testes-de-backend-e-de-componente-do-rf19-no-app.md).

## 1. Conclusão

Os testes que a **T126** escreveu já cobrem todos os itens do RQ-T127-07. **Nenhum teste novo foi escrito** na T127-app: criar `solicitacoes.test.tsx` e `solicitacoes.test.ts` só para igualar os nomes que a task cita duplicaria casos. O mapeamento está na seção 3.

## 2. Resultado

| Execução | Suítes | Testes | Falhas |
|---|---|---|---|
| `npm test` | 27 | 333 | 0 (19 s) |
| `npm test -- --coverage --testTimeout=120000` | 27 | 333 | 0 |
| `npm test -- --coverage` (timeout padrão de 30 s) | 27 | 333 | **3** por tempo esgotado: [D-T127-01](registro-de-defeitos.md#d-t127-01--com-cobertura-ligada-o-primeiro-teste-de-três-arquivos-estoura-30-s) (ambiente, não código) |
| `npm run typecheck` | — | — | 0 erros |

Cobertura do app (Jest, todas as suítes): **97,4% das linhas, 90,5% dos ramos** (792 de 813 linhas). Arquivos do RF19:

| Arquivo | Linhas | Ramos |
|---|---|---|
| `api/solicitacoes.ts` | 100% | 100% |
| `utils/solicitacoes.ts` | 100% | 100% |
| `app/pedidos.tsx` | 100% | 100% |
| `app/visitas/[visitaId].tsx` | 100% | 82% |
| `app/visitas/reagendar.tsx` | 100% | 93% |
| `components/AcoesDaVisita.tsx` | 100% | 100% |
| `components/SelosDaVisita.tsx` | 100% | 100% |
| `components/FormularioReagendamento.tsx` | 100% | 96% |
| `components/CartaoSolicitacao.tsx` | 100% | 67% |
| `components/ListaPedidos.tsx` | 89% | 93% |
| `hooks/useVisitaAtual.ts` | 100% | 83% |
| `hooks/useEnvio.ts` | 100% | 50% |

O app não tem meta numérica de cobertura na Definition of Done (os 80% são do backend). Os ramos mais baixos (`useEnvio` 50%, `CartaoSolicitacao` 67%) são candidatos a reforço, sem bloquear a task.

## 3. Rastreabilidade do RQ-T127-07

Caminhos relativos a `mobile/ClinicalStudyPB/src`.

| Item do RQ-07 | Testes | Arquivo |
|---|---|---|
| Visibilidade dos botões pelos booleanos | As 4 combinações de `podeConfirmar` e `podePedirReagendamento`; "esconde o que o servidor não permite e não recalcula nada" | `components/__tests__/solicitacoes-componentes.test.tsx` (`AcoesDaVisita`); `telas/__tests__/detalhe-visita-acoes.test.tsx` (RQ-01) |
| Motivo obrigatório | Motivo vazio ou curto não chama a ação; 400 `MOTIVO_OBRIGATORIO` aparece no campo e o texto fica; o código vai para o campo do motivo | `solicitacoes-componentes.test.tsx` (`FormularioReagendamento`); `telas/__tests__/reagendar.test.tsx`; `utils/__tests__/solicitacoes.test.ts` |
| Envio desabilitado durante a requisição | Botões e campos bloqueados com texto de aviso; toque duplo ignorado | `solicitacoes-componentes.test.tsx` (ações e formulário); `detalhe-visita-acoes.test.tsx` (RQ-02); `reagendar.test.tsx` |
| Selos | Sem selo, um selo e os dois juntos, em texto e com descrição para leitor de tela; selos nas próximas | `solicitacoes-componentes.test.tsx` (`SelosDaVisita`); `utils/__tests__/solicitacoes.test.ts`; `telas/__tests__/proximas-selos-e-foco.test.tsx` |
| Mensagem de 409 | `PRESENCA_JA_CONFIRMADA` com recarga; visita que sai das próximas; código novo usa a mensagem do servidor; 409 do pedido mantém o texto digitado; os 7 códigos têm texto próprio | `detalhe-visita-acoes.test.tsx`; `reagendar.test.tsx`; `utils/__tests__/solicitacoes.test.ts` |
| "Meus pedidos" em todos os estados | Carregando, vazio, falha com "Tentar de novo", sem conexão, atualizar puxando, atualização que falha mantém a lista; pendente, atendido e recusado com a resposta; retirada sem visita; valores desconhecidos | `telas/__tests__/pedidos.test.tsx`; `solicitacoes-componentes.test.tsx` (`CartaoSolicitacao`) |
| Módulo de API e mocks (arquivos da task) | POST sem corpo e sem id de participante; POST com motivo e data; GET; 409 como `ErroApi`; 401 e 403. Mocks: 200, 409, 400, 404, 401, 500, reinício | `api/__tests__/solicitacoes-api.test.ts`; `api/__tests__/mocks-solicitacoes.test.ts` |

### Arquivos citados na task e onde está o conteúdo

| Task pede | Existe como |
|---|---|
| `telas/__tests__/solicitacoes.test.tsx` | `solicitacoes-componentes.test.tsx` (em `components/__tests__`), `detalhe-visita-acoes`, `reagendar`, `pedidos` e `proximas-selos-e-foco` (em `telas/__tests__`) |
| `api/__tests__/solicitacoes.test.ts` | `solicitacoes-api.test.ts` e `mocks-solicitacoes.test.ts` |

## 4. Folgas conhecidas (sem bloquear a task)

- Pedido atendido ou recusado com `resposta` nula não tem teste.
- 401 e 403 são testados na camada da API, não até a tela.
- Ramos baixos de `useEnvio` (50%) e `CartaoSolicitacao` (67%).

## 5. Pendências

- Estes números valem para a branch da T126, que ainda não foi integrada. Se ela mudar antes do PR, repetir `npm test` e esta conferência.
- O PR da T127 deve citar a cobertura do backend ([registro do backend](testes-t127-backend.md)) e a do app (seção 2).
- O CI do app roda `npm test` sem cobertura; a falha D-T127-01 não o afeta.
