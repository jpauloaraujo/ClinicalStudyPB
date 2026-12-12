
# Passagem de bastão — PBI-31 para PBI-32

**Projeto:** ClinicalStudyPB  
**Release:** Release 2  
**Origem:** I1 — Qualidade, regressão e preparação da Release 2  
**Destino:** I2 — Planning, documentação e entrega da Release 2  
**Data:** 10/12/2026

## 1. Estado da validação

O relatório consolidado de testes foi preparado em:

`docs/testes/release2.md`

Resultados da execução de 10/12/2026:

- Backend: 1.700 testes aprovados em H2 e 1.700 em PostgreSQL real.
- Web: 467 testes aprovados.
- App: 397 testes aprovados.
- E2E Web: 53 cenários aprovados e 1 falha.
- E2E Mobile: fluxo não executado com sucesso.
- Cobertura do código de negócio do backend: 99,6%.

## 2. Pendências transmitidas

Antes de considerar a regressão integralmente aprovada, é necessário:

1. Corrigir o cenário de desfecho de visita (RF13), que recebeu `409 VISITA_DIA_DUPLICADO`.
2. Corrigir a chamada do Maestro no workflow `.github/workflows/e2e-mobile.yml`, que está passando o caminho do fluxo incorretamente.
3. Executar novamente os workflows e registrar os resultados atualizados.
4. Conferir a lista de problemas conhecidos e os registros oficiais da T162.

## 3. Commit candidato

Commit identificado na `main`:

`ccb19d21c67b163d59367bb5f350bcb4a8962f30`

Link:

https://github.com/jpauloaraujo/ClinicalStudyPB/commit/ccb19d21c67b163d59367bb5f350bcb4a8962f30

A execução de CI associada a esse commit foi concluída com sucesso.

O commit é candidato técnico, mas a tag `release2` deve aguardar a conclusão das verificações finais e a integração da documentação da Release 2.

## 4. Arquivos e evidências

- Relatório de testes: `docs/testes/release2.md`
- Evidência mobile RF19/RF20: `docs/sprint4/e2e-mobile-evidencia.md`
- Fluxo Maestro integrado: `mobile/ClinicalStudyPB/.maestro/e2e-release2.yaml`
- Workflow mobile: `.github/workflows/e2e-mobile.yml`
- Triagem de defeitos: `docs/design/sprint4/T162-triagem-e-correcao-de-defeitos-da-release-2.md`

## 5. Orientação para I2

A documentação pode prosseguir com os resultados atuais, desde que as pendências sejam descritas sem declarar os testes ainda não executados como aprovados.

A tag e a GitHub Release devem ser criadas somente após a confirmação do commit final, da documentação integrada e do estado de CI exigido para a entrega.
