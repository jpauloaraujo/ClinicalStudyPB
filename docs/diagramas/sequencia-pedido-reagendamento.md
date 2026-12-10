
# Sequência — Pedido de reagendamento do aplicativo até o atendimento na web

Fluxo em que o participante solicita uma nova data para uma visita pelo aplicativo mobile. O coordenador consulta o pedido na aplicação web e pode atendê-lo ou recusá-lo.

```mermaid
sequenceDiagram
    autonumber
    actor P as Participante
    actor C as Coordenador
    participant APP as Aplicativo Mobile
    participant API as API REST
    participant ME as MeController
    participant SP as SolicitacaoParticipanteService
    participant WEB as Aplicação Web
    participant SC as SolicitacaoController
    participant CS as SolicitacaoConsultaService
    participant AS as AtendimentoSolicitacaoService
    participant DB as PostgreSQL

    P->>APP: Escolher visita e informar motivo
    APP->>API: POST /api/me/visitas/{visitaAgendadaId}/pedidos-reagendamento
    API->>ME: Validar perfil PARTICIPANTE
    ME->>SP: pedirReagendamento(usuarioId, visitaId, motivo, dataPreferida)
    SP->>DB: Identificar participação pelo token
    SP->>DB: Validar visita, estudo e regras do pedido
    SP->>DB: Criar solicitação com situação PENDENTE
    DB-->>SP: Solicitação criada
    SP-->>ME: Solicitação
    ME-->>API: MinhaSolicitacaoResponse
    API-->>APP: 201 Created
    APP-->>P: Exibir pedido pendente

    Note over P,DB: A solicitação não altera a data da visita. Somente o coordenador pode reagendar.

    P->>APP: Consultar meus pedidos
    APP->>API: GET /api/me/pedidos
    API->>ME: Validar perfil PARTICIPANTE
    ME->>SP: listar(usuarioId)
    SP->>DB: Consultar pedidos da conta
    DB-->>SP: Pedidos e respectivas situações
    SP-->>ME: Lista de solicitações
    ME-->>APP: 200 OK
    APP-->>P: Exibir situação e resposta

    C->>WEB: Abrir solicitações do estudo
    WEB->>API: GET /api/estudos/{estudoId}/solicitacoes
    API->>SC: Validar perfil COORDENADOR ou PESQUISADOR
    SC->>CS: listar(estudoId, filtros, pagina, tamanho)
    CS->>DB: Consultar solicitações
    DB-->>CS: Lista paginada
    CS-->>SC: Solicitações
    SC-->>WEB: 200 OK
    WEB-->>C: Exibir pedidos pendentes

    alt Coordenador atende o pedido
        C->>WEB: Escolher nova data e atender
        WEB->>API: POST /api/solicitacoes/{solicitacaoId}/atendimento
        API->>SC: Validar perfil COORDENADOR
        SC->>AS: atender(solicitacaoId, dataHora, usuarioId)
        rect rgb(235, 245, 255)
            Note over AS,DB: Transação única de atendimento
            AS->>DB: Bloquear participação, visita e solicitação
            AS->>AS: Validar situação e regras do RF12
            AS->>DB: Atualizar data e hora da visita
            AS->>DB: Limpar confirmação de presença
            AS->>DB: Marcar solicitação como ATENDIDA
            DB-->>AS: Transação concluída
        end
        AS-->>SC: Solicitação atualizada
        SC-->>WEB: 200 OK
        WEB-->>C: Exibir pedido atendido
    else Coordenador recusa o pedido
        C->>WEB: Informar resposta e recusar
        WEB->>API: POST /api/solicitacoes/{solicitacaoId}/recusa
        API->>SC: Validar perfil COORDENADOR
        SC->>AS: recusar(solicitacaoId, resposta, usuarioId)
        AS->>DB: Validar pedido e registrar resposta
        DB-->>AS: Solicitação RECUSADA
        AS-->>SC: Solicitação atualizada
        SC-->>WEB: 200 OK
        WEB-->>C: Exibir pedido recusado
    end

    P->>APP: Consultar pedidos novamente
    APP->>API: GET /api/me/pedidos
    API->>ME: Consultar pedidos da conta
    ME->>SP: listar(usuarioId)
    SP->>DB: Consultar situação atualizada
    DB-->>SP: Pedido ATENDIDA ou RECUSADA
    SP-->>ME: Lista atualizada
    ME-->>APP: 200 OK
    APP-->>P: Exibir situação e resposta

    opt Regra de negócio violada
        API-->>APP: 409 — visita não agendada, participante retirado ou pedido pendente incompatível
        API-->>WEB: 409 — pedido já respondido ou data fora da janela
    end
```

## Regras importantes

- O participante só pode solicitar reagendamento de uma visita própria.
- O pedido nasce com situação `PENDENTE`.
- A solicitação não altera a visita automaticamente.
- O atendimento e a recusa são operações exclusivas do coordenador.
- O pesquisador consulta os pedidos em modo somente leitura.
- O atendimento atualiza a visita e a solicitação na mesma transação.
- Ao atender, a confirmação de presença anterior é removida, pois se referia à data antiga.
- Um pedido já respondido não pode ser atendido ou recusado novamente.
