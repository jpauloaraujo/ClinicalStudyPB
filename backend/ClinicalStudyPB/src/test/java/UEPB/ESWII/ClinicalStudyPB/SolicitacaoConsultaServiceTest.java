package UEPB.ESWII.ClinicalStudyPB;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import UEPB.ESWII.ClinicalStudyPB.controller.dto.AtendimentoRequest;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.ContagemPendentesResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.PaginaResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RecusaRequest;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.SolicitacaoResponse;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.TipoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.service.RecursoNaoEncontradoException;
import UEPB.ESWII.ClinicalStudyPB.service.SolicitacaoConsultaService;
import UEPB.ESWII.ClinicalStudyPB.service.ValidacaoRegraException;
import UEPB.ESWII.ClinicalStudyPB.support.CenarioSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.support.CenarioSolicitacao.Participacao;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.validation.Validation;
import jakarta.validation.Validator;

/**
 * T129 (RF19/RF20): consulta paginada e contagem de pendentes das solicitações de um estudo. Cobre os campos de
 * {@link SolicitacaoResponse} (reagendamento e retirada), ordenação com desempate, filtros combinados, paginação,
 * estudo vazio, isolamento entre estudos, erros 404/400 e ausência de N+1.
 */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@Transactional
class SolicitacaoConsultaServiceTest {

    @Autowired
    private SolicitacaoConsultaService service;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private Clock clock;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private CenarioSolicitacao cenario;
    private UUID estudoId;
    private String nomeCoordenador;

    @BeforeEach
    void preparar() {
        cenario = new CenarioSolicitacao(jdbc, clock);
        estudoId = cenario.novoEstudo("EXECUCAO");
        nomeCoordenador = jdbc.queryForObject("SELECT nome FROM usuarios WHERE id = CAST(? AS UUID)", String.class,
                cenario.coordenadorId().toString());
    }

    /** Insere uma visita prevista com dia/tolerância conhecidos e agenda a visita para a participação. */
    private UUID inserirVisitaComJanela(Participacao participacao, String nomeVisita, int diaPrevisto, int tolerancia,
            LocalDateTime dataHora) {
        UUID planejadaId = UUID.randomUUID();
        jdbc.update("INSERT INTO visitas_planejadas (id, estudo_id, nome, dia_previsto, tolerancia, ordem) "
                + "VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, ?, ?, 1)", planejadaId.toString(),
                participacao.estudoId().toString(), nomeVisita, diaPrevisto, tolerancia);
        UUID visitaId = UUID.randomUUID();
        Timestamp agora = Timestamp.valueOf(cenario.agora());
        jdbc.update("INSERT INTO visitas_agendadas (id, participacao_id, visita_planejada_id, data_hora_agendada, "
                + "situacao, versao, criado_por_id, criado_em, alterado_por_id, alterado_em) "
                + "VALUES (CAST(? AS UUID), CAST(? AS UUID), CAST(? AS UUID), ?, 'AGENDADA', 0, "
                + "CAST(? AS UUID), ?, CAST(? AS UUID), ?)", visitaId.toString(), participacao.id().toString(),
                planejadaId.toString(), Timestamp.valueOf(dataHora), cenario.coordenadorId().toString(), agora,
                cenario.coordenadorId().toString(), agora);
        return visitaId;
    }

    /** Insere uma solicitação com controle explícito de id, tipo, situação, datas, preferência, resposta e autor. */
    private UUID inserirSolicitacao(UUID id, Participacao participacao, TipoSolicitacao tipo, UUID visitaId,
            String motivo, LocalDate dataPreferida, SituacaoSolicitacao situacao, String resposta,
            UUID respondidoPorId, LocalDateTime criadoEm, LocalDateTime respondidoEm) {
        jdbc.update("INSERT INTO solicitacoes_participante (id, participacao_id, tipo, visita_agendada_id, motivo, "
                + "data_preferida, situacao, resposta, respondido_por_id, criado_em, respondido_em, versao) "
                + "VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, CAST(? AS UUID), ?, ?, ?, ?, CAST(? AS UUID), ?, ?, 0)",
                id.toString(), participacao.id().toString(), tipo.name(),
                visitaId == null ? null : visitaId.toString(), motivo,
                dataPreferida == null ? null : Date.valueOf(dataPreferida), situacao.name(), resposta,
                respondidoPorId == null ? null : respondidoPorId.toString(), Timestamp.valueOf(criadoEm),
                respondidoEm == null ? null : Timestamp.valueOf(respondidoEm));
        return id;
    }

    /** UUID único com primeiro byte fixo (0x10..0x7f), garantindo a mesma ordem em H2, PostgreSQL e Java. */
    private static UUID uuidOrdenavel(String prefixoHex8) {
        String aleatorio = UUID.randomUUID().toString();
        return UUID.fromString(prefixoHex8 + aleatorio.substring(8));
    }

    // ---- campos e tipos (reagendamento e retirada) ----

    @Test
    @DisplayName("T129 RQ-03: traz participante, visita, janela válida, datas e autor; retirada tem visita e janela nulos")
    void mapeiaReagendamentoERetirada() {
        Participacao p1 = cenario.novaParticipacao(estudoId);
        Participacao p2 = cenario.novaParticipacao(estudoId);
        LocalDate dataInclusao = LocalDate.now(clock).minusDays(10);
        LocalDateTime dataVisita = LocalDateTime.of(LocalDate.now(clock).plusDays(5), LocalTime.of(10, 30));
        UUID visita = inserirVisitaComJanela(p1, "Retorno 15 dias", 15, 4, dataVisita);
        LocalDate dataPreferida = LocalDate.now(clock).plusDays(7);
        LocalDateTime criadoReag = LocalDateTime.of(2026, 11, 25, 9, 0);
        LocalDateTime criadoRet = LocalDateTime.of(2026, 11, 26, 11, 0);
        LocalDateTime respondidoEm = LocalDateTime.of(2026, 11, 26, 15, 30);

        UUID idReag = inserirSolicitacao(UUID.randomUUID(), p1, TipoSolicitacao.REAGENDAMENTO, visita,
                "Consulta médica no horário", dataPreferida, SituacaoSolicitacao.PENDENTE, null, null, criadoReag,
                null);
        UUID idRet = inserirSolicitacao(UUID.randomUUID(), p2, TipoSolicitacao.RETIRADA, null,
                "Mudança de cidade", null, SituacaoSolicitacao.ATENDIDA, null, cenario.coordenadorId(), criadoRet,
                respondidoEm);

        entityManager.clear();
        PaginaResponse<SolicitacaoResponse> pagina = service.listar(estudoId, null, null, 0, 20);

        assertThat(pagina.conteudo()).hasSize(2);
        SolicitacaoResponse reag = pagina.conteudo().get(0);
        assertThat(reag.id()).isEqualTo(idReag);
        assertThat(reag.tipo()).isEqualTo(TipoSolicitacao.REAGENDAMENTO);
        assertThat(reag.estudoId()).isEqualTo(estudoId);
        assertThat(reag.participacaoId()).isEqualTo(p1.id());
        assertThat(reag.participanteCodigo()).startsWith("T124-");
        assertThat(reag.participanteNome()).contains(p1.candidatoId().toString());
        assertThat(reag.visitaAgendadaId()).isEqualTo(visita);
        assertThat(reag.visitaNome()).isEqualTo("Retorno 15 dias");
        assertThat(reag.dataHoraVisita()).isEqualTo(dataVisita.atZone(clock.getZone()).toOffsetDateTime());
        assertThat(reag.dataHoraAtual()).isEqualTo(reag.dataHoraVisita());
        assertThat(reag.janelaInicio()).isEqualTo(dataInclusao.plusDays(15 - 4));
        assertThat(reag.janelaFim()).isEqualTo(dataInclusao.plusDays(15 + 4));
        assertThat(reag.motivo()).isEqualTo("Consulta médica no horário");
        assertThat(reag.dataPreferida()).isEqualTo(dataPreferida);
        assertThat(reag.situacao()).isEqualTo(SituacaoSolicitacao.PENDENTE);
        assertThat(reag.resposta()).isNull();
        assertThat(reag.respondidoPor()).isNull();
        assertThat(reag.criadoEm()).isEqualTo(criadoReag.atZone(clock.getZone()).toOffsetDateTime());
        assertThat(reag.respondidoEm()).isNull();

        SolicitacaoResponse ret = pagina.conteudo().get(1);
        assertThat(ret.id()).isEqualTo(idRet);
        assertThat(ret.tipo()).isEqualTo(TipoSolicitacao.RETIRADA);
        assertThat(ret.estudoId()).isEqualTo(estudoId);
        assertThat(ret.participacaoId()).isEqualTo(p2.id());
        assertThat(ret.visitaAgendadaId()).isNull();
        assertThat(ret.visitaNome()).isNull();
        assertThat(ret.dataHoraVisita()).isNull();
        assertThat(ret.dataHoraAtual()).isNull();
        assertThat(ret.janelaInicio()).isNull();
        assertThat(ret.janelaFim()).isNull();
        assertThat(ret.dataPreferida()).isNull();
        assertThat(ret.motivo()).isEqualTo("Mudança de cidade");
        assertThat(ret.situacao()).isEqualTo(SituacaoSolicitacao.ATENDIDA);
        assertThat(ret.respondidoPor()).isEqualTo(nomeCoordenador);
        assertThat(ret.respondidoEm()).isEqualTo(respondidoEm.atZone(clock.getZone()).toOffsetDateTime());
    }

    // ---- ordenação ----

    @Test
    @DisplayName("T129 RQ-04: pendentes primeiro (criadoEm crescente), depois respondidas (criadoEm decrescente), desempate por id")
    void ordenacaoPendentesCrescenteRespondidasDecrescenteEDesempatePorId() {
        Participacao p = cenario.novaParticipacao(estudoId);
        LocalDateTime base = LocalDateTime.of(2026, 11, 20, 10, 0);

        UUID pendMaisAntiga = inserirSolicitacao(uuidOrdenavel("30000000"), p, TipoSolicitacao.REAGENDAMENTO,
                cenario.novaVisita(p, 4), "Pendente mais antiga", null, SituacaoSolicitacao.PENDENTE, null, null,
                base.plusHours(1), null);
        UUID pendEmpateMenorId = inserirSolicitacao(uuidOrdenavel("10000000"), p, TipoSolicitacao.REAGENDAMENTO,
                cenario.novaVisita(p, 5), "Pendente empate menor id", null, SituacaoSolicitacao.PENDENTE, null, null,
                base.plusHours(2), null);
        UUID pendEmpateMaiorId = inserirSolicitacao(uuidOrdenavel("20000000"), p, TipoSolicitacao.RETIRADA, null,
                "Pendente empate maior id", null, SituacaoSolicitacao.PENDENTE, null, null, base.plusHours(2), null);

        UUID respMaisAntiga = inserirSolicitacao(uuidOrdenavel("10000001"), p, TipoSolicitacao.REAGENDAMENTO,
                cenario.novaVisita(p, 6), "Respondida mais antiga", null, SituacaoSolicitacao.ATENDIDA, null,
                cenario.coordenadorId(), base.plusHours(3), base.plusHours(10));
        UUID respEmpateMenorId = inserirSolicitacao(uuidOrdenavel("10000002"), p, TipoSolicitacao.REAGENDAMENTO,
                cenario.novaVisita(p, 7), "Respondida empate menor id", null, SituacaoSolicitacao.RECUSADA,
                "Sem disponibilidade na janela", cenario.coordenadorId(), base.plusHours(4), base.plusHours(11));
        UUID respEmpateMaiorId = inserirSolicitacao(uuidOrdenavel("20000002"), p, TipoSolicitacao.RETIRADA, null,
                "Respondida empate maior id", null, SituacaoSolicitacao.ATENDIDA, null, cenario.coordenadorId(),
                base.plusHours(4), base.plusHours(12));
        UUID respMaisRecente = inserirSolicitacao(uuidOrdenavel("30000003"), p, TipoSolicitacao.REAGENDAMENTO,
                cenario.novaVisita(p, 8), "Respondida mais recente", null, SituacaoSolicitacao.ATENDIDA, null,
                cenario.coordenadorId(), base.plusHours(5), base.plusHours(13));

        entityManager.clear();
        PaginaResponse<SolicitacaoResponse> pagina = service.listar(estudoId, null, null, 0, 20);

        assertThat(pagina.conteudo()).extracting(SolicitacaoResponse::id).containsExactly(
                pendMaisAntiga,
                pendEmpateMenorId,
                pendEmpateMaiorId,
                respMaisRecente,
                respEmpateMenorId,
                respEmpateMaiorId,
                respMaisAntiga);
    }

    // ---- filtros combinados e paginação ----

    @Test
    @DisplayName("T129 RQ-01: filtra por tipo, por situação e pelos dois combinados")
    void filtrosCombinados() {
        Participacao p = cenario.novaParticipacao(estudoId);
        LocalDateTime base = LocalDateTime.of(2026, 11, 20, 9, 0);

        UUID reagPend = inserirSolicitacao(UUID.randomUUID(), p, TipoSolicitacao.REAGENDAMENTO,
                cenario.novaVisita(p, 4), "Reag pendente", null, SituacaoSolicitacao.PENDENTE, null, null,
                base.plusHours(1), null);
        UUID reagAtend = inserirSolicitacao(UUID.randomUUID(), p, TipoSolicitacao.REAGENDAMENTO,
                cenario.novaVisita(p, 5), "Reag atendida", null, SituacaoSolicitacao.ATENDIDA, null,
                cenario.coordenadorId(), base.plusHours(2), base.plusHours(6));
        UUID reagRec = inserirSolicitacao(UUID.randomUUID(), p, TipoSolicitacao.REAGENDAMENTO,
                cenario.novaVisita(p, 6), "Reag recusada", null, SituacaoSolicitacao.RECUSADA, "Fora de agenda",
                cenario.coordenadorId(), base.plusHours(3), base.plusHours(7));
        UUID retPend = inserirSolicitacao(UUID.randomUUID(), p, TipoSolicitacao.RETIRADA, null,
                "Retirada pendente", null, SituacaoSolicitacao.PENDENTE, null, null, base.plusHours(4), null);
        UUID retAtend = inserirSolicitacao(UUID.randomUUID(), p, TipoSolicitacao.RETIRADA, null,
                "Retirada atendida", null, SituacaoSolicitacao.ATENDIDA, null, cenario.coordenadorId(),
                base.plusHours(5), base.plusHours(8));

        entityManager.clear();

        assertThat(service.listar(estudoId, null, null, 0, 20).conteudo())
                .extracting(SolicitacaoResponse::id)
                .containsExactlyInAnyOrder(reagPend, reagAtend, reagRec, retPend, retAtend);
        assertThat(service.listar(estudoId, TipoSolicitacao.REAGENDAMENTO, null, 0, 20).conteudo())
                .extracting(SolicitacaoResponse::id)
                .containsExactly(reagPend, reagRec, reagAtend);
        assertThat(service.listar(estudoId, TipoSolicitacao.RETIRADA, null, 0, 20).conteudo())
                .extracting(SolicitacaoResponse::id)
                .containsExactly(retPend, retAtend);
        assertThat(service.listar(estudoId, null, SituacaoSolicitacao.PENDENTE, 0, 20).conteudo())
                .extracting(SolicitacaoResponse::id)
                .containsExactly(reagPend, retPend);
        assertThat(service.listar(estudoId, TipoSolicitacao.REAGENDAMENTO, SituacaoSolicitacao.RECUSADA, 0, 20)
                .conteudo())
                .extracting(SolicitacaoResponse::id)
                .containsExactly(reagRec);
        assertThat(service.listar(estudoId, TipoSolicitacao.RETIRADA, SituacaoSolicitacao.PENDENTE, 0, 20).conteudo())
                .extracting(SolicitacaoResponse::id)
                .containsExactly(retPend);
        assertThat(service.listar(estudoId, TipoSolicitacao.RETIRADA, SituacaoSolicitacao.RECUSADA, 0, 20).conteudo())
                .isEmpty();
    }

    @Test
    @DisplayName("T129 RQ-01: paginação devolve fatias estáveis com metadados corretos")
    void paginacao() {
        Participacao p = cenario.novaParticipacao(estudoId);
        LocalDateTime base = LocalDateTime.of(2026, 11, 20, 8, 0);
        UUID s1 = inserirSolicitacao(UUID.randomUUID(), p, TipoSolicitacao.REAGENDAMENTO, cenario.novaVisita(p, 3),
                "Pedido 1", null, SituacaoSolicitacao.PENDENTE, null, null, base.plusHours(1), null);
        UUID s2 = inserirSolicitacao(UUID.randomUUID(), p, TipoSolicitacao.REAGENDAMENTO, cenario.novaVisita(p, 4),
                "Pedido 2", null, SituacaoSolicitacao.PENDENTE, null, null, base.plusHours(2), null);
        UUID s3 = inserirSolicitacao(UUID.randomUUID(), p, TipoSolicitacao.REAGENDAMENTO, cenario.novaVisita(p, 5),
                "Pedido 3", null, SituacaoSolicitacao.PENDENTE, null, null, base.plusHours(3), null);
        UUID s4 = inserirSolicitacao(UUID.randomUUID(), p, TipoSolicitacao.REAGENDAMENTO, cenario.novaVisita(p, 6),
                "Pedido 4", null, SituacaoSolicitacao.PENDENTE, null, null, base.plusHours(4), null);
        UUID s5 = inserirSolicitacao(UUID.randomUUID(), p, TipoSolicitacao.REAGENDAMENTO, cenario.novaVisita(p, 7),
                "Pedido 5", null, SituacaoSolicitacao.PENDENTE, null, null, base.plusHours(5), null);

        entityManager.clear();
        PaginaResponse<SolicitacaoResponse> p0 = service.listar(estudoId, null, null, 0, 2);
        PaginaResponse<SolicitacaoResponse> p1 = service.listar(estudoId, null, null, 1, 2);
        PaginaResponse<SolicitacaoResponse> p2 = service.listar(estudoId, null, null, 2, 2);
        PaginaResponse<SolicitacaoResponse> p3 = service.listar(estudoId, null, null, 3, 2);

        assertThat(p0.conteudo()).extracting(SolicitacaoResponse::id).containsExactly(s1, s2);
        assertThat(p0.pagina()).isZero();
        assertThat(p0.tamanho()).isEqualTo(2);
        assertThat(p0.totalElementos()).isEqualTo(5);
        assertThat(p0.totalPaginas()).isEqualTo(3);

        assertThat(p1.conteudo()).extracting(SolicitacaoResponse::id).containsExactly(s3, s4);
        assertThat(p2.conteudo()).extracting(SolicitacaoResponse::id).containsExactly(s5);
        assertThat(p3.conteudo()).isEmpty();
        assertThat(p3.totalElementos()).isEqualTo(5);
        assertThat(p3.totalPaginas()).isEqualTo(3);
    }

    // ---- contagem de pendentes, estudo vazio e isolamento ----

    @Test
    @DisplayName("T129 RQ-06: estudo sem pedidos devolve lista vazia e contagem zerada")
    void estudoSemPedidos() {
        PaginaResponse<SolicitacaoResponse> pagina = service.listar(estudoId, null, null, 0, 20);
        ContagemPendentesResponse contagem = service.contarPendentes(estudoId);

        assertThat(pagina.conteudo()).isEmpty();
        assertThat(pagina.totalElementos()).isZero();
        assertThat(pagina.totalPaginas()).isZero();
        assertThat(contagem).isEqualTo(new ContagemPendentesResponse(0, 0, 0));
    }

    @Test
    @DisplayName("T129 RQ-06: contagem de pendentes soma por tipo, ignora respondidas e devolve zero para tipo ausente")
    void contagemDePendentesPorTipo() {
        Participacao p1 = cenario.novaParticipacao(estudoId);
        Participacao p2 = cenario.novaParticipacao(estudoId);
        LocalDateTime agora = cenario.agora();

        inserirSolicitacao(UUID.randomUUID(), p1, TipoSolicitacao.REAGENDAMENTO, cenario.novaVisita(p1, 4),
                "Reag pendente 1", null, SituacaoSolicitacao.PENDENTE, null, null, agora.minusHours(3), null);
        inserirSolicitacao(UUID.randomUUID(), p2, TipoSolicitacao.REAGENDAMENTO, cenario.novaVisita(p2, 5),
                "Reag pendente 2", null, SituacaoSolicitacao.PENDENTE, null, null, agora.minusHours(2), null);
        inserirSolicitacao(UUID.randomUUID(), p1, TipoSolicitacao.REAGENDAMENTO, cenario.novaVisita(p1, 6),
                "Reag atendida", null, SituacaoSolicitacao.ATENDIDA, null, cenario.coordenadorId(),
                agora.minusHours(4), agora.minusHours(1));
        inserirSolicitacao(UUID.randomUUID(), p2, TipoSolicitacao.REAGENDAMENTO, cenario.novaVisita(p2, 7),
                "Reag recusada", null, SituacaoSolicitacao.RECUSADA, "Sem horário", cenario.coordenadorId(),
                agora.minusHours(5), agora.minusHours(1));

        // Apenas reagendamento pendente: retirada deve vir zero
        assertThat(service.contarPendentes(estudoId)).isEqualTo(new ContagemPendentesResponse(2, 2, 0));

        // Acrescenta uma retirada pendente e uma já atendida
        inserirSolicitacao(UUID.randomUUID(), p1, TipoSolicitacao.RETIRADA, null, "Quero sair", null,
                SituacaoSolicitacao.PENDENTE, null, null, agora.minusMinutes(30), null);
        inserirSolicitacao(UUID.randomUUID(), p2, TipoSolicitacao.RETIRADA, null, "Já saiu", null,
                SituacaoSolicitacao.ATENDIDA, null, cenario.coordenadorId(), agora.minusHours(6),
                agora.minusHours(2));

        assertThat(service.contarPendentes(estudoId)).isEqualTo(new ContagemPendentesResponse(3, 2, 1));
    }

    @Test
    @DisplayName("T129 RQ-01/06: isolamento entre estudos na listagem e na contagem")
    void isolamentoEntreEstudos() {
        UUID outroEstudo = cenario.novoEstudo("EXECUCAO");
        Participacao doEstudo = cenario.novaParticipacao(estudoId);
        Participacao doOutro = cenario.novaParticipacao(outroEstudo);
        LocalDateTime agora = cenario.agora();

        UUID pedidoDoEstudo = inserirSolicitacao(UUID.randomUUID(), doEstudo, TipoSolicitacao.REAGENDAMENTO,
                cenario.novaVisita(doEstudo, 4), "Do estudo A", null, SituacaoSolicitacao.PENDENTE, null, null,
                agora.minusHours(1), null);
        inserirSolicitacao(UUID.randomUUID(), doOutro, TipoSolicitacao.REAGENDAMENTO,
                cenario.novaVisita(doOutro, 4), "Do estudo B", null, SituacaoSolicitacao.PENDENTE, null, null,
                agora.minusHours(1), null);
        inserirSolicitacao(UUID.randomUUID(), doOutro, TipoSolicitacao.RETIRADA, null, "Retirada do estudo B", null,
                SituacaoSolicitacao.PENDENTE, null, null, agora.minusMinutes(30), null);

        entityManager.clear();

        assertThat(service.listar(estudoId, null, null, 0, 20).conteudo())
                .extracting(SolicitacaoResponse::id)
                .containsExactly(pedidoDoEstudo);
        assertThat(service.contarPendentes(estudoId)).isEqualTo(new ContagemPendentesResponse(1, 1, 0));
        assertThat(service.contarPendentes(outroEstudo)).isEqualTo(new ContagemPendentesResponse(2, 1, 1));
    }

    // ---- erros (404 e 400 PARAMETRO_INVALIDO) ----

    @Test
    @DisplayName("T129 RQ-07: estudo inexistente lança 404 na listagem e na contagem")
    void estudoInexistente() {
        UUID inexistente = UUID.randomUUID();

        assertThatThrownBy(() -> service.listar(inexistente, null, null, 0, 20))
                .isInstanceOf(RecursoNaoEncontradoException.class);
        assertThatThrownBy(() -> service.contarPendentes(inexistente))
                .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @ParameterizedTest(name = "pagina={0}, tamanho={1}")
    @CsvSource({
            "-1, 20",
            "0, 0",
            "0, -5",
            "0, 101"
    })
    @DisplayName("T129 RQ-07: paginação inválida lança PARAMETRO_INVALIDO")
    void paginacaoInvalida(int pagina, int tamanho) {
        assertThatThrownBy(() -> service.listar(estudoId, null, null, pagina, tamanho))
                .isInstanceOf(ValidacaoRegraException.class)
                .extracting("codigo")
                .isEqualTo("PARAMETRO_INVALIDO");
    }

    // ---- sem N+1 (contagem de consultas) ----

    private long comandosParaListar(int quantidade) {
        UUID estudo = cenario.novoEstudo("EXECUCAO");
        LocalDateTime base = LocalDateTime.of(2026, 11, 20, 9, 0);
        for (int i = 0; i < quantidade; i++) {
            Participacao p = cenario.novaParticipacao(estudo);
            if (i % 3 == 0) {
                inserirSolicitacao(UUID.randomUUID(), p, TipoSolicitacao.RETIRADA, null, "Retirada " + i, null,
                        SituacaoSolicitacao.PENDENTE, null, null, base.plusMinutes(i), null);
            } else if (i % 3 == 1) {
                inserirSolicitacao(UUID.randomUUID(), p, TipoSolicitacao.REAGENDAMENTO, cenario.novaVisita(p, 5),
                        "Pendente " + i, null, SituacaoSolicitacao.PENDENTE, null, null, base.plusMinutes(i), null);
            } else {
                inserirSolicitacao(UUID.randomUUID(), p, TipoSolicitacao.REAGENDAMENTO, cenario.novaVisita(p, 6),
                        "Recusada " + i, null, SituacaoSolicitacao.RECUSADA, "Sem vaga no dia",
                        cenario.coordenadorId(), base.plusMinutes(i), base.plusHours(2));
            }
        }
        entityManager.flush();
        entityManager.clear();

        Statistics estatisticas = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        estatisticas.clear();

        PaginaResponse<SolicitacaoResponse> pagina = service.listar(estudo, null, null, 0, 50);

        assertThat(pagina.conteudo()).hasSize(quantidade);
        assertThat(pagina.conteudo()).allSatisfy(item -> {
            assertThat(item.participanteCodigo()).isNotBlank();
            assertThat(item.participanteNome()).isNotBlank();
            if (item.tipo() == TipoSolicitacao.REAGENDAMENTO) {
                assertThat(item.visitaNome()).isNotBlank();
                assertThat(item.janelaInicio()).isNotNull();
            } else {
                assertThat(item.visitaAgendadaId()).isNull();
            }
        });
        return estatisticas.getPrepareStatementCount();
    }

    @Test
    @DisplayName("T129 RQ-05: sem N+1 — número de consultas da listagem independe da quantidade de pedidos")
    void semNMaisUmNaListagem() {
        long comTres = comandosParaListar(3);
        long comQuinze = comandosParaListar(15);

        // existsById + select com join fetch (+ countQuery quando o Spring Data precisa)
        assertThat(comTres).as("estudo existe + busca com join fetch (+ count opcional)").isLessThanOrEqualTo(3);
        assertThat(comQuinze).isEqualTo(comTres);
    }

    @Test
    @DisplayName("T129 RQ-06: contagem de pendentes faz uma única consulta GROUP BY além da checagem do estudo")
    void contagemDePendentesEmUmaConsulta() {
        LocalDateTime agora = cenario.agora();
        for (int i = 0; i < 6; i++) {
            Participacao p = cenario.novaParticipacao(estudoId);
            if (i % 2 == 0) {
                inserirSolicitacao(UUID.randomUUID(), p, TipoSolicitacao.REAGENDAMENTO, cenario.novaVisita(p, 5),
                        "Motivo " + i, null, SituacaoSolicitacao.PENDENTE, null, null, agora.minusMinutes(i), null);
            } else {
                inserirSolicitacao(UUID.randomUUID(), p, TipoSolicitacao.RETIRADA, null, "Sair " + i, null,
                        SituacaoSolicitacao.PENDENTE, null, null, agora.minusMinutes(i), null);
            }
        }
        entityManager.flush();
        entityManager.clear();

        Statistics estatisticas = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        estatisticas.clear();

        ContagemPendentesResponse contagem = service.contarPendentes(estudoId);

        assertThat(contagem).isEqualTo(new ContagemPendentesResponse(6, 3, 3));
        assertThat(estatisticas.getPrepareStatementCount()).as("estudo existe + GROUP BY tipo").isEqualTo(2);
    }

    // ---- validação dos DTOs de requisição (AtendimentoRequest e RecusaRequest) ----

    @Test
    @DisplayName("T129 RQ-02: validação Bean Validation de AtendimentoRequest e RecusaRequest")
    void validacaoDosDtosDeRequisicao() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();

            assertThat(validator.validate(new AtendimentoRequest(null))).hasSize(1);
            assertThat(validator.validate(new AtendimentoRequest(LocalDateTime.of(2026, 11, 30, 10, 0)))).isEmpty();

            // resposta nula ou curta passa no @Valid para a regra do serviço devolver RESPOSTA_OBRIGATORIA (RQ-T131-03)
            assertThat(validator.validate(new RecusaRequest(null))).isEmpty();
            assertThat(validator.validate(new RecusaRequest("abc"))).isEmpty();
            assertThat(validator.validate(new RecusaRequest("a".repeat(500)))).isEmpty();
            assertThat(validator.validate(new RecusaRequest("a".repeat(501)))).hasSize(1);
        }
    }
}
