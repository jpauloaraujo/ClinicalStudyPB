# Evidência do E2E mobile do RF19 (T128)

> Plano: [T128-plano-de-implementacao](../design/sprint4/T128-plano-de-implementacao.md) · Guia: [T128](../design/sprint4/T128-e2e-mobile-capturas-dados-de-demonstracao-e-passagem-de-bastao.md)

## 1. Situação: fluxo escrito, **execução em emulador não realizada**

| Item | Estado |
|---|---|
| `.maestro/fluxo-solicitacoes.yaml` e `.maestro/subfluxos/entrar.yaml` e `sair.yaml` (RQ-T128-07, 08, 09) | Escritos. **Não validados pelo Maestro**: a sintaxe segue o `fluxo-participante.yaml` da Sprint 3 e a documentação do Maestro |
| Identificadores e textos do fluxo nas telas | **Conferidos automaticamente** por `identificadores-solicitacoes-e2e.test.tsx` (12 testes), que lê o YAML |
| O mesmo roteiro, pela API, sobre os dados de demonstração | **Executado** em `DemoSolicitacoesEndpointTest` (confirmar o A, motivo curto no B, pedido do B, "Meus pedidos", isolamento dos pedidos de `CAND-002` e `CAND-003`) |
| **Execução em emulador e capturas `rf19-confirmacao`, `rf19-erro-data-preferida`, `rf19-pedido-reagendamento` e `rf19-meus-pedidos` (RQ-T128-10)** | **Não executada. Nenhuma captura foi gerada** |

**Por que não foi executada:** a máquina em que a task foi implementada (02/12/2026) não tem `adb`, `emulator` nem `maestro` (`command not found` nos três). A mesma limitação vale para os fluxos da Sprint 3 ([evidência](../sprint3/e2e-mobile-evidencia.md)). Por isso este documento **não mostra nenhuma imagem**, e o README do app marca o RF19 como "código e testes prontos, falta rodar o fluxo em emulador".

**Desvio de nome de captura (D-T128-01):** o guia pede `rf19-erro-motivo`. A tela do app **desabilita** "Enviar pedido" enquanto o motivo tem menos de 5 caracteres, então o erro de motivo não aparece no emulador. O erro visível é o da **data preferida no passado**, e a captura se chama `rf19-erro-data-preferida`. O erro de motivo do servidor (400 `MOTIVO_OBRIGATORIO`) tem teste de API e de componente.

## 2. Como executar

```bash
# 1. banco novo, no perfil demo (o fluxo MUDA os dados e as visitas "futuras" envelhecem)
docker compose down -v && docker compose up --build -d --wait
# 2. app apontando para a API do emulador, com o Expo Go aberto
cd mobile/ClinicalStudyPB
EXPO_PUBLIC_API_URL=http://10.0.2.2:8081 npm start        # terminal 1
maestro test .maestro/fluxo-solicitacoes.yaml              # terminal 2
```

Depois da execução: copie `rf19-confirmacao.png`, `rf19-erro-data-preferida.png`, `rf19-pedido-reagendamento.png` e `rf19-meus-pedidos.png` (gerados no diretório de onde o `maestro` foi chamado) para `docs/imagens/sprint4/`, troque este quadro para "executado" com a data e o resultado, e atualize a linha do RF19 no README.

## 3. Capturas esperadas

| Captura | Passo | O que mostra |
|---|---|---|
| `rf19-confirmacao` | Detalhe do Retorno A depois de confirmar | Selo "Presença confirmada" e o texto da hora; sem o botão de confirmar |
| `rf19-erro-data-preferida` | Formulário do Retorno B com data anterior a hoje | "A data não pode ser anterior a hoje." |
| `rf19-pedido-reagendamento` | Detalhe do Retorno B depois do envio | Selo "Reagendamento solicitado"; sem o botão de pedir |
| `rf19-meus-pedidos` | Perfil > Meus pedidos | Cartão "Reagendamento", "Pendente" e o motivo |

(As imagens **ainda não existem**; esta tabela só descreve o que o fluxo vai capturar.)

---

# Evidência do E2E mobile do RF20 (T142)

> Guia: [T142](../design/sprint4/T142-e2e-mobile-e-web-capturas-e-passagem-de-bastao.md) · Fluxo: `mobile/ClinicalStudyPB/.maestro/fluxo-solicitacoes.yaml` (passos 8 e 9)

## 1. Situação: fluxo escrito, **execução em emulador não realizada** (RQ-T142-07)

| Item | Estado |
|---|---|
| Passos 8 e 9 do `.maestro/fluxo-solicitacoes.yaml`: aba Estudos, **Solicitar retirada**, envio desabilitado sem a ciência, ciência e motivo, confirmação em dois passos, aviso **Retirada solicitada**, botão sumido e, em Visitas > Retorno A, o aviso de retirada em análise sem os botões do RF19 | Escritos. **Não validados pelo Maestro** |
| Identificadores e textos dos passos nas telas | **Conferidos automaticamente** por `identificadores-solicitacoes-e2e.test.tsx` (agora 16 testes), que lê o YAML e falha se um identificador ou texto do fluxo não existir em alguma tela |
| Mesmo roteiro pela API | **Executado** no E2E Playwright `retirada-voluntaria.spec.ts` (participante pede a retirada pela API, o coordenador efetiva na web e a API confirma `RETIRADO`) e em `PedidoRetiradaEndpointTest` e `EfetivacaoRetiradaTest` |
| **Execução em emulador e capturas `rf20-pedido-app` e `rf20-ciencia-obrigatoria`** | **Não executada. Nenhuma captura foi gerada** |

**Por que não foi executada:** a máquina em que a task foi implementada (07/12/2026) não tem `adb`, `emulator` nem `maestro` (`command not found` nos três). Por isso **não há imagem do app do RF20** neste repositório e o README só referencia as capturas da web (`rf20-solicitacao-web` e `rf20-efetivada`, geradas pelo Playwright).

## 2. Como executar

Igual ao RF19 (seção 2 acima), com um **banco recém-criado**: o fluxo agora também cria um pedido de retirada, então repetir sobre o mesmo banco falha.

```bash
docker compose down -v && docker compose up --build -d --wait
cd mobile/ClinicalStudyPB
EXPO_PUBLIC_API_URL=http://10.0.2.2:8081 npm start        # terminal 1
maestro test .maestro/fluxo-solicitacoes.yaml              # terminal 2
```

Depois: copie `rf20-ciencia-obrigatoria.png` e `rf20-pedido-app.png` (gerados no diretório de onde o `maestro` foi chamado) para `docs/imagens/sprint4/`, troque este quadro para "executado" com a data e o resultado e acrescente as duas imagens ao README (linha do RF20 em "Capturas").

## 3. Capturas esperadas

| Captura | Passo | O que mostra |
|---|---|---|
| `rf20-ciencia-obrigatoria` | Tela **Solicitar retirada** antes de marcar a ciência | Efeitos da retirada e **Enviar pedido de retirada** desabilitado |
| `rf20-pedido-app` | Detalhe do estudo depois da confirmação | **Retirada solicitada** com a data; sem o botão **Solicitar retirada** |

(As imagens **ainda não existem**; esta tabela só descreve o que o fluxo vai capturar.)
