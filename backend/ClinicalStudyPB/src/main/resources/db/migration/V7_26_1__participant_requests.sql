-- T122 (Sprint 4, PBI-26 a PBI-28): confirmação de presença na visita agendada e solicitações do participante
-- (reagendamento e retirada). Nenhum dado é apagado e nenhuma chave estrangeira usa ON DELETE CASCADE.
-- A regra de no máximo um pedido PENDENTE por visita fica no serviço, com bloqueio: não há índice único parcial,
-- porque o H2 dos testes não o suporta.

ALTER TABLE visitas_agendadas
    ADD COLUMN IF NOT EXISTS presenca_confirmada_em TIMESTAMP;

CREATE TABLE IF NOT EXISTS solicitacoes_participante (
    id                  UUID         NOT NULL,
    participacao_id     UUID         NOT NULL,
    tipo                VARCHAR(20)  NOT NULL,
    visita_agendada_id  UUID,
    motivo              VARCHAR(500),
    data_preferida      DATE,
    situacao            VARCHAR(20)  NOT NULL DEFAULT 'PENDENTE',
    resposta            VARCHAR(500),
    respondido_por_id   UUID,
    criado_em           TIMESTAMP    NOT NULL,
    respondido_em       TIMESTAMP,
    versao              BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT pk_solicitacoes_participante PRIMARY KEY (id),
    CONSTRAINT fk_solicitacoes_participacao FOREIGN KEY (participacao_id)
        REFERENCES participacoes (id) ON DELETE RESTRICT,
    CONSTRAINT fk_solicitacoes_visita_agendada FOREIGN KEY (visita_agendada_id)
        REFERENCES visitas_agendadas (id) ON DELETE RESTRICT,
    CONSTRAINT fk_solicitacoes_respondido_por FOREIGN KEY (respondido_por_id)
        REFERENCES usuarios (id) ON DELETE RESTRICT,
    CONSTRAINT chk_solicitacoes_tipo CHECK (tipo IN ('REAGENDAMENTO', 'RETIRADA')),
    CONSTRAINT chk_solicitacoes_situacao CHECK (situacao IN ('PENDENTE', 'ATENDIDA', 'RECUSADA')),
    CONSTRAINT chk_solicitacoes_campos_por_tipo CHECK (
        (tipo <> 'REAGENDAMENTO' OR (visita_agendada_id IS NOT NULL AND motivo IS NOT NULL))
        AND (tipo <> 'RETIRADA' OR (visita_agendada_id IS NULL AND data_preferida IS NULL))
    ),
    -- Pendente não tem data de resposta; respondida tem. Recusa exige resposta. Retirada nunca é recusada (regra 5).
    CONSTRAINT chk_solicitacoes_resposta CHECK (
        ((situacao = 'PENDENTE' AND respondido_em IS NULL)
            OR (situacao <> 'PENDENTE' AND respondido_em IS NOT NULL))
        AND (situacao <> 'RECUSADA' OR resposta IS NOT NULL)
        AND (tipo <> 'RETIRADA' OR situacao <> 'RECUSADA')
    )
);

CREATE INDEX IF NOT EXISTS idx_solicitacoes_participacao
    ON solicitacoes_participante (participacao_id);

CREATE INDEX IF NOT EXISTS idx_solicitacoes_visita
    ON solicitacoes_participante (visita_agendada_id);

CREATE INDEX IF NOT EXISTS idx_solicitacoes_situacao_tipo
    ON solicitacoes_participante (situacao, tipo);
