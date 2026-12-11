
# Sequência — Retirada voluntária do participante

Fluxo em que o participante solicita sua retirada pelo aplicativo mobile. O coordenador consulta a solicitação na aplicação web e efetiva a retirada, utilizando as regras já existentes do RF16.

```mermaid
sequenceDiagram
    autonumber
    actor P as Participante
    actor C as Coordenador
    participant APP as Aplicativo Mobile
    participant API as API REST
    participant ME as MeController
    participant SPS as SolicitacaoParticipanteService
    participant WEB as Aplicação Web
    participant SC as SolicitacaoController
    participant CS as SolicitacaoConsultaService
    participant AS as AtendimentoSolicitacaoService
    participant RS as RetiradaService
    participant FS as FechamentoDeSolicitacoes
    participant DB as PostgreSQL

    P->>APP: Abrir detalhe do estudo
    APP->>API: GET /api/me/estudos/{estudoId}
    API->>ME: Validar perfil PARTICIPANTE
    ME->>DB: Consultar estudo e participação da conta
    DB-->>ME: Dados do estudo e situação da participação
    ME-->>APP: 200 OK
    APP-->>P: Exibir opção de retirada

    P->>APP: Confirmar ciência dos efeitos da retirada
    APP->>API: POST /api/me/estudos/{estudoId}/pedido-retirada
    API->>ME: Validar perfil PARTICIPANTE
    ME->>SPS: pedirRetirada(usuarioId, estudoId, dados)
    SPS->>DB: Identificar participação pelo token
    SPS->>DB: Validar estudo, situação e ciência dos efeitos
    SPS->>DB: Criar solicitação RETIRADA como PENDENTE
    DB-->>SPS: Solicitação criada
    SPS-->>ME: Solicitação
    ME-->>API: MinhaSolicitacaoResponse
    API-->>APP: 201 Created
    APP-->>P: Exibir solicitação pendente

    Note over P,DB: O pedido não retira imediatamente o participante. A efetivação é realizada pelo coordenador.

    C->>WEB: Abrir solicitações do estudo
    WEB->>API: GET /api/estudos/{estudoId}/solicitacoes?tipo=RETIRADA&situacao=PENDENTE
    API->>SC: Validar perfil COORDENADOR ou PESQUISADOR
    SC->>CS: listar(estudoId, tipo, situacao, pagina, tamanho)
    CS->>DB: Consultar pedidos de retirada
    DB-->>CS: Solicitações pendentes
    CS-->>SC: Lista de solicitações
    SC-->>WEB: 200 OK
    WEB-->>C: Exibir pedido de retirada

    C->>WEB: Confirmar efetivação da retirada
    WEB->>API: POST /api/solicitacoes/{solicitacaoId}/retirada
    API->>SC: Validar perfil COORDENADOR
    SC->>AS: efetivarRetirada(solicitacaoId, motivo, dataRetirada, usuarioId)

    rect rgb(235, 245, 255)
        Note over AS,DB: Transação única da efetivação e retirada

        AS->>DB: Consultar participação e tipo do pedido
        AS->>DB: Bloquear participação e solicitação
        AS->>AS: Validar pedido PENDENTE
        AS->>RS: registrar(participacaoId, solicitante=PARTICIPANTE, motivo, dataRetirada)

        RS->>DB: Registrar retirada da participação
        RS->>DB: Alterar situação para RETIRADO
        RS->>DB: Cancelar visitas futuras ainda AGENDADAS
        RS->>FS: Fechar solicitações da participação
        FS->>DB: Marcar pedido de retirada como ATENDIDA
        FS->>DB: Recusar reagendamentos pendentes
        DB-->>FS: Solicitações atualizadas
        FS-->>RS: Fechamento concluído
        RS-->>AS: Retirada registrada
        AS-->>DB: Confirmar transação
    end

    AS-->>SC: RetiradaResponse
    SC-->>WEB: 201 Created
    WEB-->>C: Exibir retirada efetivada

    P->>APP: Consultar estudo novamente
    APP->>API: GET /api/me/estudos/{estudoId}
    API->>ME: Consultar participação
    ME->>DB: Consultar situação atual
    DB-->>ME: Participação RETIRADO
    ME-->>APP: 200 OK
    APP-->>P: Exibir participação como RETIRADO

    opt Regra de negócio violada
        API-->>APP: 409 — estudo encerrado, participante já retirado ou pedido pendente duplicado
        API-->>WEB: 409 — solicitação já respondida ou tipo incompatível
    end
```

## Regras importantes

- O participante solicita a retirada pelo aplicativo e confirma que está ciente dos efeitos.
- O pedido nasce com situação `PENDENTE`.
- A solicitação não efetiva a retirada automaticamente.
- Somente o coordenador pode efetivar o pedido.
- O servidor define o solicitante como `PARTICIPANTE`.
- A efetivação utiliza o serviço do RF16, evitando duplicar as regras de retirada.
- A operação é transacional: retirada, cancelamento das visitas futuras e fechamento dos pedidos precisam ser concluídos juntos.
- As visitas futuras ainda agendadas são canceladas; visitas realizadas e seus resultados são preservados.
- Os pedidos de reagendamento pendentes são recusados com a resposta `participante retirado`.
- O pedido de retirada efetivado passa para `ATENDIDA`.
- A retirada é irreversível e não libera novamente a vaga do estudo.
