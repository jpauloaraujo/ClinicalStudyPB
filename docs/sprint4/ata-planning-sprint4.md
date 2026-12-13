# Ata da Planning · Sprint 4 (T164)

> **Documento montado em 12/12/2026, depois da reunião, a partir do planejamento e do repositório.** A reunião não deixou registro no repositório. O que não tem fonte está marcado como _a preencher_ e deve ser completado por quem participou.

| Campo | Registro |
|---|---|
| Data prevista | Terça, 24/11/2026 |
| Presentes | _a preencher_ |
| Sprint Goal e backlog | [Planejamento](../sprint4/Planejamento_Sprint_4_ClinicalStudyPB.md) · [CSV do backlog](../azure-boards/sprint4-backlog.csv) (7 PBIs, 49 tasks, 146 h) |
| Cadastro no Azure Boards | _a preencher_ |

## Regras de negócio levadas ao Planning

| # | Regra proposta no planejamento | Tasks afetadas | Resposta do PO |
|---|---|---|---|
| 1 | O participante confirma presença apenas em visita AGENDADA, com data futura, participação ativa e sem pedido de retirada pendente. A confirmação é única (uma segunda dá 409), guarda data e hora e não muda a situação da visita | T122, T124, T126 | _a preencher_ |
| 2 | O pedido de reagendamento vale para visita AGENDADA e futura, exige motivo (ao menos 5 caracteres) e aceita uma preferência de data opcional. Cada visita tem no máximo um pedido PENDENTE, e a visita só muda quando o coordenador atende | T122, T124, T126 | _a preencher_ |
| 3 | Pedidos do participante têm a situação PENDENTE, ATENDIDA ou RECUSADA, e as duas últimas são finais. O coordenador atende o reagendamento escolhendo nova data dentro da janela da visita (regras do RF12), o que reagenda a visita, limpa a confirmação de presença e marca o pedido como ATENDIDA na mesma transação; ou recusa com resposta obrigatória. Se a visita receber desfecho ou for cancelada antes, o pedido pendente é recusado automaticamente com resposta padrão | T129, T130, T132 | _a preencher_ |
| 4 | O participante solicita a retirada pelo app sem precisar justificar (motivo opcional), mas confirma que entende os efeitos. Há no máximo um pedido pendente por participação, e enquanto ele existe o app bloqueia confirmações e novos pedidos de reagendamento | T136, T137, T139 | _a preencher_ |
| 5 | O pedido de retirada não pode ser recusado: o coordenador o efetiva pelo serviço do RF16 (T102), com "quem solicitou" igual a participante. Na efetivação, o pedido vira ATENDIDA e os pedidos de reagendamento pendentes daquela participação são recusados com a resposta "participante retirado" | T138, T140 | _a preencher_ |
| 6 | O painel (RF21) usa estas definições: visitas realizadas = REALIZADA; pendentes = AGENDADA com data futura; atrasadas = AGENDADA com data passada e sem desfecho; não agendadas = visitas previstas de participantes ativos sem agendamento. Participantes retirados não entram nas pendências. Pesquisador e coordenador veem o painel dos estudos que já podem ler | T143, T144, T146 | Definições confirmadas em 07/12: o PO deixou a critério do responsável pelo PBI-29 ([registro](indicadores-do-painel.md)) |
| 7 | O relatório (RF22) é gerado na hora, por estudo e com período opcional, sem ser armazenado. Ele sai em tela, em CSV e em versão para impressão, mostra quem gerou e quando, e avisa que os dados são fictícios | T150, T151, T154 | Conteúdo do relatório confirmado, cinco pontos ([registro](conteudo-do-relatorio.md)) |
| 8 | Erros seguem o formato único da Sprint 2 (400, 403, 404 e 409, sempre com o código da regra). As migrations usam as faixas V4_26_* a V4_32_*, todas acima das faixas V3 da Sprint 3 | T122 e todas as de backend | _a preencher_ |
| 9 | A Release 2 abrange as Sprints 3 e 4 e é entregue na segunda 07/12, com a apresentação no mesmo dia. Data e escopo devem ser confirmados com a professora | T164, T168 a T170 | _a preencher_ |

Os ajustes marcados com **PO** nas [convenções da Sprint 4](../design/sprint4/00-convencoes-e-contrato-compartilhado.md) não têm resposta registrada, salvo as duas acima.

## Capacidade e carry-over

| Item | Registro |
|---|---|
| Disponibilidade de cada integrante na janela | _a preencher_ |
| Trocas de janela combinadas | _a preencher_ |
| Carry-over levantado | _a preencher_ |
