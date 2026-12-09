-- T151 (Sprint 4, PBI-30): data de cadastro do candidato, usada pelo filtro de período do relatório (RF22, ajuste 10).
-- A coluna é opcional: candidato antigo sem nenhuma data conhecida fica com ela nula e entra só no relatório sem
-- período. Nenhum dado é apagado. SQL portável (H2 e PostgreSQL): três atualizações simples, sem LEAST nem LATERAL.

ALTER TABLE candidatos
    ADD COLUMN IF NOT EXISTS criado_em TIMESTAMP;

-- O candidato só pode ter sido cadastrado antes de tudo o que aconteceu com ele: o preenchimento usa a MENOR data
-- entre a avaliação mais antiga, o consentimento e a inclusão (a inclusão é uma data, vira meia-noite).
UPDATE candidatos
SET criado_em = (SELECT MIN(a.data_avaliacao) FROM avaliacoes_elegibilidade a WHERE a.candidato_id = candidatos.id)
WHERE criado_em IS NULL;

UPDATE candidatos
SET criado_em = (SELECT cs.data_hora FROM consentimentos cs WHERE cs.candidato_id = candidatos.id)
WHERE (criado_em IS NULL
       OR criado_em > (SELECT cs.data_hora FROM consentimentos cs WHERE cs.candidato_id = candidatos.id))
  AND EXISTS (SELECT 1 FROM consentimentos cs WHERE cs.candidato_id = candidatos.id);

UPDATE candidatos
SET criado_em = (SELECT CAST(p.data_inclusao AS TIMESTAMP) FROM participacoes p WHERE p.candidato_id = candidatos.id)
WHERE (criado_em IS NULL
       OR criado_em > (SELECT CAST(p.data_inclusao AS TIMESTAMP) FROM participacoes p WHERE p.candidato_id = candidatos.id))
  AND EXISTS (SELECT 1 FROM participacoes p WHERE p.candidato_id = candidatos.id);
