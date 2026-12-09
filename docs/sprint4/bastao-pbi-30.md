# Passagem de bastão · PBI-30 (RF22 relatório de recrutamento e acompanhamento) → I1

> De I3 para I1 · 09/12/2026 · Tasks T150 a T156 · Situação: relatório implementado e testado (backend, web, testes de componente e E2E Playwright). **O CI verde na `develop` ainda precisa ser confirmado** e a `main` ainda não tem a Sprint 4 (seção 2).

## 1. O que entrou

| Item | Onde | Observação |
|---|---|---|
| Conteúdo do relatório (T150) | [`conteudo-do-relatorio.md`](conteudo-do-relatorio.md) | Fonte única das seções, fórmulas, período e colunas do CSV, com a confirmação do PO (seção 9) |
| Contrato (T150/T153) | `docs/api/openapi-sprint4.yaml`, operações 12 a 14; `RelatorioEstudoResponse` | CSV documentado como `text/csv`; erros sempre em JSON (`PARAMETRO_INVALIDO`, `RECURSO_NAO_ENCONTRADO`) |
| Consultas (T151) | `service/RelatorioService.java` e consultas `contar…Entre` nos repositórios | Reaproveita o `PainelService`; sem período, os números são os do painel; critérios de inelegibilidade carregados antes do `unproxy` (ver registro D-S4-05 na rastreabilidade) |
| CSV (T152) | `service/ExportadorCsv.java` | UTF-8 com BOM, `;`, `\r\n`, proteção contra fórmulas (`=`, `+`, `-`, `@`), aviso de dados fictícios, só o código do participante |
| Endpoints (T153) | `controller/RelatorioController.java`, `ApiExceptionHandler`, `SecurityConfig` | `Permissoes.LEITURA` (pesquisador e coordenador); 403 antes do 404; `Content-Disposition` exposto no CORS; erro em JSON mesmo com `Accept: text/csv` (D-S4-06) |
| Tela (T154) | `web/…/estudos/detalhe/relatorio/`, `api/relatorio.ts`, botão **Gerar relatório** no `PainelEstudo` | Período na URL (`?de=&ate=`), validação de período invertido sem chamar a API, download como `blob` pela API autenticada (nunca com token na URL), `@media print` |
| Testes (T155) | `RelatorioServiceTest` (matriz e bordas do período), `RelatorioPainelConsistenciaTest`, `ExportadorCsvTest`, `RelatorioEndpointTest`; web `RelatorioPage.test`, `relatorio.test` | `RelatorioService` e `ExportadorCsv` com 100% das linhas; resumo no CI (`COBERTURA_CLASSES`) |
| E2E e capturas (T156) | `e2e/tests/relatorio.spec.ts`, `e2e/pages/RelatorioPage.ts`, `e2e/support/api.ts` (`relatorio`), `docs/imagens/sprint4/rf22-*.png` | Cenário montado pela API (o CI não carrega o perfil `demo`); 6 testes; a captura `rf22-csv.png` (CSV aberto no Excel) é manual |

## 2. Estado dos requisitos da Release 2 e congelamento

| Requisito | Situação | Observação |
|---|---|---|
| RF19 | ✅ Na `develop` | Só o fluxo Maestro do app em emulador segue pendente ([evidência](e2e-mobile-evidencia.md)) |
| RF20 | ✅ Na `develop` | Capturas do app pendentes do emulador |
| RF21 | ✅ Na `develop` | |
| RF22 | ✅ Na `develop` | Falta só a conferência manual do PDF (seção 4) |

**Conferido em 09/12/2026 com o Git:** a `develop` está 37 commits à frente da `main` e a `main` só tem a Sprint 3 (último trabalho de feature: PR #60, RF12). Ou seja, **RF19 a RF22 estão na `develop` e ainda não foram levados à `main`**. Falta abrir o Pull Request `develop` → `main`, esperar o CI verde e fazer o merge. Nada disso foi feito nesta task, e nenhum requisito deve ser dado como concluído antes do CI verde na `develop`.

**Aviso de congelamento de funcionalidades** (enviar ao time depois do merge na `main`):

> Todos os requisitos da Release 2 (RF19 a RF22) estão na `main`. A partir de agora entra o congelamento de funcionalidades: só correções de defeito, testes, documentação e a preparação da tag da release. Qualquer funcionalidade nova fica para a Release 3.

## 3. Dados de demonstração

No estudo "Demo - Solicitações do participante" (banco novo com o perfil `demo`, sem período), o relatório mostra:

- **Funil:** 5 cadastrados, 5 avaliados, 5 elegíveis, 5 com consentimento, 5 incluídos; nenhum critério de inelegibilidade.
- **Visitas:** 1 realizada, 0 ausentes, 1 cancelada, 5 pendentes, 1 atrasada, 5 não agendadas; taxa de comparecimento de 100%.
- **Retiradas:** `CAND-005`, solicitada pelo participante, em "Mudança de cidade".
- **Pedidos:** reagendamento com 2 pendentes; retirada com 1 pendente e 1 atendida.

São os mesmos números da seção 7 de [`conteudo-do-relatorio.md`](conteudo-do-relatorio.md) e do painel. Entre com `demo.coordenador@clinicalstudy.test` (`senha-de-teste`), abra o estudo e use **Gerar relatório** no painel. Recarregue o banco antes de conferir à mão: os E2E e o fluxo Maestro mudam os dados, e as visitas envelhecem (depois de alguns dias, visitas futuras viram atrasadas).

## 4. Pendências

| Pendência | Quem | Observação |
|---|---|---|
| CI verde na `develop` (inclusive o job `backend-postgres` e o E2E) | I1 | O E2E e os testes das T155 e T156 só rodaram aqui com H2; confirme no CI com PostgreSQL |
| PDF de verdade pelo diálogo de impressão do navegador | I1 ou o time | Foi conferido o efeito das regras `@media print` e a captura `rf22-impressao.png` usa `emulateMedia print`; falta abrir o relatório, usar **Imprimir** (Ctrl+P) e **Salvar como PDF** uma vez |
| Pull Request `develop` → `main` e aviso do congelamento | I1 | Seção 2 |
| Fluxo Maestro do app em emulador (RF19 e RF20) | Time do app | Segue como nos bastões anteriores |
| Cobertura final do backend e relatório de testes (T160 e T163) | I1 | `RelatorioService`: 100% das linhas e 96,9% dos ramos; `ExportadorCsv`: 100% e 89,2% (medido em 09/12/2026 com H2) |

## 5. Como testar

```bash
cd backend/ClinicalStudyPB && ./mvnw test -Dtest='Relatorio*Test,ExportadorCsvTest'
cd web/ClinicalStudyPB && npm test
cd web/ClinicalStudyPB && npm run test:e2e -- relatorio
```

O E2E precisa do backend em `E2E_API_URL` e da web em `E2E_BASE_URL` (ver `.env.e2e.example` e a seção "Testes E2E" do README).

## 6. Atenção

- **Período e funil:** com período, o funil pode não ser decrescente (incluídos olham a data de inclusão). A tela mostra uma nota com a explicação; é uma decisão confirmada pelo PO.
- **Fuso:** datas de "hoje" no backend vêm do `Clock`; no E2E, de `hojeNoFusoDoCentro()`; nunca do relógio do runner (UTC no CI).
- **Nome do arquivo do CSV:** `relatorio-<tipo>-<8 primeiros caracteres do id>-<data da geração>.csv`; o E2E confere esse nome.
- **Privacidade:** o relatório e os CSV mostram só o código do participante, nunca o nome; há testes no backend e no E2E para isso.
- **Spring Boot 4:** o `@AutoConfigureMockMvc` fica em `org.springframework.boot.webmvc.test.autoconfigure` e não há bean do Jackson 2 (`ObjectMapper`) nos testes.
