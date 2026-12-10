-- T157 - Complementa a demonstracao da Release 2 com um estudo encerrado e uma presenca confirmada.
-- Executa por ultimo (ordem alfabetica, depois de R__demo_28_pedidos_retirada.sql).
-- Somente dados ficticios. IDs fixos e guardas tornam a carga repetivel sem duplicar nem sobrescrever alteracoes.

INSERT INTO estudos (id, titulo, objetivo, responsavel_id, data_inicio, data_fim, limite_participantes, status)
SELECT CAST('d7300000-0000-4000-8000-000000002901' AS UUID), 'Demo - Estudo encerrado',
       'Demonstrar um estudo ficticio que concluiu suas etapas.',
       u.id, CAST(CURRENT_DATE - INTERVAL '90' DAY AS DATE), CAST(CURRENT_DATE - INTERVAL '30' DAY AS DATE), 10,
       'ENCERRADO'
FROM usuarios u
WHERE u.email = 'demo.pesquisador@clinicalstudy.test'
  AND NOT EXISTS (SELECT 1 FROM estudos e WHERE e.id = CAST('d7300000-0000-4000-8000-000000002901' AS UUID));

INSERT INTO historico_status_estudo (id, estudo_id, estado_anterior, estado_novo, usuario_id, data_hora)
SELECT CAST(v.id AS UUID), CAST('d7300000-0000-4000-8000-000000002901' AS UUID),
       v.estado_anterior, v.estado_novo, u.id, CAST(CURRENT_DATE AS TIMESTAMP) - v.dias * INTERVAL '1' DAY + INTERVAL '9' HOUR
FROM (VALUES
    ('d7300000-0000-4000-8000-000000002902', 'PLANEJAMENTO', 'RECRUTAMENTO', 90),
    ('d7300000-0000-4000-8000-000000002903', 'RECRUTAMENTO', 'EXECUCAO', 60),
    ('d7300000-0000-4000-8000-000000002904', 'EXECUCAO', 'ENCERRADO', 30)
) AS v(id, estado_anterior, estado_novo, dias)
JOIN usuarios u ON u.email = 'demo.pesquisador@clinicalstudy.test'
WHERE EXISTS (SELECT 1 FROM estudos e WHERE e.id = CAST('d7300000-0000-4000-8000-000000002901' AS UUID))
  AND NOT EXISTS (SELECT 1 FROM historico_status_estudo h WHERE h.id = CAST(v.id AS UUID));

-- Pedido pendente da conta mobile vinculada a CAND-001; os scripts anteriores incluem pedidos sem conta.
INSERT INTO solicitacoes_participante (id, participacao_id, tipo, visita_agendada_id, motivo, data_preferida,
                                       situacao, resposta, respondido_por_id, criado_em, respondido_em, versao)
SELECT CAST('d7300000-0000-4000-8000-000000002696' AS UUID),
       CAST('d7300000-0000-4000-8000-000000002621' AS UUID), 'REAGENDAMENTO',
       CAST('d7300000-0000-4000-8000-000000002683' AS UUID), 'Compromisso no horario',
       CAST(CURRENT_DATE + INTERVAL '28' DAY AS DATE), 'PENDENTE', NULL, NULL,
       CURRENT_TIMESTAMP - INTERVAL '1' DAY, NULL, 0
WHERE EXISTS (
    SELECT 1
    FROM visitas_agendadas va
    JOIN participacoes p ON p.id = va.participacao_id
    JOIN candidatos c ON c.id = p.candidato_id
    JOIN usuarios u ON u.id = c.usuario_id
    WHERE va.id = CAST('d7300000-0000-4000-8000-000000002683' AS UUID)
      AND va.situacao = 'AGENDADA'
      AND p.id = CAST('d7300000-0000-4000-8000-000000002621' AS UUID)
      AND u.email = 'demo.solicitante@clinicalstudy.test'
)
  AND NOT EXISTS (SELECT 1 FROM solicitacoes_participante s
                  WHERE s.id = CAST('d7300000-0000-4000-8000-000000002696' AS UUID))
  AND NOT EXISTS (SELECT 1 FROM solicitacoes_participante s
                  WHERE s.visita_agendada_id = CAST('d7300000-0000-4000-8000-000000002683' AS UUID)
                    AND s.situacao = 'PENDENTE');

-- A conta mobile demo.solicitante tem uma visita futura confirmada; a coluna representa a confirmacao do RF19.
UPDATE visitas_agendadas
SET presenca_confirmada_em = CURRENT_TIMESTAMP - INTERVAL '1' DAY
WHERE id = CAST('d7300000-0000-4000-8000-000000002682' AS UUID)
  AND participacao_id = CAST('d7300000-0000-4000-8000-000000002621' AS UUID)
  AND presenca_confirmada_em IS NULL;
