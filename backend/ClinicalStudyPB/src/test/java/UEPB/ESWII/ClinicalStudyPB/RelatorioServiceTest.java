package UEPB.ESWII.ClinicalStudyPB;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import UEPB.ESWII.ClinicalStudyPB.controller.dto.PainelEstudoResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RelatorioEstudoResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RelatorioEstudoResponse.CriterioDeInelegibilidade;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RelatorioEstudoResponse.SituacoesDePedido;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RelatorioEstudoResponse.TotaisDeVisitas;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RelatorioEstudoResponse.VisitaDoRelatorio;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.SolicitanteRetirada;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.StatusEstudo;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.TipoCriterio;
import UEPB.ESWII.ClinicalStudyPB.service.PainelService;
import UEPB.ESWII.ClinicalStudyPB.service.RecursoNaoEncontradoException;
import UEPB.ESWII.ClinicalStudyPB.service.RelatorioService;
import UEPB.ESWII.ClinicalStudyPB.service.ValidacaoRegraException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;

/**
 * T151 (RF22): consultas do relatório. Cada cenário é montado por SQL com valores conhecidos e o "agora" é passado
 * explicitamente ao serviço. As definições conferidas são as de {@code docs/sprint4/conteudo-do-relatorio.md} (T150);
 * sem período, os números são comparados com os do {@link PainelService}.
 */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@Transactional
class RelatorioServiceTest {

    /** Instante fixo dos cenários: uma segunda-feira às 10:00 no fuso do centro. */
    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 11, 30, 10, 0);
    private static final LocalDate HOJE = AGORA.toLocalDate();
    private static final AtomicInteger SEQUENCIA = new AtomicInteger();

    @Autowired
    private RelatorioService service;
    @Autowired
    private PainelService painel;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private UUID pesquisadorId;
    private UUID coordenadorId;

    @BeforeEach
    void preparar() {
        pesquisadorId = jdbc.queryForObject("SELECT id FROM usuarios WHERE email = ?", UUID.class,
                "pesquisador@clinicalstudy.test");
        coordenadorId = jdbc.queryForObject("SELECT id FROM usuarios WHERE email = ?", UUID.class,
                "coordenador@clinicalstudy.test");
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Montagem por SQL
    // ---------------------------------------------------------------------------------------------------------------

    private UUID estudo(int limite) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO estudos (id, titulo, objetivo, responsavel_id, data_inicio, data_fim, "
                + "limite_participantes, status) VALUES (CAST(? AS UUID), ?, 'Cenario T151', CAST(? AS UUID), ?, ?, ?, "
                + "'EXECUCAO')", id.toString(), "Cenario T151 " + id, pesquisadorId.toString(),
                Date.valueOf(HOJE.minusDays(60)), Date.valueOf(HOJE.plusDays(180)), limite);
        return id;
    }

    private UUID prevista(UUID estudoId, int diaPrevisto, String nome) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO visitas_planejadas (id, estudo_id, nome, dia_previsto, tolerancia, ordem) "
                + "VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, ?, 3, ?)", id.toString(), estudoId.toString(), nome,
                diaPrevisto, diaPrevisto + 1);
        return id;
    }

    private UUID criterio(UUID estudoId, String tipo, String titulo) {
        UUID id = UUID.randomUUID();
        boolean inclusao = "INCLUSAO".equals(tipo);
        jdbc.update("INSERT INTO criterios (id, estudo_id, tipo, titulo, descricao, peso, determinante) "
                + "VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, ?, 'Criterio do cenario T151', ?, ?)", id.toString(),
                estudoId.toString(), tipo, titulo, inclusao ? 1.0 : null, inclusao ? Boolean.TRUE : null);
        return id;
    }

    /** Candidato com a data de cadastro informada (nula = candidato antigo, sem data). Devolve o id. */
    private UUID candidato(UUID estudoId, String situacao, LocalDateTime criadoEm) {
        UUID id = UUID.randomUUID();
        int n = SEQUENCIA.incrementAndGet();
        jdbc.update("INSERT INTO candidatos (id, estudo_id, codigo, nome_ficticio, data_nascimento, situacao, criado_em) "
                + "VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, ?, DATE '1990-01-01', ?, ?)", id.toString(),
                estudoId.toString(), "T151-" + n, "Pessoa Segredo " + n + " (Ficticia)", situacao,
                criadoEm == null ? null : Timestamp.valueOf(criadoEm));
        return id;
    }

    private UUID avaliacao(UUID candidatoId, boolean vigente, String resultado) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO avaliacoes_elegibilidade (id, candidato_id, data_avaliacao, avaliador_id, resultado, "
                + "pontuacao, vigente) VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, CAST(? AS UUID), ?, 0, ?)",
                id.toString(), candidatoId.toString(), Timestamp.valueOf(AGORA.minusDays(vigente ? 4 : 8)),
                coordenadorId.toString(), resultado, vigente);
        return id;
    }

    private void resposta(UUID avaliacaoId, UUID criterioId, boolean aplica) {
        jdbc.update("INSERT INTO respostas_avaliacao (id, avaliacao_id, criterio_id, aplica, observacao) "
                + "VALUES (CAST(? AS UUID), CAST(? AS UUID), CAST(? AS UUID), ?, NULL)", UUID.randomUUID().toString(),
                avaliacaoId.toString(), criterioId.toString(), aplica);
    }

    /** Candidato incluído (cadastrado em {@code criadoEm}) e a participação dele, incluída em {@code inclusao}. */
    private UUID participacao(UUID estudoId, String situacao, LocalDate inclusao, LocalDateTime criadoEm) {
        UUID candidatoId = candidato(estudoId, "INCLUIDO", criadoEm);
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO participacoes (id, candidato_id, estudo_id, data_inclusao, incluido_por_id, situacao) "
                + "VALUES (CAST(? AS UUID), CAST(? AS UUID), CAST(? AS UUID), ?, CAST(? AS UUID), ?)", id.toString(),
                candidatoId.toString(), estudoId.toString(), Date.valueOf(inclusao), coordenadorId.toString(),
                situacao);
        return id;
    }

    private String codigoDaParticipacao(UUID participacaoId) {
        return jdbc.queryForObject("SELECT c.codigo FROM candidatos c JOIN participacoes p ON p.candidato_id = c.id "
                + "WHERE p.id = CAST(? AS UUID)", String.class, participacaoId.toString());
    }

    private UUID agendada(UUID participacaoId, UUID previstaId, LocalDateTime dataHora, String situacao) {
        UUID id = UUID.randomUUID();
        Timestamp criacao = Timestamp.valueOf(AGORA.minusDays(15));
        jdbc.update("INSERT INTO visitas_agendadas (id, participacao_id, visita_planejada_id, data_hora_agendada, "
                + "situacao, data_hora_realizada, motivo, presenca_confirmada_em, versao, criado_por_id, criado_em, "
                + "alterado_por_id, alterado_em) VALUES (CAST(? AS UUID), CAST(? AS UUID), CAST(? AS UUID), ?, ?, ?, ?, "
                + "NULL, 0, CAST(? AS UUID), ?, CAST(? AS UUID), ?)", id.toString(), participacaoId.toString(),
                previstaId.toString(), Timestamp.valueOf(dataHora), situacao,
                "REALIZADA".equals(situacao) ? Timestamp.valueOf(dataHora) : null,
                "CANCELADA".equals(situacao) ? "Cancelada no cenario T151" : null, coordenadorId.toString(), criacao,
                coordenadorId.toString(), criacao);
        return id;
    }

    private void solicitacao(UUID participacaoId, String tipo, UUID visitaId, String situacao) {
        solicitacao(participacaoId, tipo, visitaId, situacao, AGORA.minusDays(1));
    }

    private void solicitacao(UUID participacaoId, String tipo, UUID visitaId, String situacao, LocalDateTime criadoEm) {
        boolean pendente = "PENDENTE".equals(situacao);
        Timestamp criacao = Timestamp.valueOf(criadoEm);
        jdbc.update("INSERT INTO solicitacoes_participante (id, participacao_id, tipo, visita_agendada_id, motivo, "
                + "situacao, resposta, respondido_em, criado_em, versao) VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, "
                + "CAST(? AS UUID), ?, ?, ?, ?, ?, 0)", UUID.randomUUID().toString(), participacaoId.toString(), tipo,
                visitaId == null ? null : visitaId.toString(), "Motivo do cenario T151", situacao,
                "RECUSADA".equals(situacao) ? "Sem horario" : null, pendente ? null : criacao, criacao);
    }

    private void retirada(UUID participacaoId, LocalDate data, String motivo, String solicitante) {
        jdbc.update("INSERT INTO retiradas_participacao (id, participacao_id, data_retirada, motivo, solicitante, "
                + "registrado_por_id, registrado_em) VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, ?, ?, CAST(? AS UUID), ?)",
                UUID.randomUUID().toString(), participacaoId.toString(), Date.valueOf(data), motivo, solicitante,
                coordenadorId.toString(), Timestamp.valueOf(AGORA.minusDays(1)));
    }

    private static LocalDateTime em(int dias, int hora, int minuto) {
        return LocalDateTime.of(HOJE.plusDays(dias), LocalTime.of(hora, minuto));
    }

    /** Meio-dia do dia {@code hoje + dias}: longe das bordas de meia-noite. */
    private static LocalDateTime meioDia(int dias) {
        return HOJE.plusDays(dias).atTime(12, 0);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Cenário completo
    // ---------------------------------------------------------------------------------------------------------------

    private record Cenario(UUID estudoId, UUID p1, UUID p2, UUID p3, UUID p4, UUID p5, UUID idade, UUID gestante) {
    }

    /**
     * Três visitas previstas (Triagem, Retorno A e Retorno B), cinco participações e seis candidatos fora da inclusão.
     *
     * <pre>
     * P1 ATIVO    incl. D-20, cadastrado D-21 · triagem REALIZADA D-10 · A AGENDADA D+3 · B AGENDADA D+20
     * P2 ATIVO    incl. D-20, cadastrado D-21 · triagem AGENDADA D-2 (atrasada) · A AGENDADA D+5 · B não agendada
     * P3 ATIVO    incl. D-10, cadastrado D-11 · triagem AUSENTE D-5 · A e B não agendadas
     * P4 RETIRADO incl. D-20, cadastrado D-21 · triagem REALIZADA D-15 · A CANCELADA · B AGENDADA D-1 · retirada D-3
     * P5 RETIRADO incl. D-20, cadastrado D-21 · sem visitas · retirada D-12 (PESQUISADOR)
     * c1 CADASTRADO D-40 · c2 NAO_ELEGIVEL D-30 · c3 NAO_ELEGIVEL D-5 · c4 ELEGIVEL D-25 · c5 CONSENTIDO D-22
     * c6 NAO_ELEGIVEL sem data de cadastro
     * </pre>
     *
     * c2 reprova em "Idade" e "Gestante"; c3 reprova em "Idade" (e tem uma avaliação antiga, não vigente, que reprovava
     * em "Gestante"); c6 reprova em "Idade".
     */
    private Cenario cenarioCompleto() {
        UUID estudoId = estudo(10);
        UUID triagem = prevista(estudoId, 0, "Triagem");
        UUID retornoA = prevista(estudoId, 10, "Retorno A");
        UUID retornoB = prevista(estudoId, 30, "Retorno B");
        UUID idade = criterio(estudoId, "INCLUSAO", "Idade");
        UUID gestante = criterio(estudoId, "EXCLUSAO", "Gestante");

        candidato(estudoId, "CADASTRADO", meioDia(-40));
        UUID c2 = candidato(estudoId, "NAO_ELEGIVEL", meioDia(-30));
        UUID c3 = candidato(estudoId, "NAO_ELEGIVEL", meioDia(-5));
        candidato(estudoId, "ELEGIVEL", meioDia(-25));
        candidato(estudoId, "CONSENTIDO", meioDia(-22));
        UUID c6 = candidato(estudoId, "NAO_ELEGIVEL", null);
        UUID a2 = avaliacao(c2, true, "REPROVADO");
        resposta(a2, idade, false);
        resposta(a2, gestante, true);
        UUID a3 = avaliacao(c3, true, "REPROVADO");
        resposta(a3, idade, false);
        resposta(a3, gestante, false);
        UUID a3Antiga = avaliacao(c3, false, "REPROVADO");
        resposta(a3Antiga, idade, true);
        resposta(a3Antiga, gestante, true);
        UUID a6 = avaliacao(c6, true, "REPROVADO");
        resposta(a6, idade, false);
        resposta(a6, gestante, false);

        UUID p1 = participacao(estudoId, "ATIVO", HOJE.minusDays(20), meioDia(-21));
        agendada(p1, triagem, em(-10, 9, 0), "REALIZADA");
        UUID p1RetornoA = agendada(p1, retornoA, em(3, 9, 0), "AGENDADA");
        agendada(p1, retornoB, em(20, 9, 0), "AGENDADA");

        UUID p2 = participacao(estudoId, "ATIVO", HOJE.minusDays(20), meioDia(-21));
        agendada(p2, triagem, em(-2, 14, 0), "AGENDADA");
        UUID p2RetornoA = agendada(p2, retornoA, em(5, 10, 0), "AGENDADA");

        UUID p3 = participacao(estudoId, "ATIVO", HOJE.minusDays(10), meioDia(-11));
        agendada(p3, triagem, em(-5, 9, 0), "AUSENTE");

        UUID p4 = participacao(estudoId, "RETIRADO", HOJE.minusDays(20), meioDia(-21));
        agendada(p4, triagem, em(-15, 9, 0), "REALIZADA");
        agendada(p4, retornoA, em(2, 9, 0), "CANCELADA");
        agendada(p4, retornoB, em(-1, 9, 0), "AGENDADA");
        retirada(p4, HOJE.minusDays(3), "Mudança de cidade", "PARTICIPANTE");

        UUID p5 = participacao(estudoId, "RETIRADO", HOJE.minusDays(20), meioDia(-21));
        retirada(p5, HOJE.minusDays(12), "Evento adverso", "PESQUISADOR");

        solicitacao(p2, "REAGENDAMENTO", p2RetornoA, "PENDENTE");
        solicitacao(p1, "REAGENDAMENTO", p1RetornoA, "RECUSADA");
        solicitacao(p3, "RETIRADA", null, "PENDENTE");
        solicitacao(p4, "RETIRADA", null, "ATENDIDA");
        return new Cenario(estudoId, p1, p2, p3, p4, p5, idade, gestante);
    }

    private RelatorioEstudoResponse gerar(UUID estudoId, LocalDate de, LocalDate ate) {
        return service.gerar(estudoId, de, ate, coordenadorId, AGORA);
    }

    private static List<String> nomes(List<VisitaDoRelatorio> visitas) {
        return visitas.stream().map(VisitaDoRelatorio::nome).toList();
    }

    private static VisitaDoRelatorio linha(List<VisitaDoRelatorio> visitas, String nome) {
        return visitas.stream().filter(v -> v.nome().equals(nome)).findFirst().orElseThrow();
    }

    private static TotaisDeVisitas totais(long realizadas, long ausentes, long canceladas, long pendentes,
            long atrasadas, long naoAgendadas) {
        return new TotaisDeVisitas(realizadas, ausentes, canceladas, pendentes, atrasadas, naoAgendadas);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Sem período
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T151 RQ-11: o cabeçalho traz estudo, estado, responsável, datas, quem gerou, quando e o aviso")
    void cabecalho() {
        Cenario c = cenarioCompleto();

        RelatorioEstudoResponse relatorio = gerar(c.estudoId(), null, null);

        var cabecalho = relatorio.cabecalho();
        assertThat(cabecalho.estudoId()).isEqualTo(c.estudoId());
        assertThat(cabecalho.titulo()).startsWith("Cenario T151");
        assertThat(cabecalho.status()).isEqualTo(StatusEstudo.EXECUCAO);
        assertThat(cabecalho.responsavel()).isEqualTo(jdbc.queryForObject(
                "SELECT nome FROM usuarios WHERE id = CAST(? AS UUID)", String.class, pesquisadorId.toString()));
        assertThat(cabecalho.dataInicio()).isEqualTo(HOJE.minusDays(60));
        assertThat(cabecalho.dataFim()).isEqualTo(HOJE.plusDays(180));
        assertThat(cabecalho.periodoDe()).isNull();
        assertThat(cabecalho.periodoAte()).isNull();
        assertThat(cabecalho.geradoPor()).isEqualTo(jdbc.queryForObject(
                "SELECT nome FROM usuarios WHERE id = CAST(? AS UUID)", String.class, coordenadorId.toString()));
        assertThat(cabecalho.geradoEm().toLocalDateTime()).isEqualTo(AGORA);
        assertThat(cabecalho.aviso()).isEqualTo("Dados fictícios, gerados para fins acadêmicos.");
    }

    @Test
    @DisplayName("T151 RQ-04/05: sem período, o funil usa a fórmula por situação do painel (candidato sem data entra)")
    void funilSemPeriodoEIgualAoDoPainel() {
        Cenario c = cenarioCompleto();

        var recrutamento = gerar(c.estudoId(), null, null).recrutamento();

        // 11 candidatos: 1 CADASTRADO, 3 NAO_ELEGIVEL (um sem data), 1 ELEGIVEL, 1 CONSENTIDO e 5 INCLUIDO
        assertThat(recrutamento.cadastrados()).isEqualTo(11);
        assertThat(recrutamento.avaliados()).isEqualTo(1 + 3 + 1 + 5);
        assertThat(recrutamento.elegiveis()).isEqualTo(1 + 1 + 5);
        assertThat(recrutamento.comConsentimento()).isEqualTo(1 + 5);
        assertThat(recrutamento.incluidos()).isEqualTo(5);

        PainelEstudoResponse doPainel = painel.doEstudo(c.estudoId(), AGORA);
        assertThat(recrutamento.cadastrados()).isEqualTo(doPainel.candidatos().total());
        assertThat(recrutamento.incluidos()).isEqualTo(doPainel.candidatos().incluido());
        assertThat(recrutamento.avaliados()).isEqualTo(doPainel.candidatos().elegivel()
                + doPainel.candidatos().naoElegivel() + doPainel.candidatos().consentido()
                + doPainel.candidatos().incluido());
    }

    @Test
    @DisplayName("T151 RQ-07: só a avaliação vigente REPROVADO conta, cada critério que falhou conta uma vez, por quantidade")
    void criteriosDeInelegibilidade() {
        Cenario c = cenarioCompleto();

        var criterios = gerar(c.estudoId(), null, null).recrutamento().criteriosDeInelegibilidade();

        // Idade reprova c2, c3 e c6 (a avaliação antiga de c3, não vigente, é ignorada); Gestante só c2
        assertThat(criterios).containsExactly(
                new CriterioDeInelegibilidade(c.idade(), "Idade", TipoCriterio.INCLUSAO, 3),
                new CriterioDeInelegibilidade(c.gestante(), "Gestante", TipoCriterio.EXCLUSAO, 1));
    }

    @Test
    @DisplayName("T151 RQ-04/06: visitas por visita prevista, na ordem, e totais iguais aos do painel sem período")
    void visitasPorVisitaPrevistaETotaisDoPainel() {
        Cenario c = cenarioCompleto();

        var acompanhamento = gerar(c.estudoId(), null, null).acompanhamento();

        assertThat(nomes(acompanhamento.visitas())).containsExactly("Triagem", "Retorno A", "Retorno B");
        assertThat(acompanhamento.visitas()).extracting(VisitaDoRelatorio::ordem).containsExactly(1, 11, 31);
        assertThat(linha(acompanhamento.visitas(), "Triagem")).extracting(VisitaDoRelatorio::realizadas,
                VisitaDoRelatorio::ausentes, VisitaDoRelatorio::canceladas, VisitaDoRelatorio::pendentes,
                VisitaDoRelatorio::atrasadas, VisitaDoRelatorio::naoAgendadas).containsExactly(2L, 1L, 0L, 0L, 1L, 0L);
        assertThat(linha(acompanhamento.visitas(), "Retorno A")).extracting(VisitaDoRelatorio::realizadas,
                VisitaDoRelatorio::ausentes, VisitaDoRelatorio::canceladas, VisitaDoRelatorio::pendentes,
                VisitaDoRelatorio::atrasadas, VisitaDoRelatorio::naoAgendadas).containsExactly(0L, 0L, 1L, 2L, 0L, 1L);
        // Retorno B: a visita do retirado P4 (AGENDADA no passado) não é atrasada nem pendente
        assertThat(linha(acompanhamento.visitas(), "Retorno B")).extracting(VisitaDoRelatorio::realizadas,
                VisitaDoRelatorio::ausentes, VisitaDoRelatorio::canceladas, VisitaDoRelatorio::pendentes,
                VisitaDoRelatorio::atrasadas, VisitaDoRelatorio::naoAgendadas).containsExactly(0L, 0L, 0L, 1L, 0L, 2L);
        assertThat(acompanhamento.totais()).isEqualTo(totais(2, 1, 1, 3, 1, 3));

        var visitasDoPainel = painel.doEstudo(c.estudoId(), AGORA).visitas();
        assertThat(acompanhamento.totais()).isEqualTo(totais(visitasDoPainel.realizadas(), visitasDoPainel.ausentes(),
                visitasDoPainel.canceladas(), visitasDoPainel.pendentes(), visitasDoPainel.atrasadas(),
                visitasDoPainel.naoAgendadas()));
        // e a soma das linhas é o total
        assertThat(acompanhamento.visitas().stream().mapToLong(VisitaDoRelatorio::pendentes).sum())
                .isEqualTo(acompanhamento.totais().pendentes());
        assertThat(acompanhamento.visitas().stream().mapToLong(VisitaDoRelatorio::naoAgendadas).sum())
                .isEqualTo(acompanhamento.totais().naoAgendadas());
        assertThat(acompanhamento.visitas().stream().mapToLong(VisitaDoRelatorio::atrasadas).sum())
                .isEqualTo(acompanhamento.totais().atrasadas());
    }

    @Test
    @DisplayName("T151 RQ-09: taxa = round(100 × realizadas ÷ (realizadas + ausentes)); canceladas não contam")
    void taxaDeComparecimento() {
        Cenario c = cenarioCompleto();

        assertThat(gerar(c.estudoId(), null, null).acompanhamento().taxaComparecimento())
                .isEqualTo(67); // 2 ÷ 3 = 66,67 → 67
    }

    @Test
    @DisplayName("T151 RQ-08: retiradas por data, só com o código do participante, motivo e solicitante")
    void retiradas() {
        Cenario c = cenarioCompleto();

        var retiradas = gerar(c.estudoId(), null, null).acompanhamento().retiradas();

        assertThat(retiradas).hasSize(2);
        assertThat(retiradas.get(0).participanteCodigo()).isEqualTo(codigoDaParticipacao(c.p5()));
        assertThat(retiradas.get(0).dataRetirada()).isEqualTo(HOJE.minusDays(12));
        assertThat(retiradas.get(0).motivo()).isEqualTo("Evento adverso");
        assertThat(retiradas.get(0).solicitante()).isEqualTo(SolicitanteRetirada.PESQUISADOR);
        assertThat(retiradas.get(1).participanteCodigo()).isEqualTo(codigoDaParticipacao(c.p4()));
        assertThat(retiradas.get(1).dataRetirada()).isEqualTo(HOJE.minusDays(3));
        assertThat(retiradas.get(1).solicitante()).isEqualTo(SolicitanteRetirada.PARTICIPANTE);
    }

    @Test
    @DisplayName("T151 RQ-04: pedidos por tipo e situação; as pendentes são as do painel")
    void pedidos() {
        Cenario c = cenarioCompleto();

        var pedidos = gerar(c.estudoId(), null, null).acompanhamento().pedidos();

        assertThat(pedidos.reagendamento()).isEqualTo(new SituacoesDePedido(1, 0, 1));
        assertThat(pedidos.retirada()).isEqualTo(new SituacoesDePedido(1, 1, 0));
        var doPainel = painel.doEstudo(c.estudoId(), AGORA).pedidos();
        assertThat(pedidos.reagendamento().pendentes()).isEqualTo(doPainel.reagendamentoPendentes());
        assertThat(pedidos.retirada().pendentes()).isEqualTo(doPainel.retiradaPendentes());
    }

    @Test
    @DisplayName("T150 RQ-07: o relatório nunca traz o nome do participante, só o código")
    void semNomeDeParticipante() throws Exception {
        Cenario c = cenarioCompleto();

        String json = new ObjectMapper().registerModule(new JavaTimeModule())
                .writeValueAsString(gerar(c.estudoId(), null, null));

        assertThat(json).doesNotContain("Pessoa Segredo").contains(codigoDaParticipacao(c.p4()));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Com período
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T151 RQ-04/05: período [D-30, D-20] filtra o funil pela data de cadastro e os incluídos pela inclusão")
    void periodoDoFunil() {
        Cenario c = cenarioCompleto();

        var relatorio = gerar(c.estudoId(), HOJE.minusDays(30), HOJE.minusDays(20));

        assertThat(relatorio.cabecalho().periodoDe()).isEqualTo(HOJE.minusDays(30));
        assertThat(relatorio.cabecalho().periodoAte()).isEqualTo(HOJE.minusDays(20));
        var r = relatorio.recrutamento();
        // cadastrados no período: c2 (D-30), c4 (D-25), c5 (D-22) e P1, P2, P4, P5 (D-21); ficam de fora c1 (D-40),
        // c3 (D-5), P3 (D-11) e c6 (sem data de cadastro)
        assertThat(r.cadastrados()).isEqualTo(7);
        assertThat(r.avaliados()).isEqualTo(1 + 1 + 1 + 4);
        assertThat(r.elegiveis()).isEqualTo(1 + 1 + 4);
        assertThat(r.comConsentimento()).isEqualTo(1 + 4);
        // incluídos pela data de inclusão: P1, P2, P4 e P5 (D-20); P3 foi incluído em D-10
        assertThat(r.incluidos()).isEqualTo(4);
        // só c2 conta nos critérios; empate de quantidade, ordem alfabética
        assertThat(r.criteriosDeInelegibilidade()).extracting(CriterioDeInelegibilidade::titulo,
                CriterioDeInelegibilidade::quantidade).containsExactly(tuple("Gestante", 1L), tuple("Idade", 1L));
    }

    @Test
    @DisplayName("T151 RQ-04: período [D-5, D+10] filtra visitas pela data agendada e não agendadas pela data sugerida")
    void periodoDasVisitas() {
        Cenario c = cenarioCompleto();

        var acompanhamento = gerar(c.estudoId(), HOJE.minusDays(5), HOJE.plusDays(10)).acompanhamento();

        // Triagem: P3 AUSENTE (D-5 09:00, borda inclusiva) e P2 atrasada (D-2)
        assertThat(linha(acompanhamento.visitas(), "Triagem")).extracting(VisitaDoRelatorio::realizadas,
                VisitaDoRelatorio::ausentes, VisitaDoRelatorio::pendentes, VisitaDoRelatorio::atrasadas,
                VisitaDoRelatorio::naoAgendadas).containsExactly(0L, 1L, 0L, 1L, 0L);
        // Retorno A: P1 (D+3) e P2 (D+5) pendentes, P4 CANCELADA (D+2); P3 sugerida em D (incl. D-10 + dia 10)
        assertThat(linha(acompanhamento.visitas(), "Retorno A")).extracting(VisitaDoRelatorio::canceladas,
                VisitaDoRelatorio::pendentes, VisitaDoRelatorio::naoAgendadas).containsExactly(1L, 2L, 1L);
        // Retorno B: a de P1 está em D+20 (fora); P2 sugerida em D+10 (borda inclusiva); P3 em D+20 (fora)
        assertThat(linha(acompanhamento.visitas(), "Retorno B")).extracting(VisitaDoRelatorio::pendentes,
                VisitaDoRelatorio::naoAgendadas).containsExactly(0L, 1L);
        assertThat(acompanhamento.totais()).isEqualTo(totais(0, 1, 1, 2, 1, 2));
        // taxa 0 ÷ (0 + 1) = 0, e não nula
        assertThat(acompanhamento.taxaComparecimento()).isEqualTo(0);
        // retiradas: só P4 (D-3); P5 foi em D-12
        assertThat(acompanhamento.retiradas()).hasSize(1);
        // pedidos criados em D-1: os quatro
        assertThat(acompanhamento.pedidos().reagendamento()).isEqualTo(new SituacoesDePedido(1, 0, 1));
        assertThat(acompanhamento.pedidos().retirada()).isEqualTo(new SituacoesDePedido(1, 1, 0));
    }

    @Test
    @DisplayName("T151 RQ-04: período [D-5, D+10] no recrutamento: só c3 (cadastrado em D-5), nenhuma inclusão")
    void periodoDoFunilRecente() {
        Cenario c = cenarioCompleto();

        var r = gerar(c.estudoId(), HOJE.minusDays(5), HOJE.plusDays(10)).recrutamento();

        assertThat(r.cadastrados()).isEqualTo(1);
        assertThat(r.avaliados()).isEqualTo(1);
        assertThat(r.elegiveis()).isZero();
        assertThat(r.comConsentimento()).isZero();
        assertThat(r.incluidos()).isZero();
        assertThat(r.criteriosDeInelegibilidade()).extracting(CriterioDeInelegibilidade::titulo,
                CriterioDeInelegibilidade::quantidade).containsExactly(tuple("Idade", 1L));
    }

    @Test
    @DisplayName("T151 RQ-04: com período, o funil pode não ser decrescente (incluídos pela data de inclusão)")
    void funilComPeriodoPodeNaoSerDecrescente() {
        UUID estudoId = estudo(5);
        // candidato cadastrado ANTES do período e incluído DENTRO dele
        participacao(estudoId, "ATIVO", HOJE.minusDays(2), meioDia(-40));

        var r = gerar(estudoId, HOJE.minusDays(5), HOJE).recrutamento();

        assertThat(r.cadastrados()).isZero();
        assertThat(r.incluidos()).isEqualTo(1);
        assertThat(r.incluidos()).isGreaterThan(r.comConsentimento());
    }

    @Test
    @DisplayName("T151 RQ-04: o ate inclui o dia inteiro e um só limite vale como limite aberto do outro lado")
    void apenasUmLimiteEOateInclusivo() {
        Cenario c = cenarioCompleto();

        // até D-30: c2 foi cadastrado em D-30 às 12:00 e entra (dia inteiro); c1 (D-40) também; c6 (sem data) não
        assertThat(gerar(c.estudoId(), null, HOJE.minusDays(30)).recrutamento().cadastrados()).isEqualTo(2);
        // a partir de D-5: só c3 (D-5)
        assertThat(gerar(c.estudoId(), HOJE.minusDays(5), null).recrutamento().cadastrados()).isEqualTo(1);
        // do dia D-30 ao D-30: só c2
        assertThat(gerar(c.estudoId(), HOJE.minusDays(30), HOJE.minusDays(30)).recrutamento().cadastrados())
                .isEqualTo(1);
    }

    @Test
    @DisplayName("T151 RQ-05 (T150): candidato antigo sem data de cadastro entra só no relatório sem período")
    void candidatoSemDataSoSemPeriodo() {
        UUID estudoId = estudo(5);
        candidato(estudoId, "CADASTRADO", null);

        assertThat(gerar(estudoId, null, null).recrutamento().cadastrados()).isEqualTo(1);
        assertThat(gerar(estudoId, HOJE.minusDays(3650), HOJE.plusDays(3650)).recrutamento().cadastrados()).isZero();
        assertThat(gerar(estudoId, null, HOJE.plusDays(3650)).recrutamento().cadastrados()).isZero();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // T155 RQ-01: o período nas bordas, para cada fato (dia anterior, próprio dia e dia seguinte)
    // ---------------------------------------------------------------------------------------------------------------

    /** O dia do período nas bordas: o período é sempre [DIA, DIA]. */
    private static final int DIA = -10;

    /** Instantes ao redor do dia: um segundo antes, a meia-noite, o último segundo e a meia-noite seguinte. */
    private static List<LocalDateTime> instantesAoRedorDoDia() {
        LocalDate dia = HOJE.plusDays(DIA);
        return List.of(dia.atStartOfDay().minusSeconds(1), dia.atStartOfDay(), dia.atTime(23, 59, 59),
                dia.plusDays(1).atStartOfDay());
    }

    private RelatorioEstudoResponse sobreODia(UUID estudoId) {
        return gerar(estudoId, HOJE.plusDays(DIA), HOJE.plusDays(DIA));
    }

    @Test
    @DisplayName("T155 RQ-01: cadastro do candidato nas bordas do dia: só 00:00:00 e 23:59:59 do próprio dia entram")
    void bordaDoCadastro() {
        UUID estudoId = estudo(10);
        instantesAoRedorDoDia().forEach(instante -> candidato(estudoId, "CADASTRADO", instante));

        assertThat(sobreODia(estudoId).recrutamento().cadastrados()).isEqualTo(2);
        // sem período, os quatro entram
        assertThat(gerar(estudoId, null, null).recrutamento().cadastrados()).isEqualTo(4);
    }

    @Test
    @DisplayName("T155 RQ-01: inclusão nas bordas: só a inclusão do próprio dia conta como incluído")
    void bordaDaInclusao() {
        UUID estudoId = estudo(10);
        for (int dia = DIA - 1; dia <= DIA + 1; dia++) {
            participacao(estudoId, "ATIVO", HOJE.plusDays(dia), meioDia(-100));
        }

        assertThat(sobreODia(estudoId).recrutamento().incluidos()).isEqualTo(1);
        assertThat(gerar(estudoId, null, null).recrutamento().incluidos()).isEqualTo(3);
    }

    @Test
    @DisplayName("T155 RQ-01: visita agendada nas bordas: a data e hora agendada entra no período pelo dia, até 23:59:59")
    void bordaDaVisitaAgendada() {
        UUID estudoId = estudo(10);
        UUID triagem = prevista(estudoId, 0, "Triagem");
        for (LocalDateTime instante : instantesAoRedorDoDia()) {
            UUID participacao = participacao(estudoId, "ATIVO", HOJE.minusDays(60), meioDia(-61));
            agendada(participacao, triagem, instante, "REALIZADA");
        }

        assertThat(sobreODia(estudoId).acompanhamento().totais().realizadas()).isEqualTo(2);
        assertThat(gerar(estudoId, null, null).acompanhamento().totais().realizadas()).isEqualTo(4);
    }

    @Test
    @DisplayName("T155 RQ-01: visita não agendada nas bordas: a data sugerida (inclusão + dia previsto) decide")
    void bordaDaVisitaNaoAgendada() {
        UUID estudoId = estudo(10);
        prevista(estudoId, 5, "Retorno");
        // sugeridas em DIA-1, DIA e DIA+1
        for (int inclusao = DIA - 6; inclusao <= DIA - 4; inclusao++) {
            participacao(estudoId, "ATIVO", HOJE.plusDays(inclusao), meioDia(-100));
        }

        assertThat(sobreODia(estudoId).acompanhamento().totais().naoAgendadas()).isEqualTo(1);
        assertThat(gerar(estudoId, null, null).acompanhamento().totais().naoAgendadas()).isEqualTo(3);
    }

    @Test
    @DisplayName("T155 RQ-01: retirada nas bordas: só a retirada do próprio dia entra")
    void bordaDaRetirada() {
        UUID estudoId = estudo(10);
        for (int dia = DIA - 1; dia <= DIA + 1; dia++) {
            UUID participacao = participacao(estudoId, "RETIRADO", HOJE.minusDays(60), meioDia(-61));
            retirada(participacao, HOJE.plusDays(dia), "Retirada do dia " + dia, "PARTICIPANTE");
        }

        var retiradas = sobreODia(estudoId).acompanhamento().retiradas();

        assertThat(retiradas).extracting(r -> r.motivo()).containsExactly("Retirada do dia " + DIA);
        assertThat(gerar(estudoId, null, null).acompanhamento().retiradas()).hasSize(3);
    }

    @Test
    @DisplayName("T155 RQ-01: pedido nas bordas: a data de criação entra pelo dia, até 23:59:59")
    void bordaDoPedido() {
        UUID estudoId = estudo(10);
        UUID participacao = participacao(estudoId, "ATIVO", HOJE.minusDays(60), meioDia(-61));
        instantesAoRedorDoDia().forEach(instante -> solicitacao(participacao, "RETIRADA", null, "PENDENTE", instante));

        assertThat(sobreODia(estudoId).acompanhamento().pedidos().retirada().pendentes()).isEqualTo(2);
        assertThat(gerar(estudoId, null, null).acompanhamento().pedidos().retirada().pendentes()).isEqualTo(4);
    }

    @Test
    @DisplayName("T155 RQ-01: os dois limites são inclusivos e só um limite deixa o outro lado aberto, em cada fato")
    void limitesInclusivosEAbertos() {
        UUID estudoId = estudo(10);
        LocalDate dia = HOJE.plusDays(DIA);
        candidato(estudoId, "CADASTRADO", dia.minusDays(1).atTime(12, 0));
        candidato(estudoId, "CADASTRADO", dia.atTime(12, 0));
        candidato(estudoId, "CADASTRADO", dia.plusDays(1).atTime(12, 0));

        assertThat(gerar(estudoId, dia, null).recrutamento().cadastrados()).isEqualTo(2); // dia e dia + 1
        assertThat(gerar(estudoId, null, dia).recrutamento().cadastrados()).isEqualTo(2); // dia - 1 e dia
        assertThat(gerar(estudoId, dia, dia.plusDays(1)).recrutamento().cadastrados()).isEqualTo(2);
        assertThat(gerar(estudoId, dia.minusDays(1), dia.plusDays(1)).recrutamento().cadastrados()).isEqualTo(3);
        assertThat(gerar(estudoId, dia.plusDays(2), dia.plusDays(9)).recrutamento().cadastrados()).isZero();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // T155 RQ-02: taxa de comparecimento
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T155 RQ-02: só canceladas, pendentes e atrasadas deixam a taxa nula (nada entra na conta)")
    void taxaNulaSemRealizadaNemAusente() {
        UUID estudoId = estudo(10);
        UUID triagem = prevista(estudoId, 0, "Triagem");
        UUID p = participacao(estudoId, "ATIVO", HOJE.minusDays(5), meioDia(-6));
        UUID q = participacao(estudoId, "ATIVO", HOJE.minusDays(5), meioDia(-6));
        UUID r = participacao(estudoId, "ATIVO", HOJE.minusDays(5), meioDia(-6));
        agendada(p, triagem, em(-2, 9, 0), "CANCELADA");
        agendada(q, triagem, em(3, 9, 0), "AGENDADA");
        agendada(r, triagem, em(-1, 9, 0), "AGENDADA");

        var acompanhamento = gerar(estudoId, null, null).acompanhamento();

        assertThat(acompanhamento.totais()).isEqualTo(totais(0, 0, 1, 1, 1, 0));
        assertThat(acompanhamento.taxaComparecimento()).isNull();
    }

    @Test
    @DisplayName("T155 RQ-02: a taxa arredonda para o inteiro mais próximo (1/3 = 33, 1/2 = 50, 2/3 = 67, 5/6 = 83)")
    void taxaArredondada() {
        record Caso(int realizadas, int ausentes, int esperada) {
        }
        for (Caso caso : List.of(new Caso(1, 2, 33), new Caso(1, 1, 50), new Caso(2, 1, 67), new Caso(5, 1, 83),
                new Caso(0, 3, 0), new Caso(4, 0, 100))) {
            UUID estudoId = estudo(10);
            UUID triagem = prevista(estudoId, 0, "Triagem");
            for (int i = 0; i < caso.realizadas(); i++) {
                agendada(participacao(estudoId, "ATIVO", HOJE.minusDays(9), meioDia(-10)), triagem, em(-3, 9, 0),
                        "REALIZADA");
            }
            for (int i = 0; i < caso.ausentes(); i++) {
                agendada(participacao(estudoId, "ATIVO", HOJE.minusDays(9), meioDia(-10)), triagem, em(-3, 9, 0),
                        "AUSENTE");
            }

            assertThat(gerar(estudoId, null, null).acompanhamento().taxaComparecimento())
                    .as("%s realizadas e %s ausentes", caso.realizadas(), caso.ausentes()).isEqualTo(caso.esperada());
        }
    }

    @Test
    @DisplayName("T155 RQ-02: com período, a taxa usa só as visitas do período (taxa nula quando o período não tem nenhuma)")
    void taxaSoDoPeriodo() {
        UUID estudoId = estudo(10);
        UUID triagem = prevista(estudoId, 0, "Triagem");
        agendada(participacao(estudoId, "ATIVO", HOJE.minusDays(50), meioDia(-51)), triagem, em(-30, 9, 0), "REALIZADA");
        agendada(participacao(estudoId, "ATIVO", HOJE.minusDays(50), meioDia(-51)), triagem, em(-3, 9, 0), "AUSENTE");

        assertThat(gerar(estudoId, null, null).acompanhamento().taxaComparecimento()).isEqualTo(50);
        assertThat(gerar(estudoId, HOJE.minusDays(40), HOJE.minusDays(20)).acompanhamento().taxaComparecimento())
                .isEqualTo(100);
        assertThat(gerar(estudoId, HOJE.minusDays(5), HOJE.minusDays(2)).acompanhamento().taxaComparecimento())
                .isZero();
        assertThat(gerar(estudoId, HOJE.minusDays(2), HOJE.plusDays(5)).acompanhamento().taxaComparecimento())
                .isNull();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Erros, estudo vazio e número de consultas
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T151 RQ-10: de posterior a ate é PARAMETRO_INVALIDO; estudo inexistente é 404")
    void erros() {
        UUID estudoId = estudo(5);

        assertThatThrownBy(() -> gerar(estudoId, HOJE, HOJE.minusDays(1)))
                .isInstanceOf(ValidacaoRegraException.class)
                .extracting(e -> ((ValidacaoRegraException) e).getCodigo()).isEqualTo("PARAMETRO_INVALIDO");
        assertThatThrownBy(() -> gerar(UUID.randomUUID(), null, null))
                .isInstanceOf(RecursoNaoEncontradoException.class);
        // de igual a ate é válido (um dia só)
        assertThat(gerar(estudoId, HOJE, HOJE).cabecalho().periodoDe()).isEqualTo(HOJE);
    }

    @Test
    @DisplayName("T151 RQ-06/09: estudo sem candidatos, visitas nem pedidos devolve zeros, lista de visitas vazia e taxa nula")
    void estudoSemDados() {
        UUID estudoId = estudo(5);

        var relatorio = gerar(estudoId, null, null);

        assertThat(relatorio.recrutamento().cadastrados()).isZero();
        assertThat(relatorio.recrutamento().criteriosDeInelegibilidade()).isEmpty();
        assertThat(relatorio.acompanhamento().visitas()).isEmpty();
        assertThat(relatorio.acompanhamento().totais()).isEqualTo(totais(0, 0, 0, 0, 0, 0));
        assertThat(relatorio.acompanhamento().taxaComparecimento()).isNull();
        assertThat(relatorio.acompanhamento().retiradas()).isEmpty();
        assertThat(relatorio.acompanhamento().pedidos().reagendamento()).isEqualTo(new SituacoesDePedido(0, 0, 0));
        assertThat(relatorio.acompanhamento().pedidos().retirada()).isEqualTo(new SituacoesDePedido(0, 0, 0));
    }

    @Test
    @DisplayName("T151 RQ-06: visita prevista sem nenhum agendamento aparece com zeros e conta as não agendadas")
    void visitaPrevistaSemAgendamento() {
        UUID estudoId = estudo(5);
        prevista(estudoId, 0, "Triagem");
        prevista(estudoId, 10, "Retorno");
        participacao(estudoId, "ATIVO", HOJE.minusDays(2), meioDia(-3));

        var visitas = gerar(estudoId, null, null).acompanhamento();

        assertThat(visitas.visitas()).hasSize(2).allSatisfy(v -> assertThat(v.naoAgendadas()).isEqualTo(1));
        assertThat(visitas.totais()).isEqualTo(totais(0, 0, 0, 0, 0, 2));
        assertThat(visitas.taxaComparecimento()).isNull();
    }

    @Test
    @DisplayName("T151 RQ-09: só canceladas, a taxa é nula; com uma realizada, 100")
    void taxaNulaEMaxima() {
        UUID estudoId = estudo(5);
        UUID triagem = prevista(estudoId, 0, "Triagem");
        UUID p1 = participacao(estudoId, "ATIVO", HOJE.minusDays(5), meioDia(-6));
        agendada(p1, triagem, em(-2, 9, 0), "CANCELADA");
        assertThat(gerar(estudoId, null, null).acompanhamento().taxaComparecimento()).isNull();

        UUID p2 = participacao(estudoId, "ATIVO", HOJE.minusDays(5), meioDia(-6));
        agendada(p2, triagem, em(-2, 9, 0), "REALIZADA");
        assertThat(gerar(estudoId, null, null).acompanhamento().taxaComparecimento()).isEqualTo(100);
    }

    private long comandos(Runnable consulta) {
        entityManager.flush();
        entityManager.clear();
        Statistics estatisticas = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        estatisticas.clear();
        consulta.run();
        return estatisticas.getPrepareStatementCount();
    }

    @Test
    @DisplayName("T151 RQ-12: o número de consultas não depende do número de participantes, com e sem período")
    void numeroDeConsultasIndependenteDoTamanho() {
        UUID pequeno = cenarioCompleto().estudoId();
        Cenario grandeCenario = cenarioCompleto();
        UUID grande = grandeCenario.estudoId();
        UUID triagem = jdbc.queryForObject("SELECT id FROM visitas_planejadas WHERE estudo_id = CAST(? AS UUID) "
                + "AND nome = 'Triagem'", UUID.class, grande.toString());
        for (int i = 0; i < 12; i++) {
            UUID p = participacao(grande, "ATIVO", HOJE.minusDays(9), meioDia(-10));
            agendada(p, triagem, em(i, 9, 0), "AGENDADA");
            UUID c = candidato(grande, "NAO_ELEGIVEL", meioDia(-3));
            UUID a = avaliacao(c, true, "REPROVADO");
            resposta(a, grandeCenario.idade(), false);
            resposta(a, grandeCenario.gestante(), false);
        }

        long semPeriodoPequeno = comandos(() -> gerar(pequeno, null, null));
        long semPeriodoGrande = comandos(() -> gerar(grande, null, null));
        long comPeriodoPequeno = comandos(() -> gerar(pequeno, HOJE.minusDays(30), HOJE.plusDays(30)));
        long comPeriodoGrande = comandos(() -> gerar(grande, HOJE.minusDays(30), HOJE.plusDays(30)));

        assertThat(semPeriodoGrande).isEqualTo(semPeriodoPequeno);
        assertThat(comPeriodoGrande).isEqualTo(comPeriodoPequeno);
        assertThat(semPeriodoGrande).isLessThanOrEqualTo(20);
    }
}
