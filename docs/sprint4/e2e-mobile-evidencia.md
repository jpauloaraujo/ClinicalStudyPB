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
