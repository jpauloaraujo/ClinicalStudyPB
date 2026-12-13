# Problemas conhecidos da Release 2 (T162)

Situação em 12/12/2026. Não há falha de teste em aberto nas verificações do commit `a7b5936`. O detalhe de cada item está no [registro de defeitos](../testes/registro-de-defeitos.md), seção 8.

| Item | O que fica | Efeito |
|---|---|---|
| D-S3-06 | Conferências manuais da T84 sem registro | Sem evidência dessas conferências; os E2E de T79 e T86 existem |
| D-S3-10 | Falha local isolada do `DemoDataIntegrationTest` sem causa esclarecida | Sem nova ocorrência registrada |
| D-S3-11 | `VisitaAgendada` sem `@PreUpdate`, sem decisão do revisor | Nenhuma falha de teste associada |
| D-S3-03 | Commit da T96 entrou na `develop` sem Pull Request | Questão de processo |
| Capturas do app | RF17 a RF20 sem imagens em `docs/imagens/` | Só documentação |
| Fluxo Maestro | O RF19 é verificado por estados semeados; a confirmação e o pedido de reagendamento não são acionados pelo fluxo | Essas ações ficam cobertas pelos testes de componente do app e de backend |
| Clone limpo (T161) | Subida com Docker Compose não testada fora do CI; ver o [registro](clone-limpo-release2.md) | A instalação por outra equipe não foi comprovada |
