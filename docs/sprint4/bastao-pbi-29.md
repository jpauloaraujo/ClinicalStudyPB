# Passagem de bastão · PBI-29 (RF21 painel de indicadores) → PBI-30 (I3)

> De I6 para I3 · 08/12/2026 · Tasks T143 a T149 · Situação: backend, web, testes e E2E Playwright **verdes** no CI (H2 e PostgreSQL)

## 1. O que entrou

| Item | Onde | Observação |
|---|---|---|
| Definições dos indicadores (T143) | [`indicadores-do-painel.md`](indicadores-do-painel.md) | Fonte única das fórmulas, com a confirmação do PO (seção 8) e a implementação (seção 9) |
| Contrato (T143/T145) | `docs/api/openapi-sprint4.yaml`, operações 10 e 11; `PainelEstudoResponse` e `ResumoDoEstudoResponse` | Operação 10 também documenta 400 `PARAMETRO_INVALIDO` (id que não é UUID) |
| Consultas (T144) | `service/PainelService.java` e consultas `contar…` nos repositórios | `GROUP BY` e `SUM(CASE)` no banco, sem carregar entidades: 6 consultas no painel, 4 na visão geral |
| Endpoints (T145) | `controller/PainelController.java` | `Permissoes.LEITURA` (pesquisador e coordenador); 403 antes do 404 |
| Tela do painel (T146) | `web/…/estudos/detalhe/painel/` e `abas/AbaResumo.tsx` | Cartões com link para a lista filtrada, barra de vagas, funil, gráfico (Recharts, carregado sob demanda) com tabela equivalente |
| Filtro `atrasada` da agenda (T146) | `AgendaService`, `AgendaController`, `openapi-sprint3.yaml` | Mesma regra do painel; com situação diferente de `AGENDADA` → 400 |
| Filtros pela URL (T146) | `AbaAgenda`, `AbaCandidatos`, `AbaParticipantes` | `?situacao=`, `?atrasada=`, `?confirmada=`, `?de=`, `?ate=` |
| Visão geral (T147) | `web/…/pages/inicio/VisaoGeralEstudos.tsx` | Só pesquisador e coordenador; ordem do servidor |
| Testes (T148) | `PainelServiceTest` (matriz, Clock fixo, links × cartões), `PainelServiceDefensivoTest`, `PainelEndpointTest`, `PainelDemoTest`, `AgendaAtrasadaEndpointTest`; web `PainelEstudo.test`, `indicadores.test`, `InicioPage.test` | `PainelService`: 100% das linhas; o CI mostra a cobertura dele no log e no resumo |
| E2E e capturas (T149) | `e2e/tests/painel.spec.ts`, `e2e/pages/PainelPage.ts`, `e2e/support/api.ts` (`hojeNoFusoDoCentro`, `visitaAtrasada`, `painel`) | Cenário montado pela API, com a visita atrasada criada para hoje às 00:00 no fuso do centro; capturas `docs/imagens/sprint4/rf21-*.png` |

## 2. Como o relatório (PBI-30) deve reaproveitar o painel

O relatório não reescreve fórmulas: os números que coincidem com o painel vêm do `PainelService`.

| Precisa de | Use | Observação |
|---|---|---|
| Todos os números do painel num instante | `painelService.doEstudo(estudoId, agora)` | Lança `RecursoNaoEncontradoException` (404) se o estudo não existe |
| Um bloco só | `candidatos(estudoId)`, `participantes(estudoId, limite)`, `visitas(estudoId, agora)`, `pedidos(estudoId)` | **Não** conferem se o estudo existe: confira antes |
| O "agora" | `painelService.agora()` | Hora local do centro (`Clock` da aplicação). Leia **uma vez** e passe o mesmo valor a todas as chamadas do relatório, para tela, CSV e impressão mostrarem os mesmos números |
| Período opcional (regra 7) | Não existe no painel | O painel é "foto de agora". Se o relatório filtrar por período, escreva a consulta nova no mesmo estilo (`SUM(CASE)` agrupado), mas mantenha as definições de [`indicadores-do-painel.md`](indicadores-do-painel.md) e documente lá o que o período muda |
| Lista das visitas atrasadas | `agendaService.listar(estudoId, null, null, null, null, true, pagina, tamanho)` | Mesmo corte do cartão; o total bate com `visitas.atrasadas` (teste `linksDaAgendaBatemComOsCartoes`) |

Pontos que costumam enganar:
- **Vagas:** `vagasRestantes = max(0, limite − (ativos + retirados))`; o retirado ocupa vaga.
- **Não agendadas:** agendamento cancelado conta como agendado (já está em canceladas).
- **Pendentes do painel × pendentes do histórico:** no histórico do participante (RF15), `pendentes = agendadas + naoAgendadas`; no painel, só agendadas de agora em diante. Use o nome do painel no relatório.
- **Fuso:** datas de "hoje" no backend vêm do `Clock`; no E2E, de `hojeNoFusoDoCentro()`; nunca do relógio do runner (UTC no CI).

## 3. Dados de demonstração

Valem os números da [nota do PBI-28](bastao-pbi-28.md#2-dados-de-demonstração-para-o-painel-rq-t142-02-e-rq-t142-08) e da seção 7 de [`indicadores-do-painel.md`](indicadores-do-painel.md), conferidos automaticamente pelo `PainelDemoTest` (banco novo com o perfil `demo`). Recarregue o banco antes de conferir à mão: os E2E e o fluxo Maestro mudam os dados, e as visitas envelhecem.

## 4. Como testar

```bash
cd backend/ClinicalStudyPB && ./mvnw test -Dtest='Painel*Test,AgendaAtrasadaEndpointTest'
cd web/ClinicalStudyPB && npm test
cd web/ClinicalStudyPB && npx playwright test e2e/tests/painel.spec.ts --repeat-each=3
```

## 5. Atenção

- `PainelDemoTest` sobe um contexto Spring próprio, com H2 e o perfil `demo`, também no job do PostgreSQL (que só troca o banco padrão).
- O pacote principal da web passa de 500 kB (aviso do Vite, já existia antes do painel); o Recharts ficou num pacote separado, carregado só com o gráfico.
