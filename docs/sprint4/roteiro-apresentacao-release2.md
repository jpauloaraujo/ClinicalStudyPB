# Roteiro da apresentação da Release 2 (T170)

> Ordem definida no planejamento. Tempos são uma **proposta** (total de 20 minutos) e devem ser ajustados no ensaio. O ensaio ainda não foi registrado.

## 1. Preparação (antes da apresentação)

1. Clonar a tag `release2` e subir com banco novo: `docker compose down -v` e `docker compose up --build -d --wait`. As datas da demonstração são relativas ao dia da carga.
2. Web em http://localhost:5173, Swagger em http://localhost:8081/swagger-ui.html.
3. App no emulador, apontando para `http://10.0.2.2:8081` (ver [README do app](../../mobile/ClinicalStudyPB/README.md)).
4. Contas (senha `senha-de-teste`): `demo.pesquisador@clinicalstudy.test`, `demo.coordenador@clinicalstudy.test`, `demo.solicitante@clinicalstudy.test`.
5. Deixar abertos: relatório de testes, artefatos de cobertura do CI e Swagger.

Estudo usado: **Demo - Solicitações do participante**.

## 2. Roteiro

| # | Tempo | Apresentador (dono do PBI) | Perfil e tela | Ação | Resultado esperado | Caso de erro |
|---|---|---|---|---|---|---|
| 1 | 3 min | Paulo (I6) | Coordenador, aba Resumo | Mostrar o painel e abrir o cartão de atrasadas | 5 candidatos incluídos, 4 ativos, 1 retirado, 1 visita atrasada, 3 reagendamentos e 1 retirada pendentes | Estudo sem dados mostra mensagem, sem gráfico vazio |
| 2 | 3 min | João Victor (I1), Carlos (I3), Paulo (I6) | Coordenador e pesquisador, Agenda | Agendar uma visita não agendada, registrar o desfecho e, como pesquisador, um resultado | Visita muda de situação; resultado aparece na aba Avaliações | Agendar fora da janela: 409 com a janela válida |
| 3 | 3 min | Julio (I7) | App, `demo.solicitante` | Ver Retorno A (presença confirmada) e Retorno B (reagendamento solicitado); em Retorno A, pedir reagendamento | Pedido fica **Pendente** em Perfil > Meus pedidos | Motivo com menos de 5 caracteres é recusado |
| 4 | 3 min | João Roberto (I4) | Coordenador, aba Solicitações | Atender o pedido de Retorno B com data dentro da janela | Visita reagendada, confirmação limpa, pedido **Atendido** | Data fora da janela: erro no campo, pedido continua pendente |
| 5 | 3 min | Johnattan (I5) | Coordenador (Solicitações) e app | Efetivar a retirada pendente de `CAND-004` pela web; no app, mostrar **Solicitar retirada** com a ciência obrigatória | Participante fica **Retirado** e as visitas futuras são canceladas | Envio desabilitado sem marcar a ciência |
| 6 | 2 min | Carlos (I3) | Coordenador, painel > **Gerar relatório** | Gerar, aplicar um período, exportar um CSV e abrir a impressão | Mesmos números do painel; `CAND-004` e `CAND-005` nas retiradas | Período invertido mostra mensagem sem chamar a API |
| 7 | 3 min | João Victor (I1) e Neto (I2) | Relatório de testes e Swagger | Mostrar os testes, a cobertura do backend e a API | [Relatório de testes](../testes/release2.md) e Swagger UI | — |

**Ordem das ações:** a retirada é irreversível. No passo 5, efetive só a de `CAND-004`, que não é a conta usada no app, e no app não confirme o envio se o app for usado depois.

## 3. Plano B

Se o emulador ou a rede falharem: usar as capturas de `docs/imagens/`, as capturas do app (se o time as tiver salvado) e os artefatos das execuções de E2E do GitHub Actions.

## 4. Ensaio

| Item | Registro |
|---|---|
| Data e presentes | _a preencher_ |
| Tempo total medido | _a preencher_ |
| Ajustes | _a preencher_ |
