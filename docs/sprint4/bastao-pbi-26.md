# Passagem de bastão · PBI-26 (RF19 no app) → PBI-27 (I4)

> De I7 para I4 · 02/12/2026 · Tasks T122 a T128 · Situação do E2E no emulador: **não executado** ([evidência](e2e-mobile-evidencia.md))

## 1. O que entrou

| Item | Onde | Observação |
|---|---|---|
| Tabela de pedidos do participante | `V7_26_1__participant_requests.sql`, entidade `SolicitacaoParticipante`, tabela `solicitacoes_participante` | Um registro por pedido (`tipo` `REAGENDAMENTO` ou `RETIRADA`, `situacao` `PENDENTE`, `ATENDIDA` ou `RECUSADA`, `motivo`, `data_preferida`, `resposta`, `respondido_por_id`, `respondido_em`, `versao`). Os `CHECK`s garantem: reagendamento tem visita e motivo; retirada não tem visita nem data preferida; pendente não tem `respondido_em`; recusa exige resposta; retirada nunca é recusada |
| Confirmação de presença | Coluna `visitas_agendadas.presenca_confirmada_em` | Uma confirmação vale para uma data (ajuste 5 das convenções: mudar a data limpa a confirmação; isso é da T130) |
| Regras | `domain.regra.RegraSolicitacao` (pura, sem Spring) e `SolicitacaoParticipanteService` | Ordem de verificação e códigos na [seção 4 das convenções](../design/sprint4/00-convencoes-e-contrato-compartilhado.md#4-regras-ordem-de-verificação-e-códigos-de-erro) |
| Endpoints do participante | `POST /api/me/visitas/{id}/confirmacao`, `POST /api/me/visitas/{id}/pedidos-reagendamento`, `GET /api/me/pedidos` | Contrato em `docs/api/openapi-sprint4.yaml`; a visita (`MinhaVisitaResponse`) traz `presencaConfirmadaEm`, `pedidoPendente`, `podeConfirmar`, `podePedirReagendamento` e `retiradaPendente`, calculados no servidor |
| Telas do app | `visitas/[visitaId]` (ações), `visitas/reagendar`, `pedidos`, selos nos cartões | O botão "Enviar pedido" fica desabilitado com motivo de menos de 5 caracteres e a data preferida no passado é recusada na própria tela |
| Testes | `docs/testes/testes-t122-…` a `testes-t128.md` | Cada documento tem o resultado, a matriz e os defeitos |
| Dados de demonstração | `R__demo_26_solicitacoes.sql` | Seção 3 |
| E2E mobile | `mobile/ClinicalStudyPB/.maestro/fluxo-solicitacoes.yaml` | Escrito, **não validado pelo Maestro** (sem emulador na máquina de desenvolvimento) |

## 2. Como gerar um pedido pelo app de demonstração

1. Recriar o banco do perfil demo (os dados são relativos à data da carga e envelhecem): `docker compose down -v && docker compose up --build -d --wait`.
2. No app, entrar com `demo.solicitante@clinicalstudy.test` / `senha-de-teste` (perfil `PARTICIPANTE`, vinculada ao `CAND-001` do estudo "Demo - Solicitações do participante").
3. Aba **Visitas**: aparecem **Retorno A** (D+5) e **Retorno B** (D+25). Abra **Retorno B**, toque em **Pedir reagendamento**, informe um motivo com 5 ou mais caracteres (e, se quiser, a data preferida) e envie. O pedido aparece no selo "Reagendamento solicitado" e em **Perfil > Meus pedidos** como "Pendente".
4. Para conferir sem o app, a mesma coisa por API (a senha vale para todas as contas de demonstração):

```bash
TOKEN=$(curl -s -X POST localhost:8081/api/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"demo.solicitante@clinicalstudy.test","senha":"senha-de-teste"}' | python -c "import sys,json;print(json.load(sys.stdin)['token'])")
curl -s localhost:8081/api/me/visitas/proximas -H "Authorization: Bearer $TOKEN"
```

O roteiro inteiro (confirmar o A, pedir reagendamento do B, ver o pedido) também roda sem emulador em `DemoSolicitacoesEndpointTest`.

## 3. Dados de demonstração que o PBI-27 pode usar

Estudo **"Demo - Solicitações do participante"** (`d7300000-0000-4000-8000-000000002601`, `EXECUCAO`, responsável `demo.pesquisador@clinicalstudy.test`).

| Participante | Conta | Visitas | Pedido |
|---|---|---|---|
| `CAND-001` Pessoa Omega | `demo.solicitante@clinicalstudy.test` | Triagem realizada; Retorno A em D+5; Retorno B em D+25 | nenhum (o app cria) |
| `CAND-002` Pessoa Sigma | sem conta | Triagem **atrasada** (D-5 14:00); Retorno A em D+6 | reagendamento `PENDENTE` do Retorno A, motivo "Consulta no mesmo horário", data preferida D+9 |
| `CAND-003` Pessoa Tau | sem conta | Retorno A em D+4 | reagendamento `PENDENTE` do Retorno A, motivo "Viagem de trabalho na semana", sem data preferida |

**Os dois pedidos pendentes existem de partida** (critério do PBI-27). Como `CAND-002` e `CAND-003` não têm conta, eles só aparecem na lista do coordenador quando a T129 (consulta) e a T132 (aba) existirem. Até lá, para ver os dois:

```sql
select c.codigo, s.tipo, s.situacao, s.motivo, s.data_preferida
from solicitacoes_participante s
join participacoes p on p.id = s.participacao_id
join candidatos c on c.id = p.candidato_id
where s.situacao = 'PENDENTE';
```

Ids no padrão `d7300000-0000-4000-8000-0000000026NN` (faixas no cabeçalho do script). **Reservados** para a T142 no mesmo estudo: `CAND-004` e `CAND-005`, com as faixas `14`, `15`, `24`, `25` e `87` a `90`. A T142 deve fazer um script que dependa do 26, como o `R__demo_23` depende do `R__demo_19`.

## 4. O que o PBI-27 reaproveita

| Item | Para quê |
|---|---|
| `SolicitacaoParticipante` e `SolicitacaoParticipanteRepository` | Listar e atender (T129 e T131); a ordem de bloqueio é participação → visita → solicitação |
| `RegraSolicitacao` | Já traz `retiradaPendente` e os códigos; atender e recusar acrescentam as regras novas na mesma classe |
| `FechamentoDeSolicitacoes` (T130) | Fechar pedidos quando a visita recebe desfecho, a retirada é efetivada ou o estudo encerra |
| `support/CenarioSolicitacao`, `FormatoDeErro`, `DisparoSimultaneo`, `AcaoDoParticipante` | Cenários, conferência do formato de erro e concorrência por HTTP (T127) |
| `support/BancoDemo` (T128) | Banco H2 migrado com o perfil demo, execução de script e contagens **por escopo de estudos**: um estudo novo da Sprint 4 não altera os números da Sprint 3. O escopo é `ESTUDOS_DA_SPRINT3`; para contar o estudo novo, `contagens(List.of(ESTUDO_SOLICITACOES))` |
| `.maestro/subfluxos/entrar.yaml` e `sair.yaml` | Login e logout para os próximos fluxos (T142); chamados com `runFlow` e variáveis `EXPO_URL`, `EMAIL`, `SENHA` |
| `identificadores-solicitacoes-e2e.test.tsx` | Lê o YAML e confere os identificadores e textos nas telas; para um fluxo novo, acrescente o arquivo à lista `ARQUIVOS` e a tela que faltar |

## 5. Atenção

- **Estudos do seed:** a Sprint 3 tem 5 estudos no banco (2 do seed da V2 e 3 da carga demo), não 3. Quem escrever teste de contagem use `BancoDemo.ESTUDOS_DA_SPRINT3` (defeito D-T128-02).
- **Mudança de data limpa a confirmação** (ajuste 5, T130): uma confirmação vale para uma data.
- **O app bloqueia o envio** de motivo curto; o servidor continua recusando (`MOTIVO_OBRIGATORIO`). Os dois lados têm teste.
- **O fluxo Maestro muda os dados** e precisa de banco recém-criado a cada execução.
- Nenhuma credencial real: todas as contas de demonstração usam `senha-de-teste`.
