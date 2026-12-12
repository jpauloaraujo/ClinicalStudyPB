
# Relatório de Testes — Release 2

| Campo | Informação |
|---|---|
| Projeto | ClinicalStudyPB — Sistema de Gestão de Estudos Clínicos |
| Release | Release 2 — Sprints 3 e 4 |
| Data da verificação | 10/12/2026 |
| Commit de develop analisado | `0e26a8dac6fc3d418795df98c318a0541187f045` |
| Commit candidato em main | `ccb19d21c67b163d59367bb5f350bcb4a8962f30` |
| Tipo | Relatório consolidado de testes e regressão |

## 1. Objetivo e escopo

Este documento consolida as evidências de testes da Release 2, abrangendo os requisitos RF01 a RF22, os testes de backend, web, aplicativo mobile e os fluxos E2E.

Os resultados foram obtidos a partir das execuções do GitHub Actions em 10/12/2026. Resultados de execuções antigas não foram reutilizados como se fossem resultados atuais.

## 2. Resumo dos resultados

### 2.1 Testes automatizados

| Suíte | Resultado | Situação |
|---|---:|---|
| Backend — H2 | 1.700 aprovados, 0 falhas | Aprovado |
| Backend — PostgreSQL real | 1.700 aprovados, 0 falhas | Aprovado |
| Web — Vitest | 467 aprovados | Aprovado |
| Mobile — Jest | 397 aprovados | Aprovado |
| E2E Web — Playwright | 53 aprovados, 1 falha | Parcial |
| E2E Mobile — Maestro | Não executado com sucesso | Pendente |

**Observação:** os 1.700 testes de backend foram executados em dois ambientes de banco de dados. São os mesmos casos de teste, portanto não devem ser somados como 3.400 testes distintos.

Considerando os casos únicos das suítes automatizadas, foram registrados:
- 1.700 testes de backend;
- 467 testes de componentes web;
- 397 testes de componentes mobile;
- 54 cenários E2E web.

Total: 2.618 casos únicos contabilizados, sendo 2.617 aprovados e 1 reprovado.

Os testes E2E mobile não entram nessa contagem, pois o fluxo Maestro não chegou a ser executado.

### 2.2 Cobertura

| Indicador | Resultado | Meta |
|---|---:|---:|
| Cobertura de linhas do código de negócio do backend | 99,6% (1.889/1.896) | 80% |
| Cobertura de linhas da web | Não medida nesta execução | — |
| Cobertura de linhas do app | Não medida nesta execução | — |

A cobertura do backend foi gerada pelo JaCoCo 0.8.14. O CI confirmou que todas as verificações de cobertura foram atendidas.

Detalhamento das classes de interesse:
- PainelService: 100% das linhas;
- AgendaService: 97,9% das linhas;
- RelatorioService: 100% das linhas;
- ExportadorCsv: 100% das linhas.

## 3. Evidências do GitHub Actions

### 3.1 CI de develop

Commit: `0e26a8dac6fc3d418795df98c318a0541187f045`

Execução: [CI — 10/12/2026](https://github.com/jpauloaraujo/ClinicalStudyPB/actions/runs/48602196284)

| Job | Resultado |
|---|---|
| Backend (Java 21 + Maven) | Aprovado |
| Web (React + Vite) | Aprovado |
| Backend (PostgreSQL) | Aprovado |
| Mobile (Expo) | Aprovado |
| Ambiente Docker | Aprovado |
| E2E legado (Playwright) | Falhou |

O job de E2E Web executou 54 cenários: 53 passaram e 1 falhou.

### 3.2 E2E Web

[Execução do Playwright](https://github.com/jpauloaraujo/ClinicalStudyPB/actions/runs/48602196284)

O cenário que falhou foi:

`e2e/tests/desfecho-visita.spec.ts`

O teste tentou registrar realização, ausência e cancelamento de uma visita, mas recebeu `409 VISITA_DIA_DUPLICADO` ao cadastrar uma visita prevista para um dia que já estava ocupado.

A falha deve ser investigada na preparação dos dados do cenário, verificando a data escolhida e os dados criados pela API.

Os outros 53 cenários passaram.

### 3.3 E2E Mobile

[Execução do Maestro](https://github.com/jpauloaraujo/ClinicalStudyPB/actions/runs/48602195299)

O workflow conseguiu:
- iniciar o emulador Android;
- iniciar o backend com dados de demonstração;
- instalar as dependências mobile;
- compilar o APK;
- instalar o Maestro CLI.

Entretanto, a execução do fluxo falhou porque o caminho informado ao Maestro foi interpretado incorretamente:

`Flow path does not exist: .../\\`

O arquivo `mobile/ClinicalStudyPB/.maestro/e2e-release2.yaml` existe no repositório, mas o comando precisa ser corrigido e executado novamente.

**Resultado:** não há evidência válida de aprovação do fluxo mobile nesta execução.

## 4. Matriz de rastreabilidade RF01–RF22

| Requisitos | Evidências existentes | Situação |
|---|---|---|
| RF01–RF04 | Testes de usuários, autenticação, permissões e estudos | Testes automatizados existentes |
| RF05–RF07 | Testes de critérios, visitas planejadas e estados do estudo | Testes automatizados existentes |
| RF08–RF11 | Testes de candidatos, elegibilidade, consentimento e inclusão | Testes automatizados existentes |
| RF12 | Testes de acompanhamento e histórico | Testes automatizados existentes |
| RF13 | `desfecho-visita.spec.ts` | 1 cenário E2E falhou |
| RF14 | `resultados-visita.spec.ts` e testes de resultados | Testes automatizados existentes |
| RF15 | Testes de acompanhamento e visitas | Testes automatizados existentes |
| RF16 | Testes de retirada e histórico | Testes automatizados existentes |
| RF17 | Testes de consulta de estudos no app | Testes de componentes existentes; Maestro pendente |
| RF18 | Testes de visitas e histórico no app | Testes de componentes existentes; Maestro pendente |
| RF19 | Testes de confirmação, reagendamento e atendimento | Testes automatizados existentes; Maestro pendente |
| RF20 | Testes de pedido e efetivação de retirada | Testes automatizados existentes; Maestro pendente |
| RF21 | Testes do painel e indicadores | Testes automatizados existentes |
| RF22 | Testes do relatório e exportação CSV | Testes automatizados existentes |

A matriz indica a existência de testes nas respectivas áreas, mas não substitui a aprovação da regressão completa. A falha de RF13 e a pendência do fluxo mobile impedem declarar a validação integral da Release 2 concluída.

## 5. Comandos para reproduzir os testes

### Backend

```bash
cd backend/ClinicalStudyPB
./mvnw verify
```

No Windows:

```powershell
cd backend/ClinicalStudyPB
.\mvnw.cmd verify
```

### Web

```bash
cd web/ClinicalStudyPB
npm ci
npm test
npm run build
```

### Mobile — testes de componentes

```bash
cd mobile/ClinicalStudyPB
npm ci
npm test
npm run lint
npx tsc --noEmit
```

### E2E Web

```bash
cd web/ClinicalStudyPB
npm run test:e2e
```

### E2E Mobile

Com o ambiente de demonstração iniciado e o emulador Android disponível:

```bash
cd mobile/ClinicalStudyPB
maestro test .maestro/e2e-release2.yaml
```

O banco deve ser recém-criado para evitar que os fluxos que alteram dados de demonstração interfiram em execuções posteriores.

## 6. Problemas conhecidos e pendências

### D-S4-01 — Falha no cenário E2E de desfecho de visita

- Severidade provisória: média.
- Evidência: [CI de 10/12](https://github.com/jpauloaraujo/ClinicalStudyPB/actions/runs/48602196284).
- Causa observada: tentativa de cadastrar visita em dia já ocupado.
- Impacto: um cenário de regressão do RF13 não passa.
- Próxima ação: corrigir a preparação dos dados do cenário e executar novamente a suíte.

### D-S4-02 — Workflow do E2E Mobile não executa o fluxo Maestro

- Severidade provisória: média.
- Evidência: [E2E Mobile de 10/12](https://github.com/jpauloaraujo/ClinicalStudyPB/actions/runs/48602195299).
- Causa observada: caminho do fluxo interpretado incorretamente pelo comando.
- Impacto: não há evidência de aprovação do fluxo mobile integrado.
- Próxima ação: ajustar a chamada do Maestro no workflow e executar novamente.

A classificação definitiva, os registros no Azure Boards e a justificativa dos problemas que permanecerem abertos devem ser conferidos com a T162 e com o registro oficial de defeitos.

Referência: [T162 — Triagem e correção de defeitos](../design/sprint4/T162-triagem-e-correcao-de-defeitos-da-release-2.md).

## 7. Commit candidato à Release 2

O commit mais recente identificado na `main` durante a verificação foi:

`ccb19d21c67b163d59367bb5f350bcb4a8962f30`

Link: https://github.com/jpauloaraujo/ClinicalStudyPB/commit/ccb19d21c67b163d59367bb5f350bcb4a8962f30

A consulta ao GitHub Actions identificou uma execução de CI concluída com sucesso para esse commit.

Esse commit pode ser considerado candidato técnico à tag, mas a criação da tag deve aguardar a confirmação do escopo final da Release 2 e a integração das alterações de documentação ainda locais.

## 8. Conclusão

Os testes de backend, web e componentes mobile apresentaram resultados positivos, e a cobertura do código de negócio do backend atingiu 99,6%.

Entretanto, a regressão E2E Web apresentou uma falha no RF13 e o workflow mobile ainda não executou o fluxo Maestro com sucesso.

Portanto, a Release 2 ainda não deve ser declarada integralmente validada. As pendências precisam ser tratadas ou formalmente registradas como problemas conhecidos, com justificativa e aceite apropriado, antes da entrega final.

---

## 9. Atualização de 12/12/2026 (antes da tag `release2`)

As seções 1 a 8 registram a verificação de 10/12/2026 e foram mantidas. Depois dela, o commit `a7b593661006f0fcaf18196142a1a007898d9a8e` chegou à `main` com todas as verificações aprovadas:

| Verificação | Resultado | Execução |
|---|---|---|
| Backend (H2 e PostgreSQL), Web, Mobile e Ambiente Docker | Aprovado | [CI](https://github.com/jpauloaraujo/ClinicalStudyPB/actions/runs/49022388042) |
| E2E Web, regressão completa (54 testes) e check `E2E (Playwright)` | Aprovado | [E2E Web](https://github.com/jpauloaraujo/ClinicalStudyPB/actions/runs/49022388077) |
| E2E Mobile (Maestro, `e2e-release2.yaml`) | Aprovado | [E2E Mobile](https://github.com/jpauloaraujo/ClinicalStudyPB/actions/runs/49022388105) |

- **D-S4-01 resolvido:** ajuste no cenário `desfecho-visita.spec.ts` (data da visita ausente e fuso do navegador de teste).
- **D-S4-02 resolvido:** o workflow executou o fluxo Maestro no emulador.
- **Requisitos:** com isso, RF13 e RF17 a RF20 passam a ter validação integrada aprovada; a matriz da seção 4 retrata a situação de 10/12.
- **Commit candidato:** o da seção 7 (`ccb19d2`) é anterior às entregas T157 a T159 e deixa de valer. A tag deve apontar para o commit da `main` com o CI verde que contém esta atualização. Em relação ao commit analisado em 10/12 (`0e26a8d`), mudaram os workflows do CI, um cenário E2E, um teste da web (uma linha) e a documentação.
