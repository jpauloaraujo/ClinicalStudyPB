
# Sequência — Agendamento, desfecho e resultado da visita

Fluxo de acompanhamento de uma visita prevista: o coordenador agenda a visita, registra seu desfecho e o pesquisador consulta e registra os resultados das atividades de avaliação clínica.

```mermaid
sequenceDiagram
    autonumber
    actor C as Coordenador
    actor P as Pesquisador
    participant API as API REST
    participant AG as AgendamentoController
    participant VS as VisitaAgendadaController
    participant RS as ResultadoAtividadeController
    participant AS as AgendamentoService
    participant DS as VisitaAgendadaService
    participant RAS as ResultadoAtividadeService
    participant DB as PostgreSQL

    C->>API: POST /api/participacoes/{participacaoId}/visitas-agendadas
    API->>AG: Validar autenticação e permissão
    AG->>AS: agendar(participacaoId, visitaPlanejadaId, dataHora, usuarioId)
    AS->>DB: Validar participação, visita e janela de datas
    AS->>DB: Persistir visita agendada
    DB-->>AS: Visita criada
    AS-->>AG: VisitaAgendada
    AG-->>C: 201 Created + VisitaAgendadaResponse

    Note over C,DB: A visita permanece AGENDADA até o registro do desfecho.

    C->>API: POST /api/visitas-agendadas/{id}/desfecho
    API->>VS: Validar perfil COORDENADOR
    VS->>DS: registrarDesfecho(id, dados, usuarioId)
    DS->>DB: Bloquear e consultar visita e estudo
    DS->>DS: Validar estado e regras do desfecho
    alt Desfecho REALIZADA
        DS->>DB: Atualizar situação para REALIZADA e data/hora real
    else Desfecho AUSENTE
        DS->>DB: Atualizar situação para AUSENTE
    else Desfecho CANCELADA
        DS->>DB: Atualizar situação para CANCELADA e motivo
    end
    DS->>DB: Fechar reagendamento pendente, quando aplicável
    DB-->>DS: Transação concluída
    DS-->>VS: Visita atualizada
    VS-->>C: 200 OK + VisitaAgendadaResponse

    Note over P,DB: O registro de resultados só é permitido para visita REALIZADA e atividade de avaliação clínica.

    P->>API: GET /api/visitas-agendadas/{id}/resultados
    API->>RS: Validar perfil PESQUISADOR ou COORDENADOR
    RS->>RAS: consultarResposta(id)
    RAS->>DB: Consultar atividades e resultados
    DB-->>RAS: Resultados registrados e pendentes
    RAS-->>RS: ResultadosDaVisitaResponse
    RS-->>P: 200 OK + resultados

    P->>API: PUT /api/visitas-agendadas/{id}/resultados/{acaoId}
    API->>RS: Validar perfil PESQUISADOR
    RS->>RAS: registrarResposta(id, acaoId, dados, usuarioId)
    rect rgb(235, 245, 255)
        Note over RAS,DB: Transação de registro ou edição do resultado
        RAS->>DB: Validar visita, atividade e estudo
        RAS->>DB: Inserir ou atualizar ResultadoAtividade
        DB-->>RAS: Resultado persistido
    end
    RAS-->>RS: ResultadoAtividadeResponse
    RS-->>P: 201 Created (novo) ou 200 OK (edição)

    opt Regra de negócio violada
        API-->>C: 409 — conflito da regra da visita
        API-->>P: 409 VISITA_NAO_REALIZADA ou ESTUDO_ENCERRADO
    end
```

## Regras importantes

- O agendamento e o reagendamento são operações exclusivas do coordenador.
- O desfecho é registrado pelo coordenador e não pode ser desfeito.
- Os resultados são fictícios e só podem ser registrados pelo pesquisador.
- O coordenador pode consultar os resultados, mas não alterá-los.
- O resultado pode ser editado enquanto o estudo não estiver encerrado.
- O registro ou edição do resultado é realizado em uma transação.
