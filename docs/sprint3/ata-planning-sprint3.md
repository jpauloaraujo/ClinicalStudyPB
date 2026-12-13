# Ata da Planning · Sprint 3 (T94)

> **Documento montado em 12/12/2026, depois da reunião, a partir do planejamento e do repositório.** A reunião não deixou registro no repositório. O que não tem fonte está marcado como _a preencher_ e deve ser completado por quem participou.

| Campo | Registro |
|---|---|
| Data prevista | Terça, 10/11/2026 |
| Presentes | _a preencher_ |
| Sprint Goal e backlog | [Planejamento](../sprint3/Planejamento_da_Sprint_3_ClinicalStudyPB_v2.md) · [CSV do backlog](../azure-boards/sprint3-backlog.csv) (7 PBIs, 49 tasks, 146 h) |
| Cadastro no Azure Boards | _a preencher_ |

## Regras de negócio levadas ao Planning

| # | Regra proposta no planejamento | Tasks afetadas | Resposta do PO |
|---|---|---|---|
| 1 | Visitas só são agendadas para participante incluído e ativo (não retirado), com o estudo em recrutamento ou execução; estudo encerrado bloqueia qualquer agendamento | T75, T81, T89, T102 | _a preencher_ |
| 2 | Uma visita agendada por visita prevista e por participante. A data deve ser de hoje em diante e ficar dentro da janela da visita prevista: data de inclusão somada ao dia previsto, mais ou menos os dias de tolerância. Fora da janela, o sistema recusa com 409 e mostra a janela válida | T73, T75, T77 | _a preencher_ |
| 3 | A visita agendada nasce AGENDADA e só pode virar REALIZADA, AUSENTE ou CANCELADA; esses três estados são finais. Reagendar (trocar a data) só vale para AGENDADA. Realizada e ausente não aceitam data futura; cancelar exige motivo; realizada guarda data e hora reais | T75, T80, T81, T83 | _a preencher_ |
| 4 | Resultados fictícios só existem para visita REALIZADA e só para atividades da categoria avaliação. Quem registra é o pesquisador, com um resultado por atividade, editável enquanto o estudo não estiver encerrado, guardando autor e data da última alteração | T87, T89, T91 | _a preencher_ |
| 5 | O histórico é só leitura para pesquisador e coordenador e mostra todas as visitas previstas do participante, inclusive as ainda não agendadas, com situação, datas e resultados | T95, T96, T97 | _a preencher_ |
| 6 | A retirada é registrada pelo coordenador, com motivo, quem solicitou e data (não futura), e é irreversível. O participante passa a RETIRADO e as visitas futuras AGENDADA viram CANCELADA com o motivo "retirada do estudo". A vaga continua ocupada, ou seja, o limite de vagas conta todos os que foram incluídos (ponto a validar com o PO) | T101, T102 (inclui os bloqueios nos serviços de T75, T81 e T89) e T104 | _a preencher_ |
| 7 | A conta do participante é um usuário com perfil participante, criado pelo administrador (RF01) e vinculado pelo coordenador a um candidato já incluído, na relação um para um (o campo opcional previsto na regra 8 da Sprint 2). O participante só enxerga os próprios dados: acessar dados de outro retorna 404 | T109, T111, T116 | _a preencher_ |
| 8 | Apenas o perfil participante entra no app; os demais perfis recebem mensagem de que o acesso é pela web. O login usa o mesmo endpoint e o mesmo token da web | T108, T110 | _a preencher_ |
| 9 | No app, "próximas visitas" são as AGENDADA de hoje em diante, da mais próxima para a mais distante; o "histórico de comparecimento" reúne REALIZADA, AUSENTE e CANCELADA, da mais recente para a mais antiga | T116, T117, T118 | _a preencher_ |
| 10 | Erros seguem o formato único da Sprint 2 (400 validação, 403 perfil sem permissão, 404 inexistente, 409 regra de negócio, sempre com o código da regra). As migrations usam faixas de versão por PBI (V3_19_* a V3_25_*); antes de começar, confirmar que a maior versão da Sprint 2 é menor que V3_19, senão trocar o prefixo V3 pelo número seguinte ao da última migration | T74 e todas as de backend | _a preencher_ |

Os ajustes técnicos usados na implementação estão na seção 1 das [convenções da Sprint 3](../design/sprint3/00-convencoes-e-contrato-compartilhado.md).

## Capacidade e carry-over

| Item | Registro |
|---|---|
| Disponibilidade de cada integrante na janela | _a preencher_ |
| Trocas de janela combinadas | _a preencher_ |
| Carry-over levantado | _a preencher_ |
