-- T142 (Sprint 4, RF20) - Pedidos de retirada voluntaria no estudo "Demo - Solicitacoes do participante" (criado por
-- R__demo_26_solicitacoes.sql, que roda antes: a ordem das migrations repetiveis e a da descricao, demo 26 < demo 28).
-- Somente dados ficticios. Perfil demo. Base de demonstracao do PBI-28.
--
-- D = data da carga. Os dois participantes foram incluidos em D-5 e nao tem conta de participante.
--   CAND-004 "Pessoa Upsilon (Ficticia)": Retorno A AGENDADA D+7 15:00; pedido de retirada PENDENTE (feito em D-1,
--            motivo "Mudanca de cidade"); participacao ATIVO. O coordenador efetiva pela aba Solicitacoes ou pela ficha.
--   CAND-005 "Pessoa Phi (Ficticia)": Retorno A CANCELADA (D+8 09:00, motivo "retirada do estudo"); pedido de retirada
--            ATENDIDO em D-2; retirada registrada em D-2 (solicitante PARTICIPANTE); participacao RETIRADO.
-- Ids fixos d7300000-0000-4000-8000-0000000026NN (faixas reservadas pelo script 26): 14-15 candidatos; 24-25
-- participacoes; 54-55 avaliacoes; 64-65 respostas; 74-75 consentimentos; 87-88 visitas agendadas; 93-94 pedidos;
-- 95 retirada.
-- Com os scripts 26 e 28 o estudo tem visita realizada, atrasada, pendente, cancelada e (no Retorno B de CAND-002,
-- CAND-003, CAND-004 e CAND-005) nao agendada, alem de pedidos pendentes e atendido.
-- INSERT ... WHERE NOT EXISTS: repetir a carga nao duplica nem restaura o que o usuario alterou.

INSERT INTO candidatos (id, estudo_id, codigo, nome_ficticio, data_nascimento, contato, usuario_id, situacao)
SELECT CAST(v.id AS UUID), CAST('d7300000-0000-4000-8000-000000002601' AS UUID), v.codigo, v.nome, DATE '1990-01-01', NULL, NULL, 'INCLUIDO'
FROM (VALUES
    ('d7300000-0000-4000-8000-000000002614', 'CAND-004', 'Pessoa Upsilon (Ficticia)'),
    ('d7300000-0000-4000-8000-000000002615', 'CAND-005', 'Pessoa Phi (Ficticia)')
) AS v(id, codigo, nome)
WHERE EXISTS (SELECT 1 FROM estudos e WHERE e.id = CAST('d7300000-0000-4000-8000-000000002601' AS UUID))
  AND NOT EXISTS (SELECT 1 FROM candidatos c WHERE c.id = CAST(v.id AS UUID));

INSERT INTO avaliacoes_elegibilidade (id, candidato_id, data_avaliacao, avaliador_id, resultado, pontuacao, vigente)
SELECT CAST(v.id AS UUID), CAST(v.candidato AS UUID), CAST(CURRENT_DATE AS TIMESTAMP) - INTERVAL '10' DAY + INTERVAL '10' HOUR,
       u.id, 'APROVADO', 1, TRUE
FROM (VALUES
    ('d7300000-0000-4000-8000-000000002654', 'd7300000-0000-4000-8000-000000002614'),
    ('d7300000-0000-4000-8000-000000002655', 'd7300000-0000-4000-8000-000000002615')
) AS v(id, candidato)
JOIN usuarios u ON u.email = 'demo.coordenador@clinicalstudy.test'
WHERE EXISTS (SELECT 1 FROM candidatos c WHERE c.id = CAST(v.candidato AS UUID))
  AND NOT EXISTS (SELECT 1 FROM avaliacoes_elegibilidade a WHERE a.id = CAST(v.id AS UUID))
  AND NOT EXISTS (SELECT 1 FROM avaliacoes_elegibilidade a WHERE a.candidato_id = CAST(v.candidato AS UUID));

INSERT INTO respostas_avaliacao (id, avaliacao_id, criterio_id, aplica, observacao)
SELECT CAST(v.id AS UUID), CAST(v.avaliacao AS UUID), CAST('d7300000-0000-4000-8000-000000002602' AS UUID), TRUE, 'Resposta ficticia para demonstracao.'
FROM (VALUES
    ('d7300000-0000-4000-8000-000000002664', 'd7300000-0000-4000-8000-000000002654'),
    ('d7300000-0000-4000-8000-000000002665', 'd7300000-0000-4000-8000-000000002655')
) AS v(id, avaliacao)
WHERE EXISTS (SELECT 1 FROM avaliacoes_elegibilidade a WHERE a.id = CAST(v.avaliacao AS UUID))
  AND EXISTS (SELECT 1 FROM criterios c WHERE c.id = CAST('d7300000-0000-4000-8000-000000002602' AS UUID))
  AND NOT EXISTS (SELECT 1 FROM respostas_avaliacao r WHERE r.id = CAST(v.id AS UUID));

INSERT INTO consentimentos (id, candidato_id, data_hora, responsavel_id, versao_termo)
SELECT CAST(v.id AS UUID), CAST(v.candidato AS UUID), CAST(CURRENT_DATE AS TIMESTAMP) - INTERVAL '10' DAY + INTERVAL '11' HOUR,
       u.id, 'TCLE-SIMULADO v1'
FROM (VALUES
    ('d7300000-0000-4000-8000-000000002674', 'd7300000-0000-4000-8000-000000002614'),
    ('d7300000-0000-4000-8000-000000002675', 'd7300000-0000-4000-8000-000000002615')
) AS v(id, candidato)
JOIN usuarios u ON u.email = 'demo.coordenador@clinicalstudy.test'
WHERE EXISTS (SELECT 1 FROM candidatos c WHERE c.id = CAST(v.candidato AS UUID))
  AND NOT EXISTS (SELECT 1 FROM consentimentos c WHERE c.candidato_id = CAST(v.candidato AS UUID));

-- Participacoes: inclusao em D-5; CAND-005 ja nasce RETIRADO (a vaga continua ocupada)
INSERT INTO participacoes (id, candidato_id, estudo_id, data_inclusao, incluido_por_id, situacao)
SELECT CAST(v.id AS UUID), CAST(v.candidato AS UUID), CAST('d7300000-0000-4000-8000-000000002601' AS UUID),
       CAST(CURRENT_DATE - INTERVAL '5' DAY AS DATE), u.id, v.situacao
FROM (VALUES
    ('d7300000-0000-4000-8000-000000002624', 'd7300000-0000-4000-8000-000000002614', 'ATIVO'),
    ('d7300000-0000-4000-8000-000000002625', 'd7300000-0000-4000-8000-000000002615', 'RETIRADO')
) AS v(id, candidato, situacao)
JOIN usuarios u ON u.email = 'demo.coordenador@clinicalstudy.test'
WHERE EXISTS (SELECT 1 FROM candidatos c WHERE c.id = CAST(v.candidato AS UUID))
  AND NOT EXISTS (SELECT 1 FROM participacoes p WHERE p.candidato_id = CAST(v.candidato AS UUID));

-- Retorno A de CAND-004 (AGENDADA D+7 15:00) e de CAND-005 (CANCELADA D+8 09:00 pela retirada)
INSERT INTO visitas_agendadas (id, participacao_id, visita_planejada_id, data_hora_agendada, situacao,
                               data_hora_realizada, motivo, observacao, versao,
                               criado_por_id, criado_em, alterado_por_id, alterado_em)
SELECT CAST('d7300000-0000-4000-8000-000000002687' AS UUID), CAST('d7300000-0000-4000-8000-000000002624' AS UUID), CAST('d7300000-0000-4000-8000-000000002632' AS UUID), CAST(CURRENT_DATE AS TIMESTAMP) + INTERVAL '7' DAY + INTERVAL '15' HOUR, 'AGENDADA',
       NULL, NULL, NULL, 0, u.id, CURRENT_TIMESTAMP, u.id, CURRENT_TIMESTAMP
FROM usuarios u
WHERE u.email = 'demo.coordenador@clinicalstudy.test'
  AND EXISTS (SELECT 1 FROM participacoes p WHERE p.id = CAST('d7300000-0000-4000-8000-000000002624' AS UUID))
  AND NOT EXISTS (SELECT 1 FROM visitas_agendadas v WHERE v.participacao_id = CAST('d7300000-0000-4000-8000-000000002624' AS UUID) AND v.visita_planejada_id = CAST('d7300000-0000-4000-8000-000000002632' AS UUID));

INSERT INTO visitas_agendadas (id, participacao_id, visita_planejada_id, data_hora_agendada, situacao,
                               data_hora_realizada, motivo, observacao, versao,
                               criado_por_id, criado_em, alterado_por_id, alterado_em)
SELECT CAST('d7300000-0000-4000-8000-000000002688' AS UUID), CAST('d7300000-0000-4000-8000-000000002625' AS UUID), CAST('d7300000-0000-4000-8000-000000002632' AS UUID), CAST(CURRENT_DATE AS TIMESTAMP) + INTERVAL '8' DAY + INTERVAL '9' HOUR, 'CANCELADA',
       NULL, 'retirada do estudo', NULL, 0, u.id, CURRENT_TIMESTAMP, u.id, CURRENT_TIMESTAMP
FROM usuarios u
WHERE u.email = 'demo.coordenador@clinicalstudy.test'
  AND EXISTS (SELECT 1 FROM participacoes p WHERE p.id = CAST('d7300000-0000-4000-8000-000000002625' AS UUID))
  AND NOT EXISTS (SELECT 1 FROM visitas_agendadas v WHERE v.participacao_id = CAST('d7300000-0000-4000-8000-000000002625' AS UUID) AND v.visita_planejada_id = CAST('d7300000-0000-4000-8000-000000002632' AS UUID));

-- Registro formal da retirada de CAND-005 em D-2 (solicitante PARTICIPANTE, como na efetivacao do pedido)
INSERT INTO retiradas_participacao (id, participacao_id, data_retirada, motivo, solicitante, registrado_por_id, registrado_em)
SELECT CAST('d7300000-0000-4000-8000-000000002695' AS UUID), CAST('d7300000-0000-4000-8000-000000002625' AS UUID),
       CAST(CURRENT_DATE - INTERVAL '2' DAY AS DATE), 'Mudança de cidade', 'PARTICIPANTE',
       u.id, CAST(CURRENT_DATE AS TIMESTAMP) - INTERVAL '2' DAY + INTERVAL '14' HOUR
FROM usuarios u
WHERE u.email = 'demo.coordenador@clinicalstudy.test'
  AND EXISTS (SELECT 1 FROM participacoes p WHERE p.id = CAST('d7300000-0000-4000-8000-000000002625' AS UUID))
  AND NOT EXISTS (SELECT 1 FROM retiradas_participacao r WHERE r.participacao_id = CAST('d7300000-0000-4000-8000-000000002625' AS UUID))
  AND NOT EXISTS (SELECT 1 FROM retiradas_participacao r WHERE r.id = CAST('d7300000-0000-4000-8000-000000002695' AS UUID));

-- Pedido de retirada PENDENTE de CAND-004 (feito em D-1) e pedido ATENDIDO de CAND-005 (feito em D-3, efetivado em D-2)
INSERT INTO solicitacoes_participante (id, participacao_id, tipo, visita_agendada_id, motivo, data_preferida,
                                       situacao, resposta, respondido_por_id, criado_em, respondido_em, versao)
SELECT CAST('d7300000-0000-4000-8000-000000002693' AS UUID), CAST('d7300000-0000-4000-8000-000000002624' AS UUID), 'RETIRADA', NULL, 'Mudança de cidade', NULL,
       'PENDENTE', NULL, NULL, CURRENT_TIMESTAMP - INTERVAL '1' DAY, NULL, 0
WHERE EXISTS (SELECT 1 FROM participacoes p WHERE p.id = CAST('d7300000-0000-4000-8000-000000002624' AS UUID) AND p.situacao = 'ATIVO')
  AND NOT EXISTS (SELECT 1 FROM solicitacoes_participante s WHERE s.id = CAST('d7300000-0000-4000-8000-000000002693' AS UUID))
  AND NOT EXISTS (SELECT 1 FROM solicitacoes_participante s WHERE s.participacao_id = CAST('d7300000-0000-4000-8000-000000002624' AS UUID) AND s.tipo = 'RETIRADA' AND s.situacao = 'PENDENTE');

INSERT INTO solicitacoes_participante (id, participacao_id, tipo, visita_agendada_id, motivo, data_preferida,
                                       situacao, resposta, respondido_por_id, criado_em, respondido_em, versao)
SELECT CAST('d7300000-0000-4000-8000-000000002694' AS UUID), CAST('d7300000-0000-4000-8000-000000002625' AS UUID), 'RETIRADA', NULL, 'Motivos pessoais', NULL,
       'ATENDIDA', NULL, u.id, CURRENT_TIMESTAMP - INTERVAL '3' DAY, CAST(CURRENT_DATE AS TIMESTAMP) - INTERVAL '2' DAY + INTERVAL '14' HOUR, 1
FROM usuarios u
WHERE u.email = 'demo.coordenador@clinicalstudy.test'
  AND EXISTS (SELECT 1 FROM participacoes p WHERE p.id = CAST('d7300000-0000-4000-8000-000000002625' AS UUID))
  AND NOT EXISTS (SELECT 1 FROM solicitacoes_participante s WHERE s.id = CAST('d7300000-0000-4000-8000-000000002694' AS UUID))
  AND NOT EXISTS (SELECT 1 FROM solicitacoes_participante s WHERE s.participacao_id = CAST('d7300000-0000-4000-8000-000000002625' AS UUID) AND s.tipo = 'RETIRADA');

-- T151 (RF22): os candidatos de demonstração são carregados depois das migrations e ficariam sem data de cadastro, o
-- que os tiraria de qualquer relatório com período. A data é um dia antes da avaliação de cada um (relativa a
-- CURRENT_DATE); quem não tem avaliação recebe uma data de 30 dias atrás. Só candidatos de demonstração (ids d6300000 e
-- d7300000), só os ainda sem data, então rodar de novo não muda nada. Fica no fim deste script, o último da carga.
UPDATE candidatos
SET criado_em = COALESCE(
        (SELECT MIN(a.data_avaliacao) FROM avaliacoes_elegibilidade a WHERE a.candidato_id = candidatos.id),
        CAST(CURRENT_DATE AS TIMESTAMP) - INTERVAL '30' DAY + INTERVAL '10' HOUR) - INTERVAL '1' DAY
WHERE criado_em IS NULL
  AND (CAST(id AS VARCHAR(36)) LIKE 'd6300000-%' OR CAST(id AS VARCHAR(36)) LIKE 'd7300000-%');
