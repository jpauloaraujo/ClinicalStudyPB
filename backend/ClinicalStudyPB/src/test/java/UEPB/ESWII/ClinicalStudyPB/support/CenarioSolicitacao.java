package UEPB.ESWII.ClinicalStudyPB.support;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Monta, por SQL e sem passar pelas entidades, o que os testes do RF19 precisam (T124; reaproveitado pela T127, T130
 * e T134): conta de participante, estudo, candidato vinculado, participação, visitas previstas e agendadas e
 * solicitações, com as datas relativas ao {@link Clock} da aplicação.
 *
 * <p>Para testes <b>sem</b> {@code @Transactional} (necessário para provar bloqueio e desfazimento de verdade): tudo o
 * que o cenário cria é guardado e removido por {@link #limpar()}, na ordem das chaves estrangeiras. Não depende dos
 * dados de demonstração. Cada conta tem um único candidato (a relação é um para um), então {@link #novaParticipacao}
 * cria uma conta nova quando não recebe uma.</p>
 */
public final class CenarioSolicitacao {

    private static final String COORDENADOR_EMAIL = "coordenador@clinicalstudy.test";
    private static final String PESQUISADOR_EMAIL = "pesquisador@clinicalstudy.test";
    private static final AtomicInteger SEQUENCIA = new AtomicInteger();

    /** Conta de participante criada pelo cenário. */
    public record Conta(UUID id, String email) {
    }

    /** Participação (e o candidato) de uma conta em um estudo. */
    public record Participacao(UUID id, UUID candidatoId, UUID estudoId, Conta conta) {
    }

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final UUID coordenadorId;
    private final UUID pesquisadorId;

    private final List<UUID> contas = new ArrayList<>();
    private final List<UUID> estudos = new ArrayList<>();
    private final List<UUID> candidatos = new ArrayList<>();
    private final List<UUID> participacoes = new ArrayList<>();

    public CenarioSolicitacao(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.coordenadorId = jdbc.queryForObject("SELECT id FROM usuarios WHERE email = ?", UUID.class,
                COORDENADOR_EMAIL);
        this.pesquisadorId = jdbc.queryForObject("SELECT id FROM usuarios WHERE email = ?", UUID.class,
                PESQUISADOR_EMAIL);
    }

    public UUID coordenadorId() {
        return coordenadorId;
    }

    public LocalDateTime agora() {
        return LocalDateTime.now(clock);
    }

    public Conta novaConta() {
        return novaConta("x");
    }

    /** Conta com a senha já codificada, para entrar de verdade pela API (T125). */
    public Conta novaConta(String senhaCodificada) {
        UUID id = UUID.randomUUID();
        String email = "t124." + id + "@clinicalstudy.test";
        jdbc.update("INSERT INTO usuarios (id, nome, email, senha, perfil, ativo) VALUES (CAST(? AS UUID), "
                + "'Participante T124 (Ficticia)', ?, ?, 'PARTICIPANTE', TRUE)", id.toString(), email,
                senhaCodificada);
        contas.add(id);
        return new Conta(id, email);
    }

    public UUID novoEstudo(String status) {
        UUID id = UUID.randomUUID();
        LocalDate hoje = LocalDate.now(clock);
        jdbc.update("INSERT INTO estudos (id, titulo, objetivo, responsavel_id, data_inicio, data_fim, "
                + "limite_participantes, status) VALUES (CAST(? AS UUID), ?, 'Cenario T124', CAST(? AS UUID), ?, ?, "
                + "20, ?)", id.toString(), "Cenario T124 " + id, pesquisadorId.toString(),
                Date.valueOf(hoje.minusDays(30)), Date.valueOf(hoje.plusDays(180)), status);
        estudos.add(id);
        return id;
    }

    public void mudarStatusDoEstudo(UUID estudoId, String status) {
        jdbc.update("UPDATE estudos SET status = ? WHERE id = CAST(? AS UUID)", status, estudoId.toString());
    }

    /** Participação ativa de uma conta nova no estudo. */
    public Participacao novaParticipacao(UUID estudoId) {
        return novaParticipacao(estudoId, novaConta(), "ATIVO");
    }

    public Participacao novaParticipacao(UUID estudoId, Conta conta, String situacao) {
        UUID candidatoId = UUID.randomUUID();
        UUID participacaoId = UUID.randomUUID();
        int n = SEQUENCIA.incrementAndGet();
        jdbc.update("INSERT INTO candidatos (id, estudo_id, codigo, nome_ficticio, data_nascimento, usuario_id, "
                + "situacao) VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, ?, DATE '1990-01-01', CAST(? AS UUID), "
                + "'INCLUIDO')", candidatoId.toString(), estudoId.toString(), "T124-" + n,
                "Pessoa T124 " + n + " " + candidatoId + " (Ficticia)", conta.id().toString());
        jdbc.update("INSERT INTO participacoes (id, candidato_id, estudo_id, data_inclusao, incluido_por_id, "
                + "situacao) VALUES (CAST(? AS UUID), CAST(? AS UUID), CAST(? AS UUID), ?, CAST(? AS UUID), ?)",
                participacaoId.toString(), candidatoId.toString(), estudoId.toString(),
                Date.valueOf(LocalDate.now(clock).minusDays(10)), coordenadorId.toString(), situacao);
        candidatos.add(candidatoId);
        participacoes.add(participacaoId);
        return new Participacao(participacaoId, candidatoId, estudoId, conta);
    }

    /** Visita agendada (e a visita prevista dela) daqui a {@code diasAFrente} dias, às 09:00. */
    public UUID novaVisita(Participacao participacao, int diasAFrente) {
        return novaVisita(participacao, LocalDateTime.of(LocalDate.now(clock).plusDays(diasAFrente), java.time.LocalTime.of(9, 0)),
                "AGENDADA");
    }

    public UUID novaVisita(Participacao participacao, LocalDateTime dataHora, String situacao) {
        int n = SEQUENCIA.incrementAndGet();
        UUID planejada = UUID.randomUUID();
        jdbc.update("INSERT INTO visitas_planejadas (id, estudo_id, nome, dia_previsto, tolerancia, ordem) "
                + "VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, ?, 3, ?)", planejada.toString(),
                participacao.estudoId().toString(), "Visita T124 " + n, 100000 + n, 1);
        UUID id = UUID.randomUUID();
        Timestamp agora = Timestamp.valueOf(agora());
        boolean realizada = "REALIZADA".equals(situacao);
        boolean cancelada = "CANCELADA".equals(situacao);
        jdbc.update("INSERT INTO visitas_agendadas (id, participacao_id, visita_planejada_id, data_hora_agendada, "
                + "situacao, data_hora_realizada, motivo, versao, criado_por_id, criado_em, alterado_por_id, "
                + "alterado_em) VALUES (CAST(? AS UUID), CAST(? AS UUID), CAST(? AS UUID), ?, ?, ?, ?, 0, "
                + "CAST(? AS UUID), ?, CAST(? AS UUID), ?)", id.toString(), participacao.id().toString(),
                planejada.toString(), Timestamp.valueOf(dataHora), situacao,
                realizada ? Timestamp.valueOf(dataHora) : null, cancelada ? "Cancelada no cenario" : null,
                coordenadorId.toString(), agora, coordenadorId.toString(), agora);
        return id;
    }

    /** Insere uma solicitação pendente por SQL. {@code visitaId} é nulo na retirada. */
    public UUID novaSolicitacao(Participacao participacao, String tipo, UUID visitaId, String situacao) {
        UUID id = UUID.randomUUID();
        boolean pendente = "PENDENTE".equals(situacao);
        Timestamp agora = Timestamp.valueOf(agora());
        jdbc.update("INSERT INTO solicitacoes_participante (id, participacao_id, tipo, visita_agendada_id, motivo, "
                + "situacao, resposta, respondido_em, criado_em, versao) VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, "
                + "CAST(? AS UUID), ?, ?, ?, ?, ?, 0)", id.toString(), participacao.id().toString(), tipo,
                visitaId == null ? null : visitaId.toString(), "Motivo do cenario T124", situacao,
                "RECUSADA".equals(situacao) ? "Sem horario" : null, pendente ? null : agora, agora);
        return id;
    }

    /** Fixa a data de criação, para as asserções de ordem não dependerem da velocidade da máquina. */
    public void definirCriacao(UUID solicitacaoId, LocalDateTime criadoEm) {
        jdbc.update("UPDATE solicitacoes_participante SET criado_em = ? WHERE id = CAST(? AS UUID)",
                Timestamp.valueOf(criadoEm), solicitacaoId.toString());
    }

    // ---------------------------------------------------------------------------------------------------------
    // Leituras para as asserções
    // ---------------------------------------------------------------------------------------------------------

    public int contarSolicitacoesDaVisita(UUID visitaId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM solicitacoes_participante "
                + "WHERE visita_agendada_id = CAST(? AS UUID)", Integer.class, visitaId.toString());
    }

    public int contarSolicitacoesDaParticipacao(UUID participacaoId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM solicitacoes_participante "
                + "WHERE participacao_id = CAST(? AS UUID)", Integer.class, participacaoId.toString());
    }

    /** A linha da visita como está no banco (para provar que não mudou). */
    public java.util.Map<String, Object> linhaDaVisita(UUID visitaId) {
        return jdbc.queryForMap("SELECT * FROM visitas_agendadas WHERE id = CAST(? AS UUID)", visitaId.toString());
    }

    /** Remove tudo o que o cenário criou, na ordem das chaves estrangeiras. */
    public void limpar() {
        for (UUID participacao : participacoes) {
            String p = participacao.toString();
            jdbc.update("DELETE FROM solicitacoes_participante WHERE participacao_id = CAST(? AS UUID)", p);
            jdbc.update("DELETE FROM retiradas_participacao WHERE participacao_id = CAST(? AS UUID)", p);
            jdbc.update("DELETE FROM visitas_agendadas WHERE participacao_id = CAST(? AS UUID)", p);
            jdbc.update("DELETE FROM participacoes WHERE id = CAST(? AS UUID)", p);
        }
        for (UUID candidato : candidatos) {
            jdbc.update("DELETE FROM candidatos WHERE id = CAST(? AS UUID)", candidato.toString());
        }
        for (UUID estudo : estudos) {
            jdbc.update("DELETE FROM visitas_planejadas WHERE estudo_id = CAST(? AS UUID)", estudo.toString());
            jdbc.update("DELETE FROM estudos WHERE id = CAST(? AS UUID)", estudo.toString());
        }
        for (UUID conta : contas) {
            jdbc.update("DELETE FROM usuarios WHERE id = CAST(? AS UUID)", conta.toString());
        }
        participacoes.clear();
        candidatos.clear();
        estudos.clear();
        contas.clear();
    }
}
