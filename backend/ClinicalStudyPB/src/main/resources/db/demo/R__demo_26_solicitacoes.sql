-- T128 (Sprint 4, RF19) - Estudo "Demo - Solicitacoes do participante": tres participantes, uma conta nova de participante
-- e dois pedidos de reagendamento PENDENTES (base de demonstracao do PBI-27). Somente dados ficticios. Perfil demo.
-- Depende dos usuarios demo de R__dados_demonstracao.sql, que roda antes (ordem alfabetica da descricao: demo 19 < ... < demo 24 < demo 26).
-- Os estudos da Sprint 3 e as contas participante@ e demo.participante@ NAO sao alterados (os testes e os fluxos Maestro da
-- Sprint 3 dependem deles).
--
-- Estudo "Demo - Solicitacoes do participante" (EXECUCAO, limite 8), D = data da carga. Todos incluidos em D-5.
--   Visitas previstas: Triagem (dia 0 +- 3), Retorno A (dia 10 +- 7), Retorno B (dia 30 +- 7)
--   CAND-001 "Pessoa Omega (Ficticia)" conta demo.solicitante@clinicalstudy.test: Triagem REALIZADA D-5 09:00;
--            Retorno A AGENDADA D+5 09:00; Retorno B AGENDADA D+25 09:00; o script T157 finaliza com confirmacao
--            de presenca no Retorno A e pedido de reagendamento pendente no Retorno B.
--   CAND-002 "Pessoa Sigma (Ficticia)": Triagem AGENDADA D-5 14:00 (atrasada); Retorno A AGENDADA D+6 10:00;
--            pedido de reagendamento PENDENTE do Retorno A
--   CAND-003 "Pessoa Tau (Ficticia)": Retorno A AGENDADA D+4 11:00; pedido de reagendamento PENDENTE do Retorno A
-- Ids fixos d7300000-0000-4000-8000-0000000026NN: 00 conta; 01 estudo; 02 criterio; 03 historico; 11-13 candidatos;
-- 21-23 participacoes; 31-33 visitas previstas; 41-44 atividades; 51-53 avaliacoes; 61-63 respostas; 71-73 consentimentos;
-- 81-86 visitas agendadas; 91-92 pedidos. Faixas 14-15, 24-25, 87-90 e 93-95 ficam reservadas para o script de
-- retirada (T142: CAND-004 e CAND-005 neste mesmo estudo); 96 fica reservada para o complemento T157.
-- INSERT ... WHERE NOT EXISTS: repetir a carga nao duplica nem restaura o que o usuario alterou.

-- Conta do participante (mesmo hash BCrypt dos demais usuarios demo; senha de teste)
INSERT INTO usuarios (id, nome, email, senha, perfil, ativo)
SELECT CAST('d7300000-0000-4000-8000-000000002600' AS UUID), 'Participante Solicitante Demo (Ficticio)', 'demo.solicitante@clinicalstudy.test', c.senha, 'PARTICIPANTE', TRUE
FROM usuarios c
WHERE c.email = 'demo.coordenador@clinicalstudy.test'
  AND EXISTS (SELECT 1 FROM usuarios p WHERE p.email = 'demo.pesquisador@clinicalstudy.test')
  AND NOT EXISTS (SELECT 1 FROM usuarios x WHERE x.email = 'demo.solicitante@clinicalstudy.test');

INSERT INTO estudos (id, titulo, objetivo, responsavel_id, data_inicio, data_fim, limite_participantes, status)
SELECT CAST('d7300000-0000-4000-8000-000000002601' AS UUID), 'Demo - Solicitações do participante',
       'Demonstrar a confirmação de presença e o pedido de reagendamento no aplicativo apenas com dados ficticios.',
       u.id, CAST(CURRENT_DATE - INTERVAL '30' DAY AS DATE), CAST(CURRENT_DATE + INTERVAL '180' DAY AS DATE), 8, 'EXECUCAO'
FROM usuarios u
WHERE u.email = 'demo.pesquisador@clinicalstudy.test'
  AND NOT EXISTS (SELECT 1 FROM estudos e WHERE e.id = CAST('d7300000-0000-4000-8000-000000002601' AS UUID));

INSERT INTO criterios (id, estudo_id, tipo, titulo, descricao, peso, determinante)
SELECT CAST('d7300000-0000-4000-8000-000000002602' AS UUID), CAST('d7300000-0000-4000-8000-000000002601' AS UUID), 'INCLUSAO', 'Maioridade ficticia', 'Ter pelo menos dezoito anos completos.', 1.0, TRUE
WHERE EXISTS (SELECT 1 FROM estudos e WHERE e.id = CAST('d7300000-0000-4000-8000-000000002601' AS UUID))
  AND NOT EXISTS (SELECT 1 FROM criterios c WHERE c.id = CAST('d7300000-0000-4000-8000-000000002602' AS UUID));

INSERT INTO historico_status_estudo (id, estudo_id, estado_anterior, estado_novo, usuario_id, data_hora)
SELECT CAST('d7300000-0000-4000-8000-000000002603' AS UUID), CAST('d7300000-0000-4000-8000-000000002601' AS UUID), 'RECRUTAMENTO', 'EXECUCAO', u.id, CAST(CURRENT_DATE AS TIMESTAMP) - INTERVAL '10' DAY + INTERVAL '9' HOUR
FROM usuarios u
WHERE u.email = 'demo.pesquisador@clinicalstudy.test'
  AND EXISTS (SELECT 1 FROM estudos e WHERE e.id = CAST('d7300000-0000-4000-8000-000000002601' AS UUID))
  AND NOT EXISTS (SELECT 1 FROM historico_status_estudo h WHERE h.id = CAST('d7300000-0000-4000-8000-000000002603' AS UUID));

INSERT INTO visitas_planejadas (id, estudo_id, nome, dia_previsto, tolerancia, ordem)
SELECT CAST(v.id AS UUID), CAST('d7300000-0000-4000-8000-000000002601' AS UUID), v.nome, v.dia, v.tolerancia, v.ordem
FROM (VALUES
    ('d7300000-0000-4000-8000-000000002631', 'Triagem', 0, 3, 1),
    ('d7300000-0000-4000-8000-000000002632', 'Retorno A', 10, 7, 2),
    ('d7300000-0000-4000-8000-000000002633', 'Retorno B', 30, 7, 3)
) AS v(id, nome, dia, tolerancia, ordem)
WHERE EXISTS (SELECT 1 FROM estudos e WHERE e.id = CAST('d7300000-0000-4000-8000-000000002601' AS UUID))
  AND NOT EXISTS (SELECT 1 FROM visitas_planejadas p WHERE p.id = CAST(v.id AS UUID));

INSERT INTO acoes (id, visita_id, nome, descricao, categoria)
SELECT CAST(v.id AS UUID), CAST(v.visita AS UUID), v.nome, 'Procedimento simulado, sem resultado clinico real.', v.categoria
FROM (VALUES
    ('d7300000-0000-4000-8000-000000002641', 'd7300000-0000-4000-8000-000000002632', 'Escala de dor', 'QUESTIONARIO'),
    ('d7300000-0000-4000-8000-000000002642', 'd7300000-0000-4000-8000-000000002632', 'Exame físico', 'AVALIACAO_CLINICA'),
    ('d7300000-0000-4000-8000-000000002643', 'd7300000-0000-4000-8000-000000002633', 'Avaliação final', 'AVALIACAO_CLINICA'),
    ('d7300000-0000-4000-8000-000000002644', 'd7300000-0000-4000-8000-000000002633', 'Entrega de medicação', 'MEDICACAO')
) AS v(id, visita, nome, categoria)
WHERE EXISTS (SELECT 1 FROM visitas_planejadas p WHERE p.id = CAST(v.visita AS UUID))
  AND NOT EXISTS (SELECT 1 FROM acoes a WHERE a.id = CAST(v.id AS UUID));

-- Candidatos ja incluidos, com avaliacao aprovada e consentimento, como no fluxo real de recrutamento
INSERT INTO candidatos (id, estudo_id, codigo, nome_ficticio, data_nascimento, contato, usuario_id, situacao)
SELECT CAST(v.id AS UUID), CAST('d7300000-0000-4000-8000-000000002601' AS UUID), v.codigo, v.nome, DATE '1990-01-01', NULL, NULL, 'INCLUIDO'
FROM (VALUES
    ('d7300000-0000-4000-8000-000000002611', 'CAND-001', 'Pessoa Omega (Ficticia)'),
    ('d7300000-0000-4000-8000-000000002612', 'CAND-002', 'Pessoa Sigma (Ficticia)'),
    ('d7300000-0000-4000-8000-000000002613', 'CAND-003', 'Pessoa Tau (Ficticia)')
) AS v(id, codigo, nome)
WHERE EXISTS (SELECT 1 FROM estudos e WHERE e.id = CAST('d7300000-0000-4000-8000-000000002601' AS UUID))
  AND NOT EXISTS (SELECT 1 FROM candidatos c WHERE c.id = CAST(v.id AS UUID));

INSERT INTO avaliacoes_elegibilidade (id, candidato_id, data_avaliacao, avaliador_id, resultado, pontuacao, vigente)
SELECT CAST(v.id AS UUID), CAST(v.candidato AS UUID), CAST(CURRENT_DATE AS TIMESTAMP) - INTERVAL '10' DAY + INTERVAL '10' HOUR,
       u.id, 'APROVADO', 1, TRUE
FROM (VALUES
    ('d7300000-0000-4000-8000-000000002651', 'd7300000-0000-4000-8000-000000002611'),
    ('d7300000-0000-4000-8000-000000002652', 'd7300000-0000-4000-8000-000000002612'),
    ('d7300000-0000-4000-8000-000000002653', 'd7300000-0000-4000-8000-000000002613')
) AS v(id, candidato)
JOIN usuarios u ON u.email = 'demo.coordenador@clinicalstudy.test'
WHERE EXISTS (SELECT 1 FROM candidatos c WHERE c.id = CAST(v.candidato AS UUID))
  AND NOT EXISTS (SELECT 1 FROM avaliacoes_elegibilidade a WHERE a.id = CAST(v.id AS UUID))
  AND NOT EXISTS (SELECT 1 FROM avaliacoes_elegibilidade a WHERE a.candidato_id = CAST(v.candidato AS UUID));

INSERT INTO respostas_avaliacao (id, avaliacao_id, criterio_id, aplica, observacao)
SELECT CAST(v.id AS UUID), CAST(v.avaliacao AS UUID), CAST('d7300000-0000-4000-8000-000000002602' AS UUID), TRUE, 'Resposta ficticia para demonstracao.'
FROM (VALUES
    ('d7300000-0000-4000-8000-000000002661', 'd7300000-0000-4000-8000-000000002651'),
    ('d7300000-0000-4000-8000-000000002662', 'd7300000-0000-4000-8000-000000002652'),
    ('d7300000-0000-4000-8000-000000002663', 'd7300000-0000-4000-8000-000000002653')
) AS v(id, avaliacao)
WHERE EXISTS (SELECT 1 FROM avaliacoes_elegibilidade a WHERE a.id = CAST(v.avaliacao AS UUID))
  AND EXISTS (SELECT 1 FROM criterios c WHERE c.id = CAST('d7300000-0000-4000-8000-000000002602' AS UUID))
  AND NOT EXISTS (SELECT 1 FROM respostas_avaliacao r WHERE r.id = CAST(v.id AS UUID));

INSERT INTO consentimentos (id, candidato_id, data_hora, responsavel_id, versao_termo)
SELECT CAST(v.id AS UUID), CAST(v.candidato AS UUID), CAST(CURRENT_DATE AS TIMESTAMP) - INTERVAL '10' DAY + INTERVAL '11' HOUR,
       u.id, 'TCLE-SIMULADO v1'
FROM (VALUES
    ('d7300000-0000-4000-8000-000000002671', 'd7300000-0000-4000-8000-000000002611'),
    ('d7300000-0000-4000-8000-000000002672', 'd7300000-0000-4000-8000-000000002612'),
    ('d7300000-0000-4000-8000-000000002673', 'd7300000-0000-4000-8000-000000002613')
) AS v(id, candidato)
JOIN usuarios u ON u.email = 'demo.coordenador@clinicalstudy.test'
WHERE EXISTS (SELECT 1 FROM candidatos c WHERE c.id = CAST(v.candidato AS UUID))
  AND NOT EXISTS (SELECT 1 FROM consentimentos c WHERE c.candidato_id = CAST(v.candidato AS UUID));

-- Participacoes: inclusao em D-5 (dia 0 de cada participante)
INSERT INTO participacoes (id, candidato_id, estudo_id, data_inclusao, incluido_por_id)
SELECT CAST(v.id AS UUID), CAST(v.candidato AS UUID), CAST('d7300000-0000-4000-8000-000000002601' AS UUID), CAST(CURRENT_DATE - INTERVAL '5' DAY AS DATE), u.id
FROM (VALUES
    ('d7300000-0000-4000-8000-000000002621', 'd7300000-0000-4000-8000-000000002611'),
    ('d7300000-0000-4000-8000-000000002622', 'd7300000-0000-4000-8000-000000002612'),
    ('d7300000-0000-4000-8000-000000002623', 'd7300000-0000-4000-8000-000000002613')
) AS v(id, candidato)
JOIN usuarios u ON u.email = 'demo.coordenador@clinicalstudy.test'
WHERE EXISTS (SELECT 1 FROM candidatos c WHERE c.id = CAST(v.candidato AS UUID))
  AND NOT EXISTS (SELECT 1 FROM participacoes p WHERE p.candidato_id = CAST(v.candidato AS UUID));

-- Conta do CAND-001 (relacao um para um, indice uk_candidatos_usuario): so vincula se ainda nao houver conta nem outro vinculo
UPDATE candidatos
SET usuario_id = (SELECT u.id FROM usuarios u WHERE u.email = 'demo.solicitante@clinicalstudy.test')
WHERE id = CAST('d7300000-0000-4000-8000-000000002611' AS UUID)
  AND usuario_id IS NULL
  AND EXISTS (SELECT 1 FROM usuarios u WHERE u.email = 'demo.solicitante@clinicalstudy.test')
  AND NOT EXISTS (SELECT 1 FROM candidatos c
                  WHERE c.usuario_id = (SELECT u.id FROM usuarios u WHERE u.email = 'demo.solicitante@clinicalstudy.test'));

-- Visitas agendadas (uma instrucao por visita, com deslocamentos fixos em dias e horas)
INSERT INTO visitas_agendadas (id, participacao_id, visita_planejada_id, data_hora_agendada, situacao,
                               data_hora_realizada, motivo, observacao, versao,
                               criado_por_id, criado_em, alterado_por_id, alterado_em)
SELECT CAST('d7300000-0000-4000-8000-000000002681' AS UUID), CAST('d7300000-0000-4000-8000-000000002621' AS UUID), CAST('d7300000-0000-4000-8000-000000002631' AS UUID), CAST(CURRENT_DATE AS TIMESTAMP) - INTERVAL '5' DAY + INTERVAL '9' HOUR, 'REALIZADA',
       CAST(CURRENT_DATE AS TIMESTAMP) - INTERVAL '5' DAY + INTERVAL '9' HOUR + INTERVAL '10' MINUTE, NULL, NULL, 0, u.id, CURRENT_TIMESTAMP, u.id, CURRENT_TIMESTAMP
FROM usuarios u
WHERE u.email = 'demo.coordenador@clinicalstudy.test'
  AND EXISTS (SELECT 1 FROM participacoes p WHERE p.id = CAST('d7300000-0000-4000-8000-000000002621' AS UUID))
  AND NOT EXISTS (SELECT 1 FROM visitas_agendadas v WHERE v.participacao_id = CAST('d7300000-0000-4000-8000-000000002621' AS UUID) AND v.visita_planejada_id = CAST('d7300000-0000-4000-8000-000000002631' AS UUID));

INSERT INTO visitas_agendadas (id, participacao_id, visita_planejada_id, data_hora_agendada, situacao,
                               data_hora_realizada, motivo, observacao, versao,
                               criado_por_id, criado_em, alterado_por_id, alterado_em)
SELECT CAST('d7300000-0000-4000-8000-000000002682' AS UUID), CAST('d7300000-0000-4000-8000-000000002621' AS UUID), CAST('d7300000-0000-4000-8000-000000002632' AS UUID), CAST(CURRENT_DATE AS TIMESTAMP) + INTERVAL '5' DAY + INTERVAL '9' HOUR, 'AGENDADA',
       NULL, NULL, NULL, 0, u.id, CURRENT_TIMESTAMP, u.id, CURRENT_TIMESTAMP
FROM usuarios u
WHERE u.email = 'demo.coordenador@clinicalstudy.test'
  AND EXISTS (SELECT 1 FROM participacoes p WHERE p.id = CAST('d7300000-0000-4000-8000-000000002621' AS UUID))
  AND NOT EXISTS (SELECT 1 FROM visitas_agendadas v WHERE v.participacao_id = CAST('d7300000-0000-4000-8000-000000002621' AS UUID) AND v.visita_planejada_id = CAST('d7300000-0000-4000-8000-000000002632' AS UUID));

INSERT INTO visitas_agendadas (id, participacao_id, visita_planejada_id, data_hora_agendada, situacao,
                               data_hora_realizada, motivo, observacao, versao,
                               criado_por_id, criado_em, alterado_por_id, alterado_em)
SELECT CAST('d7300000-0000-4000-8000-000000002683' AS UUID), CAST('d7300000-0000-4000-8000-000000002621' AS UUID), CAST('d7300000-0000-4000-8000-000000002633' AS UUID), CAST(CURRENT_DATE AS TIMESTAMP) + INTERVAL '25' DAY + INTERVAL '9' HOUR, 'AGENDADA',
       NULL, NULL, NULL, 0, u.id, CURRENT_TIMESTAMP, u.id, CURRENT_TIMESTAMP
FROM usuarios u
WHERE u.email = 'demo.coordenador@clinicalstudy.test'
  AND EXISTS (SELECT 1 FROM participacoes p WHERE p.id = CAST('d7300000-0000-4000-8000-000000002621' AS UUID))
  AND NOT EXISTS (SELECT 1 FROM visitas_agendadas v WHERE v.participacao_id = CAST('d7300000-0000-4000-8000-000000002621' AS UUID) AND v.visita_planejada_id = CAST('d7300000-0000-4000-8000-000000002633' AS UUID));

INSERT INTO visitas_agendadas (id, participacao_id, visita_planejada_id, data_hora_agendada, situacao,
                               data_hora_realizada, motivo, observacao, versao,
                               criado_por_id, criado_em, alterado_por_id, alterado_em)
SELECT CAST('d7300000-0000-4000-8000-000000002684' AS UUID), CAST('d7300000-0000-4000-8000-000000002622' AS UUID), CAST('d7300000-0000-4000-8000-000000002631' AS UUID), CAST(CURRENT_DATE AS TIMESTAMP) - INTERVAL '5' DAY + INTERVAL '14' HOUR, 'AGENDADA',
       NULL, NULL, NULL, 0, u.id, CURRENT_TIMESTAMP, u.id, CURRENT_TIMESTAMP
FROM usuarios u
WHERE u.email = 'demo.coordenador@clinicalstudy.test'
  AND EXISTS (SELECT 1 FROM participacoes p WHERE p.id = CAST('d7300000-0000-4000-8000-000000002622' AS UUID))
  AND NOT EXISTS (SELECT 1 FROM visitas_agendadas v WHERE v.participacao_id = CAST('d7300000-0000-4000-8000-000000002622' AS UUID) AND v.visita_planejada_id = CAST('d7300000-0000-4000-8000-000000002631' AS UUID));

INSERT INTO visitas_agendadas (id, participacao_id, visita_planejada_id, data_hora_agendada, situacao,
                               data_hora_realizada, motivo, observacao, versao,
                               criado_por_id, criado_em, alterado_por_id, alterado_em)
SELECT CAST('d7300000-0000-4000-8000-000000002685' AS UUID), CAST('d7300000-0000-4000-8000-000000002622' AS UUID), CAST('d7300000-0000-4000-8000-000000002632' AS UUID), CAST(CURRENT_DATE AS TIMESTAMP) + INTERVAL '6' DAY + INTERVAL '10' HOUR, 'AGENDADA',
       NULL, NULL, NULL, 0, u.id, CURRENT_TIMESTAMP, u.id, CURRENT_TIMESTAMP
FROM usuarios u
WHERE u.email = 'demo.coordenador@clinicalstudy.test'
  AND EXISTS (SELECT 1 FROM participacoes p WHERE p.id = CAST('d7300000-0000-4000-8000-000000002622' AS UUID))
  AND NOT EXISTS (SELECT 1 FROM visitas_agendadas v WHERE v.participacao_id = CAST('d7300000-0000-4000-8000-000000002622' AS UUID) AND v.visita_planejada_id = CAST('d7300000-0000-4000-8000-000000002632' AS UUID));

INSERT INTO visitas_agendadas (id, participacao_id, visita_planejada_id, data_hora_agendada, situacao,
                               data_hora_realizada, motivo, observacao, versao,
                               criado_por_id, criado_em, alterado_por_id, alterado_em)
SELECT CAST('d7300000-0000-4000-8000-000000002686' AS UUID), CAST('d7300000-0000-4000-8000-000000002623' AS UUID), CAST('d7300000-0000-4000-8000-000000002632' AS UUID), CAST(CURRENT_DATE AS TIMESTAMP) + INTERVAL '4' DAY + INTERVAL '11' HOUR, 'AGENDADA',
       NULL, NULL, NULL, 0, u.id, CURRENT_TIMESTAMP, u.id, CURRENT_TIMESTAMP
FROM usuarios u
WHERE u.email = 'demo.coordenador@clinicalstudy.test'
  AND EXISTS (SELECT 1 FROM participacoes p WHERE p.id = CAST('d7300000-0000-4000-8000-000000002623' AS UUID))
  AND NOT EXISTS (SELECT 1 FROM visitas_agendadas v WHERE v.participacao_id = CAST('d7300000-0000-4000-8000-000000002623' AS UUID) AND v.visita_planejada_id = CAST('d7300000-0000-4000-8000-000000002632' AS UUID));

-- Pedidos de reagendamento PENDENTES do Retorno A de CAND-002 (com data preferida D+9) e de CAND-003 (sem data preferida)
INSERT INTO solicitacoes_participante (id, participacao_id, tipo, visita_agendada_id, motivo, data_preferida,
                                       situacao, resposta, respondido_por_id, criado_em, respondido_em, versao)
SELECT CAST('d7300000-0000-4000-8000-000000002691' AS UUID), CAST('d7300000-0000-4000-8000-000000002622' AS UUID), 'REAGENDAMENTO', CAST('d7300000-0000-4000-8000-000000002685' AS UUID), 'Consulta no mesmo horário', CAST(CURRENT_DATE + INTERVAL '9' DAY AS DATE),
       'PENDENTE', NULL, NULL, CURRENT_TIMESTAMP - INTERVAL '1' DAY, NULL, 0
WHERE EXISTS (SELECT 1 FROM visitas_agendadas v WHERE v.id = CAST('d7300000-0000-4000-8000-000000002685' AS UUID) AND v.situacao = 'AGENDADA')
  AND NOT EXISTS (SELECT 1 FROM solicitacoes_participante s WHERE s.id = CAST('d7300000-0000-4000-8000-000000002691' AS UUID))
  AND NOT EXISTS (SELECT 1 FROM solicitacoes_participante s WHERE s.visita_agendada_id = CAST('d7300000-0000-4000-8000-000000002685' AS UUID) AND s.situacao = 'PENDENTE');

INSERT INTO solicitacoes_participante (id, participacao_id, tipo, visita_agendada_id, motivo, data_preferida,
                                       situacao, resposta, respondido_por_id, criado_em, respondido_em, versao)
SELECT CAST('d7300000-0000-4000-8000-000000002692' AS UUID), CAST('d7300000-0000-4000-8000-000000002623' AS UUID), 'REAGENDAMENTO', CAST('d7300000-0000-4000-8000-000000002686' AS UUID), 'Viagem de trabalho na semana', NULL,
       'PENDENTE', NULL, NULL, CURRENT_TIMESTAMP - INTERVAL '2' DAY, NULL, 0
WHERE EXISTS (SELECT 1 FROM visitas_agendadas v WHERE v.id = CAST('d7300000-0000-4000-8000-000000002686' AS UUID) AND v.situacao = 'AGENDADA')
  AND NOT EXISTS (SELECT 1 FROM solicitacoes_participante s WHERE s.id = CAST('d7300000-0000-4000-8000-000000002692' AS UUID))
  AND NOT EXISTS (SELECT 1 FROM solicitacoes_participante s WHERE s.visita_agendada_id = CAST('d7300000-0000-4000-8000-000000002686' AS UUID) AND s.situacao = 'PENDENTE');
