package UEPB.ESWII.ClinicalStudyPB;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import UEPB.ESWII.ClinicalStudyPB.controller.dto.PainelEstudoResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.PainelEstudoResponse.CandidatosDoPainel;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.PainelEstudoResponse.ParticipantesDoPainel;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.PainelEstudoResponse.PedidosDoPainel;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.PainelEstudoResponse.VisitasDoPainel;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.ResumoDoEstudoResponse;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoVisita;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.StatusEstudo;
import UEPB.ESWII.ClinicalStudyPB.repository.CandidatoRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.EstudoRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.ParticipacaoRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.SolicitacaoParticipanteRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.VisitaAgendadaRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.VisitaPlanejadaRepository;
import UEPB.ESWII.ClinicalStudyPB.service.AgendaService;
import UEPB.ESWII.ClinicalStudyPB.service.PainelService;
import UEPB.ESWII.ClinicalStudyPB.service.RecursoNaoEncontradoException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;

/**
 * T144 (RF21): consultas agregadas do painel. Cada cenário é montado por SQL com valores conhecidos e o "agora" é
 * passado explicitamente ao serviço, para as fronteiras (exatamente agora, fim do 7º dia) não dependerem do relógio.
 * As definições conferidas são as de {@code docs/sprint4/indicadores-do-painel.md} (T143).
 */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@Transactional
class PainelServiceTest {

    /** Instante fixo dos cenários: uma segunda-feira às 10:00 no fuso do centro. */
    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 11, 30, 10, 0);
    private static final LocalDate HOJE = AGORA.toLocalDate();
    private static final AtomicInteger SEQUENCIA = new AtomicInteger();

    @Autowired
    private PainelService service;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private Clock clock;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private EntityManagerFactory entityManagerFactory;
    @Autowired
    private EstudoRepository estudoRepository;
    @Autowired
    private CandidatoRepository candidatoRepository;
    @Autowired
    private ParticipacaoRepository participacaoRepository;
    @Autowired
    private VisitaPlanejadaRepository visitaPlanejadaRepository;
    @Autowired
    private VisitaAgendadaRepository visitaAgendadaRepository;
    @Autowired
    private SolicitacaoParticipanteRepository solicitacaoRepository;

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

    private UUID estudo(String titulo, int limite) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO estudos (id, titulo, objetivo, responsavel_id, data_inicio, data_fim, "
                + "limite_participantes, status) VALUES (CAST(? AS UUID), ?, 'Cenario T144', CAST(? AS UUID), ?, ?, ?, "
                + "'EXECUCAO')", id.toString(), titulo, pesquisadorId.toString(), Date.valueOf(HOJE.minusDays(60)),
                Date.valueOf(HOJE.plusDays(180)), limite);
        return id;
    }

    private UUID estudo(int limite) {
        return estudo("Cenario T144 " + UUID.randomUUID(), limite);
    }

    private UUID prevista(UUID estudoId, int diaPrevisto) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO visitas_planejadas (id, estudo_id, nome, dia_previsto, tolerancia, ordem) "
                + "VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, ?, 3, ?)", id.toString(), estudoId.toString(),
                "Visita dia " + diaPrevisto, diaPrevisto, diaPrevisto + 1);
        return id;
    }

    private UUID candidato(UUID estudoId, String situacao) {
        UUID id = UUID.randomUUID();
        int n = SEQUENCIA.incrementAndGet();
        jdbc.update("INSERT INTO candidatos (id, estudo_id, codigo, nome_ficticio, data_nascimento, situacao) "
                + "VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, ?, DATE '1990-01-01', ?)", id.toString(),
                estudoId.toString(), "T144-" + n, "Pessoa T144 " + n + " (Ficticia)", situacao);
        return id;
    }

    /** Candidato incluído e a participação dele, na situação informada ({@code ATIVO} ou {@code RETIRADO}). */
    private UUID participacao(UUID estudoId, String situacao) {
        UUID candidatoId = candidato(estudoId, "INCLUIDO");
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO participacoes (id, candidato_id, estudo_id, data_inclusao, incluido_por_id, situacao) "
                + "VALUES (CAST(? AS UUID), CAST(? AS UUID), CAST(? AS UUID), ?, CAST(? AS UUID), ?)", id.toString(),
                candidatoId.toString(), estudoId.toString(), Date.valueOf(HOJE.minusDays(20)), coordenadorId.toString(),
                situacao);
        return id;
    }

    private UUID agendada(UUID participacaoId, UUID previstaId, LocalDateTime dataHora, String situacao) {
        return agendada(participacaoId, previstaId, dataHora, situacao, false);
    }

    private UUID agendada(UUID participacaoId, UUID previstaId, LocalDateTime dataHora, String situacao,
            boolean confirmada) {
        UUID id = UUID.randomUUID();
        Timestamp criacao = Timestamp.valueOf(AGORA.minusDays(15));
        jdbc.update("INSERT INTO visitas_agendadas (id, participacao_id, visita_planejada_id, data_hora_agendada, "
                + "situacao, data_hora_realizada, motivo, presenca_confirmada_em, versao, criado_por_id, criado_em, "
                + "alterado_por_id, alterado_em) VALUES (CAST(? AS UUID), CAST(? AS UUID), CAST(? AS UUID), ?, ?, ?, ?, "
                + "?, 0, CAST(? AS UUID), ?, CAST(? AS UUID), ?)", id.toString(), participacaoId.toString(),
                previstaId.toString(), Timestamp.valueOf(dataHora), situacao,
                "REALIZADA".equals(situacao) ? Timestamp.valueOf(dataHora) : null,
                "CANCELADA".equals(situacao) ? "Cancelada no cenario T144" : null,
                confirmada ? criacao : null, coordenadorId.toString(), criacao, coordenadorId.toString(), criacao);
        return id;
    }

    private void solicitacao(UUID participacaoId, String tipo, UUID visitaId, String situacao) {
        boolean pendente = "PENDENTE".equals(situacao);
        Timestamp criacao = Timestamp.valueOf(AGORA.minusDays(1));
        jdbc.update("INSERT INTO solicitacoes_participante (id, participacao_id, tipo, visita_agendada_id, motivo, "
                + "situacao, resposta, respondido_em, criado_em, versao) VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, "
                + "CAST(? AS UUID), ?, ?, ?, ?, ?, 0)", UUID.randomUUID().toString(), participacaoId.toString(), tipo,
                visitaId == null ? null : visitaId.toString(), "Motivo do cenario T144", situacao,
                "RECUSADA".equals(situacao) ? "Sem horario" : null, pendente ? null : criacao, criacao);
    }

    private static LocalDateTime em(int dias, int hora, int minuto) {
        return LocalDateTime.of(HOJE.plusDays(dias), LocalTime.of(hora, minuto));
    }

    private long comandos(Runnable consulta) {
        entityManager.flush();
        entityManager.clear();
        Statistics estatisticas = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        estatisticas.clear();
        consulta.run();
        return estatisticas.getPrepareStatementCount();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Cenário completo
    // ---------------------------------------------------------------------------------------------------------------

    /**
     * Três visitas previstas e quatro participações:
     *
     * <pre>
     * P1 ATIVO    triagem REALIZADA (D-10) · retorno A AGENDADA D+3 confirmada · retorno B AGENDADA D+20 confirmada
     * P2 ATIVO    triagem AGENDADA D-2 (atrasada) · retorno A AGENDADA D+5 · retorno B não agendada
     * P3 ATIVO    triagem AUSENTE (D-5) · retornos A e B não agendados
     * P4 RETIRADO triagem REALIZADA · retorno A CANCELADA · retorno B AGENDADA D-1 (retirado: não é atrasada)
     * </pre>
     *
     * Mais seis candidatos fora da inclusão (2 cadastrados e um de cada outra situação) e pedidos pendentes e
     * respondidos dos dois tipos.
     */
    private UUID cenarioCompleto() {
        UUID estudoId = estudo(10);
        UUID triagem = prevista(estudoId, 0);
        UUID retornoA = prevista(estudoId, 10);
        UUID retornoB = prevista(estudoId, 30);

        candidato(estudoId, "CADASTRADO");
        candidato(estudoId, "CADASTRADO");
        candidato(estudoId, "EM_AVALIACAO");
        candidato(estudoId, "ELEGIVEL");
        candidato(estudoId, "NAO_ELEGIVEL");
        candidato(estudoId, "CONSENTIDO");

        UUID p1 = participacao(estudoId, "ATIVO");
        agendada(p1, triagem, em(-10, 9, 0), "REALIZADA");
        UUID p1RetornoA = agendada(p1, retornoA, em(3, 9, 0), "AGENDADA", true);
        agendada(p1, retornoB, em(20, 9, 0), "AGENDADA", true);

        UUID p2 = participacao(estudoId, "ATIVO");
        agendada(p2, triagem, em(-2, 14, 0), "AGENDADA");
        UUID p2RetornoA = agendada(p2, retornoA, em(5, 10, 0), "AGENDADA");

        UUID p3 = participacao(estudoId, "ATIVO");
        agendada(p3, triagem, em(-5, 9, 0), "AUSENTE");

        UUID p4 = participacao(estudoId, "RETIRADO");
        agendada(p4, triagem, em(-15, 9, 0), "REALIZADA");
        agendada(p4, retornoA, em(2, 9, 0), "CANCELADA");
        agendada(p4, retornoB, em(-1, 9, 0), "AGENDADA");

        solicitacao(p2, "REAGENDAMENTO", p2RetornoA, "PENDENTE");
        solicitacao(p1, "REAGENDAMENTO", p1RetornoA, "RECUSADA");
        solicitacao(p3, "RETIRADA", null, "PENDENTE");
        solicitacao(p4, "RETIRADA", null, "ATENDIDA");
        return estudoId;
    }

    @Test
    @DisplayName("T144 RQ-01/02/03: cada contagem do painel bate com o cenário de valores conhecidos")
    void painelComValoresConhecidos() {
        UUID estudoId = cenarioCompleto();

        PainelEstudoResponse painel = service.doEstudo(estudoId, AGORA);

        assertThat(painel.estudoId()).isEqualTo(estudoId);
        assertThat(painel.status()).isEqualTo(StatusEstudo.EXECUCAO);
        assertThat(painel.titulo()).startsWith("Cenario T144");
        assertThat(painel.geradoEm().toLocalDateTime()).isEqualTo(AGORA);
        assertThat(painel.geradoEm().getOffset()).isEqualTo(clock.getZone().getRules().getOffset(AGORA));
        assertThat(painel.candidatos()).isEqualTo(new CandidatosDoPainel(10, 2, 1, 1, 1, 1, 4));
        assertThat(painel.participantes()).isEqualTo(new ParticipantesDoPainel(3, 1, 10, 6));
        // realizadas 2 (P1 e P4), pendentes 3 (P1 A, P1 B, P2 A), atrasadas 1 (P2 triagem),
        // não agendadas 3 × 3 − 6 = 3, ausentes 1, canceladas 1 (P4), confirmadas em 7 dias 1 (P1 A)
        assertThat(painel.visitas()).isEqualTo(new VisitasDoPainel(2, 3, 1, 3, 1, 1, 1));
        assertThat(painel.pedidos()).isEqualTo(new PedidosDoPainel(1, 1));
    }

    @Test
    @DisplayName("T148 RQ-02: invariantes — soma das situações = total; ativos + retirados + vagas = limite")
    void invariantesDoPainel() {
        PainelEstudoResponse painel = service.doEstudo(cenarioCompleto(), AGORA);

        CandidatosDoPainel c = painel.candidatos();
        assertThat(c.cadastrado() + c.emAvaliacao() + c.elegivel() + c.naoElegivel() + c.consentido() + c.incluido())
                .isEqualTo(c.total());
        ParticipantesDoPainel p = painel.participantes();
        assertThat(p.ativos() + p.retirados() + p.vagasRestantes()).isEqualTo(p.limite());
    }

    @Test
    @DisplayName("T144 RQ-07: os métodos por bloco devolvem os mesmos números do painel (reaproveitados pela T151)")
    void blocosReaproveitaveisIguaisAoPainel() {
        UUID estudoId = cenarioCompleto();
        PainelEstudoResponse painel = service.doEstudo(estudoId, AGORA);

        assertThat(service.candidatos(estudoId)).isEqualTo(painel.candidatos());
        assertThat(service.participantes(estudoId, 10)).isEqualTo(painel.participantes());
        assertThat(service.visitas(estudoId, AGORA)).isEqualTo(painel.visitas());
        assertThat(service.pedidos(estudoId)).isEqualTo(painel.pedidos());
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Fronteiras de tempo
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T144 RQ-02: visita exatamente agora é pendente; um minuto antes, atrasada")
    void fronteiraDeAgora() {
        UUID estudoId = estudo(5);
        UUID v1 = prevista(estudoId, 0);
        UUID v2 = prevista(estudoId, 10);
        UUID p = participacao(estudoId, "ATIVO");
        agendada(p, v1, AGORA, "AGENDADA");
        agendada(p, v2, AGORA.minusMinutes(1), "AGENDADA");

        VisitasDoPainel visitas = service.doEstudo(estudoId, AGORA).visitas();

        assertThat(visitas.pendentes()).isEqualTo(1);
        assertThat(visitas.atrasadas()).isEqualTo(1);
        assertThat(visitas.naoAgendadas()).isZero();
    }

    @Test
    @DisplayName("T144 RQ-02: visita de hoje cujo horário já passou é atrasada (o corte é o horário, não o dia)")
    void visitaDeHojeQueJaPassouEAtrasada() {
        UUID estudoId = estudo(5);
        UUID p = participacao(estudoId, "ATIVO");
        agendada(p, prevista(estudoId, 0), LocalDateTime.of(HOJE, LocalTime.MIDNIGHT), "AGENDADA");

        assertThat(service.doEstudo(estudoId, AGORA).visitas().atrasadas()).isEqualTo(1);
    }

    @Test
    @DisplayName("T144 RQ-04: presenças confirmadas contam de agora até o fim do 7º dia, só pendentes de ativos")
    void janelaDasPresencasConfirmadas() {
        UUID estudoId = estudo(10);
        UUID ativo = participacao(estudoId, "ATIVO");
        UUID retirado = participacao(estudoId, "RETIRADO");
        agendada(ativo, prevista(estudoId, 1), AGORA, "AGENDADA", true); // conta: exatamente agora
        agendada(ativo, prevista(estudoId, 2), em(7, 23, 59), "AGENDADA", true); // conta: fim do 7º dia
        agendada(ativo, prevista(estudoId, 3), em(8, 0, 0), "AGENDADA", true); // fora: 8º dia
        agendada(ativo, prevista(estudoId, 4), AGORA.minusMinutes(1), "AGENDADA", true); // fora: atrasada
        agendada(ativo, prevista(estudoId, 5), em(2, 9, 0), "AGENDADA", false); // fora: não confirmada
        agendada(retirado, prevista(estudoId, 6), em(2, 9, 0), "AGENDADA", true); // fora: retirado

        VisitasDoPainel visitas = service.doEstudo(estudoId, AGORA).visitas();

        assertThat(visitas.presencasConfirmadasProximos7Dias()).isEqualTo(2);
        assertThat(visitas.pendentes()).isEqualTo(4);
        assertThat(visitas.atrasadas()).isEqualTo(1);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Não agendadas e participantes retirados
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T144 RQ-03: agendamento cancelado conta como agendado; retirado fica fora das não agendadas")
    void naoAgendadasIgnoramCanceladasERetirados() {
        UUID estudoId = estudo(10);
        UUID v1 = prevista(estudoId, 0);
        prevista(estudoId, 10);
        UUID ativo = participacao(estudoId, "ATIVO");
        participacao(estudoId, "RETIRADO"); // sem nenhum agendamento: não soma às não agendadas
        agendada(ativo, v1, em(-3, 9, 0), "CANCELADA");

        VisitasDoPainel visitas = service.doEstudo(estudoId, AGORA).visitas();

        assertThat(visitas.naoAgendadas()).isEqualTo(1);
        assertThat(visitas.canceladas()).isEqualTo(1);
    }

    @Test
    @DisplayName("T144 RQ-05: estudo sem visitas previstas tem zero não agendadas, mesmo com ativos")
    void estudoSemVisitasPrevistas() {
        UUID estudoId = estudo(3);
        participacao(estudoId, "ATIVO");
        participacao(estudoId, "ATIVO");

        PainelEstudoResponse painel = service.doEstudo(estudoId, AGORA);

        assertThat(painel.visitas()).isEqualTo(new VisitasDoPainel(0, 0, 0, 0, 0, 0, 0));
        assertThat(painel.participantes()).isEqualTo(new ParticipantesDoPainel(2, 0, 3, 1));
    }

    @Test
    @DisplayName("T144 RQ-05: estudo novo, sem dados, devolve zeros e todas as vagas livres")
    void estudoVazioDevolveZeros() {
        UUID estudoId = estudo(8);
        prevista(estudoId, 0);

        PainelEstudoResponse painel = service.doEstudo(estudoId, AGORA);

        assertThat(painel.candidatos()).isEqualTo(new CandidatosDoPainel(0, 0, 0, 0, 0, 0, 0));
        assertThat(painel.participantes()).isEqualTo(new ParticipantesDoPainel(0, 0, 8, 8));
        assertThat(painel.visitas()).isEqualTo(new VisitasDoPainel(0, 0, 0, 0, 0, 0, 0));
        assertThat(painel.pedidos()).isEqualTo(new PedidosDoPainel(0, 0));
    }

    @Test
    @DisplayName("T144 RQ-02: vagas restantes nunca negativas quando os incluídos passam do limite")
    void vagasNuncaNegativas() {
        UUID estudoId = estudo(1);
        participacao(estudoId, "ATIVO");
        participacao(estudoId, "RETIRADO");

        assertThat(service.doEstudo(estudoId, AGORA).participantes()).isEqualTo(new ParticipantesDoPainel(1, 1, 1, 0));
    }

    @Test
    @DisplayName("T144 RQ-05: estudo inexistente responde 404 (RecursoNaoEncontradoException)")
    void estudoInexistente() {
        UUID inexistente = UUID.randomUUID();

        assertThatThrownBy(() -> service.doEstudo(inexistente, AGORA))
                .isInstanceOf(RecursoNaoEncontradoException.class)
                .hasMessageContaining(inexistente.toString());
    }

    @Test
    @DisplayName("T144: os números de um estudo não incluem os dados de outro estudo")
    void isolamentoEntreEstudos() {
        UUID outro = cenarioCompleto();
        UUID estudoId = estudo(4);
        prevista(estudoId, 0);
        participacao(estudoId, "ATIVO");

        PainelEstudoResponse painel = service.doEstudo(estudoId, AGORA);

        assertThat(painel.candidatos().total()).isEqualTo(1);
        assertThat(painel.participantes()).isEqualTo(new ParticipantesDoPainel(1, 0, 4, 3));
        assertThat(painel.visitas()).isEqualTo(new VisitasDoPainel(0, 0, 0, 1, 0, 0, 0));
        assertThat(painel.pedidos()).isEqualTo(new PedidosDoPainel(0, 0));
        assertThat(service.doEstudo(outro, AGORA).candidatos().total()).isEqualTo(10);
    }

    @Test
    @DisplayName("T144: sem o instante, o painel usa o relógio da aplicação")
    void semInstanteUsaORelogio() {
        UUID estudoId = estudo(2);
        LocalDateTime antes = LocalDateTime.now(clock).minusSeconds(1);

        PainelEstudoResponse painel = service.doEstudo(estudoId);

        assertThat(painel.geradoEm().toLocalDateTime()).isAfter(antes).isBeforeOrEqualTo(service.agora());
        assertThat(service.resumoDosEstudos()).extracting(ResumoDoEstudoResponse::estudoId).contains(estudoId);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Visão geral
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T144 RQ-04/06: a visão geral traz incluídos, limite, atrasadas e pedidos pendentes de cada estudo")
    void resumoComValoresConhecidos() {
        UUID completo = cenarioCompleto();
        UUID vazio = estudo(6);

        List<ResumoDoEstudoResponse> resumo = service.resumoDosEstudos(AGORA);

        assertThat(resumo).filteredOn(r -> r.estudoId().equals(completo)).singleElement().satisfies(r -> {
            assertThat(r.incluidos()).isEqualTo(4);
            assertThat(r.limite()).isEqualTo(10);
            assertThat(r.visitasAtrasadas()).isEqualTo(1);
            assertThat(r.pedidosPendentes()).isEqualTo(2);
            assertThat(r.status()).isEqualTo(StatusEstudo.EXECUCAO);
        });
        assertThat(resumo).filteredOn(r -> r.estudoId().equals(vazio)).singleElement()
                .satisfies(r -> assertThat(List.of(r.incluidos(), r.visitasAtrasadas(), r.pedidosPendentes()))
                        .containsOnly(0L));
        // mesmas definições do painel
        PainelEstudoResponse painel = service.doEstudo(completo, AGORA);
        ResumoDoEstudoResponse linha = resumo.stream().filter(r -> r.estudoId().equals(completo)).findFirst()
                .orElseThrow();
        assertThat(linha.incluidos()).isEqualTo(painel.participantes().ativos() + painel.participantes().retirados());
        assertThat(linha.visitasAtrasadas()).isEqualTo(painel.visitas().atrasadas());
        assertThat(linha.pedidosPendentes())
                .isEqualTo(painel.pedidos().reagendamentoPendentes() + painel.pedidos().retiradaPendentes());
    }

    @Test
    @DisplayName("T144 RQ-04: ordem da visão geral — mais pendências primeiro e, no empate, título")
    void ordemDaVisaoGeral() {
        String prefixo = "T144 ordem " + UUID.randomUUID() + " ";
        UUID semPendencia = estudo(prefixo + "A sem pendencia", 5);
        UUID zeta = estudo(prefixo + "Zeta", 5);
        UUID alfa = estudo(prefixo + "alfa", 5);
        UUID tres = estudo(prefixo + "B tres", 5);
        for (UUID estudoId : List.of(zeta, alfa)) {
            UUID p = participacao(estudoId, "ATIVO");
            agendada(p, prevista(estudoId, 0), em(-1, 9, 0), "AGENDADA"); // 1 atrasada
            solicitacao(p, "RETIRADA", null, "PENDENTE"); // 1 pedido
        }
        UUID p = participacao(tres, "ATIVO");
        agendada(p, prevista(tres, 0), em(-1, 9, 0), "AGENDADA");
        UUID futura = agendada(p, prevista(tres, 10), em(4, 9, 0), "AGENDADA");
        solicitacao(p, "REAGENDAMENTO", futura, "PENDENTE");
        solicitacao(p, "RETIRADA", null, "PENDENTE");

        Set<UUID> doTeste = Set.of(semPendencia, zeta, alfa, tres);
        List<UUID> ordem = service.resumoDosEstudos(AGORA).stream().map(ResumoDoEstudoResponse::estudoId)
                .filter(doTeste::contains).toList();

        assertThat(ordem).containsExactly(tres, alfa, zeta, semPendencia);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // T148: matriz participação × situação da visita × instante
    // ---------------------------------------------------------------------------------------------------------------

    /**
     * Cada linha é um estudo com duas visitas previstas, um participante e uma única visita agendada (na primeira
     * prevista). Esperado: {@code realizadas, pendentes, atrasadas, naoAgendadas, ausentes, canceladas, confirmadas}.
     * O participante ativo sempre tem a segunda visita prevista não agendada; o retirado nunca entra nas pendências.
     */
    static Stream<Arguments> matrizDeVisitas() {
        return Stream.of(
                Arguments.of("ATIVO", "AGENDADA", AGORA.plusMinutes(1), false, new VisitasDoPainel(0, 1, 0, 1, 0, 0, 0)),
                Arguments.of("ATIVO", "AGENDADA", AGORA, false, new VisitasDoPainel(0, 1, 0, 1, 0, 0, 0)),
                Arguments.of("ATIVO", "AGENDADA", AGORA.minusSeconds(1), false, new VisitasDoPainel(0, 0, 1, 1, 0, 0, 0)),
                Arguments.of("ATIVO", "AGENDADA", AGORA.minusDays(3), true, new VisitasDoPainel(0, 0, 1, 1, 0, 0, 0)),
                Arguments.of("ATIVO", "AGENDADA", AGORA.plusDays(3), true, new VisitasDoPainel(0, 1, 0, 1, 0, 0, 1)),
                Arguments.of("ATIVO", "AGENDADA", em(7, 23, 59), true, new VisitasDoPainel(0, 1, 0, 1, 0, 0, 1)),
                Arguments.of("ATIVO", "AGENDADA", em(8, 0, 0), true, new VisitasDoPainel(0, 1, 0, 1, 0, 0, 0)),
                Arguments.of("ATIVO", "REALIZADA", AGORA.minusDays(2), false, new VisitasDoPainel(1, 0, 0, 1, 0, 0, 0)),
                Arguments.of("ATIVO", "AUSENTE", AGORA.minusDays(2), false, new VisitasDoPainel(0, 0, 0, 1, 1, 0, 0)),
                Arguments.of("ATIVO", "CANCELADA", AGORA.plusDays(2), false, new VisitasDoPainel(0, 0, 0, 1, 0, 1, 0)),
                Arguments.of("RETIRADO", "AGENDADA", AGORA.minusDays(1), false, new VisitasDoPainel(0, 0, 0, 0, 0, 0, 0)),
                Arguments.of("RETIRADO", "AGENDADA", AGORA.plusDays(1), true, new VisitasDoPainel(0, 0, 0, 0, 0, 0, 0)),
                Arguments.of("RETIRADO", "REALIZADA", AGORA.minusDays(2), false, new VisitasDoPainel(1, 0, 0, 0, 0, 0, 0)),
                Arguments.of("RETIRADO", "AUSENTE", AGORA.minusDays(2), false, new VisitasDoPainel(0, 0, 0, 0, 1, 0, 0)),
                Arguments.of("RETIRADO", "CANCELADA", AGORA.plusDays(2), false, new VisitasDoPainel(0, 0, 0, 0, 0, 1, 0)));
    }

    @ParameterizedTest(name = "T148 RQ-01: {0} com visita {1} em {2} (confirmada: {3})")
    @MethodSource("matrizDeVisitas")
    void matrizDeVisitasDoPainel(String participacao, String situacao, LocalDateTime dataHora, boolean confirmada,
            VisitasDoPainel esperado) {
        UUID estudoId = estudo(5);
        UUID primeira = prevista(estudoId, 0);
        prevista(estudoId, 10);
        agendada(participacao(estudoId, participacao), primeira, dataHora, situacao, confirmada);

        PainelEstudoResponse painel = service.doEstudo(estudoId, AGORA);

        assertThat(painel.visitas()).isEqualTo(esperado);
        assertThat(painel.participantes().vagasRestantes()).isEqualTo(4);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // T148: relógio fixo e consistência com os links da agenda
    // ---------------------------------------------------------------------------------------------------------------

    private Clock relogioFixo() {
        ZoneId fuso = clock.getZone();
        return Clock.fixed(AGORA.atZone(fuso).toInstant(), fuso);
    }

    private PainelService painelComRelogio(Clock relogio) {
        return new PainelService(estudoRepository, candidatoRepository, participacaoRepository,
                visitaPlanejadaRepository, visitaAgendadaRepository, solicitacaoRepository, relogio);
    }

    @Test
    @DisplayName("T148: com Clock fixo, o painel sem instante usa o relógio nas fronteiras de agora e do fim do 7º dia")
    void relogioFixoNasFronteiras() {
        UUID estudoId = estudo(10);
        UUID ativo = participacao(estudoId, "ATIVO");
        agendada(ativo, prevista(estudoId, 1), AGORA, "AGENDADA", true);
        agendada(ativo, prevista(estudoId, 2), AGORA.minusSeconds(1), "AGENDADA", false);
        agendada(ativo, prevista(estudoId, 3), em(7, 23, 59), "AGENDADA", true);
        agendada(ativo, prevista(estudoId, 4), em(8, 0, 0), "AGENDADA", true);
        PainelService comRelogio = painelComRelogio(relogioFixo());

        PainelEstudoResponse painel = comRelogio.doEstudo(estudoId);

        assertThat(painel.geradoEm().toLocalDateTime()).isEqualTo(AGORA);
        assertThat(comRelogio.agora()).isEqualTo(AGORA);
        assertThat(painel.visitas().pendentes()).isEqualTo(3);
        assertThat(painel.visitas().atrasadas()).isEqualTo(1);
        assertThat(painel.visitas().presencasConfirmadasProximos7Dias()).isEqualTo(2);
        assertThat(comRelogio.resumoDosEstudos()).filteredOn(r -> r.estudoId().equals(estudoId)).singleElement()
                .satisfies(r -> assertThat(r.visitasAtrasadas()).isEqualTo(1));
    }

    @Test
    @DisplayName("T148 RQ-04: com o mesmo relógio, o total de cada link da agenda é igual ao número do cartão")
    void linksDaAgendaBatemComOsCartoes() {
        UUID estudoId = cenarioCompleto();
        Clock relogio = relogioFixo();
        VisitasDoPainel visitas = painelComRelogio(relogio).doEstudo(estudoId).visitas();
        AgendaService agenda = new AgendaService(estudoRepository, participacaoRepository, visitaPlanejadaRepository,
                visitaAgendadaRepository, relogio);

        assertThat(agenda.listar(estudoId, null, null, null, null, true, 0, 100).totalElementos())
                .isEqualTo(visitas.atrasadas());
        assertThat(agenda.listar(estudoId, null, null, null, null, false, 0, 100).totalElementos())
                .isEqualTo(visitas.pendentes());
        assertThat(agenda.listar(estudoId, null, HOJE.plusDays(7), null, true, false, 0, 100).totalElementos())
                .isEqualTo(visitas.presencasConfirmadasProximos7Dias());
        assertThat(agenda.listar(estudoId, null, null, SituacaoVisita.REALIZADA, null, null, 0, 100).totalElementos())
                .isEqualTo(visitas.realizadas());
        assertThat(agenda.listar(estudoId, null, null, SituacaoVisita.AUSENTE, null, null, 0, 100).totalElementos())
                .isEqualTo(visitas.ausentes());
        assertThat(agenda.listar(estudoId, null, null, SituacaoVisita.CANCELADA, null, null, 0, 100).totalElementos())
                .isEqualTo(visitas.canceladas());
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Número fixo de consultas
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T144 RQ-01: o painel faz 6 consultas, qualquer que seja o tamanho do estudo")
    void painelEmNumeroFixoDeConsultas() {
        UUID pequeno = estudo(10);
        prevista(pequeno, 0);
        participacao(pequeno, "ATIVO");
        UUID grande = cenarioCompleto();
        for (int i = 0; i < 5; i++) {
            participacao(grande, "ATIVO");
        }

        assertThat(comandos(() -> service.doEstudo(pequeno, AGORA))).isEqualTo(6);
        assertThat(comandos(() -> service.doEstudo(grande, AGORA))).isEqualTo(6);
    }

    @Test
    @DisplayName("T144 RQ-04: a visão geral faz 4 consultas, qualquer que seja o número de estudos")
    void visaoGeralEmNumeroFixoDeConsultas() {
        cenarioCompleto();
        long antes = comandos(() -> service.resumoDosEstudos(AGORA));
        for (int i = 0; i < 4; i++) {
            cenarioCompleto();
        }
        long depois = comandos(() -> service.resumoDosEstudos(AGORA));

        assertThat(antes).isEqualTo(4);
        assertThat(depois).isEqualTo(4);
    }
}
