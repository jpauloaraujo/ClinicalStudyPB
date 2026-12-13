# E2E mobile no CI · Release 2 (T159)

**Decisão:** o fluxo Maestro roda no CI, em um emulador Android, pelo workflow [`e2e-mobile.yml`](../../.github/workflows/e2e-mobile.yml).

| Item | Registro |
|---|---|
| Fluxo | [`e2e-release2.yaml`](../../mobile/ClinicalStudyPB/.maestro/e2e-release2.yaml) |
| Cobertura | RF17 (meus estudos), RF18 (próximas e histórico), RF19 (estados semeados de confirmação e reagendamento) e RF20 (pedido de retirada) |
| Banco | PostgreSQL com o perfil `demo`, recriado a cada execução (o fluxo altera a participação) |
| Disparo | Push em `develop` e `main` que mude o app, o backend ou o workflow; também manual |
| Resultado | Aprovado em 12/12/2026, commit `a7b5936` ([execução](https://github.com/jpauloaraujo/ClinicalStudyPB/actions/runs/49022388105)) |
| Histórico | Em 10/12 o fluxo não rodou por erro no caminho ([D-S4-02](../testes/release2.md)) |

**Limitações:** as capturas geradas ficam no artefato da execução (retenção de 14 dias) e não foram versionadas em `docs/imagens/`.
