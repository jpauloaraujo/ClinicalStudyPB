package UEPB.ESWII.ClinicalStudyPB;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.hibernate.Hibernate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoVisita;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.TipoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.model.SolicitacaoParticipante;
import UEPB.ESWII.ClinicalStudyPB.domain.model.VisitaAgendada;
import UEPB.ESWII.ClinicalStudyPB.repository.ParticipacaoRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.SolicitacaoParticipanteRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.UsuarioRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.VisitaAgendadaRepository;
import UEPB.ESWII.ClinicalStudyPB.support.CenarioVisitaAgendada;
import UEPB.ESWII.ClinicalStudyPB.support.CenarioVisitaAgendada.Ids;
import jakarta.persistence.EntityManager;

/**
 * T122: persistência das solicitações do participante e da confirmação de presença. Os casos negativos usam SQL
 * (a entidade não permite montar as combinações inválidas) e fazem <b>uma violação por método</b>: no PostgreSQL a
 * primeira falha aborta a transação. Cada um parte de uma linha válida e troca só o necessário.
 */
@SpringBootTest
@Transactional
class SolicitacaoParticipanteRepositoryTest {

    private static final LocalDateTime CRIACAO = LocalDateTime.of(2026, 11, 24, 10, 0);
    private static final LocalDateTime RESPOSTA = LocalDateTime.of(2026, 11, 25, 9, 30);

    @Autowired
    private SolicitacaoParticipanteRepository repository;
    @Autowired
    private VisitaAgendadaRepository visitasAgendadas;
    @Autowired
    private ParticipacaoRepository participacoes;
    @Autowired
    private UsuarioRepository usuarios;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManager entityManager;

    private Ids ids;
    private UUID visitaAgendada;

    @BeforeEach
    void preparar() {
        ids = CenarioVisitaAgendada.criar(jdbc);
        visitaAgendada = inserirVisita(ids, ids.visita());
    }

    private UUID inserirVisita(Ids cenario, UUID visitaPrevista) {
        return CenarioVisitaAgendada.inserirVisitaAgendada(jdbc, cenario, visitaPrevista, "AGENDADA", null, null);
    }

    private SolicitacaoParticipante reagendamento(UUID participacao, UUID visita) {
        SolicitacaoParticipante s = new SolicitacaoParticipante();
        s.setParticipacao(participacoes.getReferenceById(participacao));
        s.setTipo(TipoSolicitacao.REAGENDAMENTO);
        s.setVisitaAgendada(visitasAgendadas.getReferenceById(visita));
        s.setMotivo("Consulta no mesmo horário");
        s.setCriadoEm(CRIACAO);
        return s;
    }

    private SolicitacaoParticipante retirada(UUID participacao, String motivo) {
        SolicitacaoParticipante s = new SolicitacaoParticipante();
        s.setParticipacao(participacoes.getReferenceById(participacao));
        s.setTipo(TipoSolicitacao.RETIRADA);
        s.setMotivo(motivo);
        s.setCriadoEm(CRIACAO);
        return s;
    }

    private SolicitacaoParticipante recarregar(UUID id) {
        entityManager.flush();
        entityManager.clear();
        return repository.findById(id).orElseThrow();
    }

    // ---- mapeamento ----

    @Test
    @DisplayName("T122 RQ-02/08 (CT-01): salva o reagendamento com visita, motivo e preferência; nasce pendente")
    void salvaReagendamento() {
        SolicitacaoParticipante nova = reagendamento(ids.participacao(), visitaAgendada);
        nova.setDataPreferida(LocalDate.of(2026, 11, 30));

        SolicitacaoParticipante lida = recarregar(repository.saveAndFlush(nova).getId());

        assertThat(lida.getTipo()).isEqualTo(TipoSolicitacao.REAGENDAMENTO);
        assertThat(lida.getParticipacao().getId()).isEqualTo(ids.participacao());
        assertThat(lida.getVisitaAgendada().getId()).isEqualTo(visitaAgendada);
        assertThat(lida.getMotivo()).isEqualTo("Consulta no mesmo horário");
        assertThat(lida.getDataPreferida()).isEqualTo(LocalDate.of(2026, 11, 30));
        assertThat(lida.getSituacao()).isEqualTo(SituacaoSolicitacao.PENDENTE);
        assertThat(lida.pendente()).isTrue();
        assertThat(lida.getCriadoEm()).isEqualTo(CRIACAO);
        assertThat(lida.getVersao()).isZero();
        assertThat(lida.getResposta()).isNull();
        assertThat(lida.getRespondidoPor()).isNull();
        assertThat(lida.getRespondidoEm()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Mudança de cidade"})
    @NullSource
    @DisplayName("T122 RQ-02/05 (CT-02): a tabela aceita a retirada sem visita, com ou sem motivo")
    void salvaRetirada(String motivo) {
        SolicitacaoParticipante lida = recarregar(
                repository.saveAndFlush(retirada(ids.participacao(), motivo)).getId());

        assertThat(lida.getTipo()).isEqualTo(TipoSolicitacao.RETIRADA);
        assertThat(lida.getVisitaAgendada()).isNull();
        assertThat(lida.getDataPreferida()).isNull();
        assertThat(lida.getMotivo()).isEqualTo(motivo);
    }

    @Test
    @DisplayName("T122 RQ-08: sem data informada, a criação é preenchida na gravação")
    void preencheCriadoEm() {
        SolicitacaoParticipante nova = retirada(ids.participacao(), null);
        nova.setCriadoEm(null);

        assertThat(repository.saveAndFlush(nova).getCriadoEm()).isNotNull();
    }

    @Test
    @DisplayName("T122 RQ-02 (CT-03): o banco aplica PENDENTE e versão 0 quando as colunas são omitidas")
    void bancoAplicaPadroes() {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO solicitacoes_participante (id, participacao_id, tipo, criado_em) "
                + "VALUES (CAST(? AS UUID), CAST(? AS UUID), 'RETIRADA', ?)",
                id.toString(), ids.participacao().toString(), Timestamp.valueOf(CRIACAO));

        Map<String, Object> linha = jdbc.queryForMap(
                "SELECT situacao, versao FROM solicitacoes_participante WHERE id = CAST(? AS UUID)", id.toString());

        assertThat(linha.get("situacao")).isEqualTo("PENDENTE");
        assertThat(((Number) linha.get("versao")).longValue()).isZero();
    }

    // ---- o que o banco recusa ----

    /** Linha válida de reagendamento pendente, que cada caso negativo altera. */
    private Map<String, Object> linhaValida() {
        Map<String, Object> linha = new LinkedHashMap<>();
        linha.put("id", UUID.randomUUID().toString());
        linha.put("participacao_id", ids.participacao().toString());
        linha.put("tipo", "REAGENDAMENTO");
        linha.put("visita_agendada_id", visitaAgendada.toString());
        linha.put("motivo", "Consulta no mesmo horário");
        linha.put("data_preferida", null);
        linha.put("situacao", "PENDENTE");
        linha.put("resposta", null);
        linha.put("respondido_por_id", null);
        linha.put("criado_em", Timestamp.valueOf(CRIACAO));
        linha.put("respondido_em", null);
        linha.put("versao", 0L);
        return linha;
    }

    private void inserir(Map<String, Object> linha) {
        jdbc.update("INSERT INTO solicitacoes_participante (id, participacao_id, tipo, visita_agendada_id, motivo, "
                + "data_preferida, situacao, resposta, respondido_por_id, criado_em, respondido_em, versao) VALUES ("
                + "CAST(? AS UUID), CAST(? AS UUID), ?, CAST(? AS UUID), ?, CAST(? AS DATE), ?, ?, CAST(? AS UUID), "
                + "CAST(? AS TIMESTAMP), CAST(? AS TIMESTAMP), CAST(? AS BIGINT))",
                linha.values().toArray());
    }

    private void assertRecusa(Map<String, Object> linha, String trechoEsperado) {
        assertThatThrownBy(() -> inserir(linha))
                .isInstanceOf(DataIntegrityViolationException.class)
                .rootCause()
                .message()
                .containsIgnoringCase(trechoEsperado);
    }

    @Test
    @DisplayName("T122: a linha base dos casos negativos é válida")
    void linhaBaseEValida() {
        inserir(linhaValida());

        assertThat(repository.existsByVisitaAgendadaIdAndSituacao(visitaAgendada, SituacaoSolicitacao.PENDENTE))
                .isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"id", "participacao_id", "tipo", "situacao", "criado_em", "versao"})
    @DisplayName("T122 RQ-02 (CT-04): coluna obrigatória não aceita nulo")
    void recusaNuloEmColunaObrigatoria(String coluna) {
        Map<String, Object> linha = linhaValida();
        linha.put(coluna, null);

        assertRecusa(linha, coluna);
    }

    @Test
    @DisplayName("T122 RQ-04 (CT-05): tipo fora do enum é recusado")
    void recusaTipoDesconhecido() {
        Map<String, Object> linha = linhaValida();
        linha.put("tipo", "OUTRO");

        assertRecusa(linha, "chk_solicitacoes_tipo");
    }

    @Test
    @DisplayName("T122 RQ-04 (CT-05): situação fora do enum é recusada")
    void recusaSituacaoDesconhecida() {
        Map<String, Object> linha = linhaValida();
        linha.put("situacao", "OUTRA");
        // Com a data de resposta preenchida, só o CHECK da situação é violado
        linha.put("respondido_em", Timestamp.valueOf(RESPOSTA));

        assertRecusa(linha, "chk_solicitacoes_situacao");
    }

    static Stream<Arguments> camposInvalidosPorTipo() {
        return Stream.of(
                caso("reagendamento sem visita", l -> l.put("visita_agendada_id", null)),
                caso("reagendamento sem motivo", l -> l.put("motivo", null)),
                caso("retirada com visita", l -> l.put("tipo", "RETIRADA")),
                caso("retirada com data preferida", l -> {
                    l.put("tipo", "RETIRADA");
                    l.put("visita_agendada_id", null);
                    l.put("data_preferida", Date.valueOf(LocalDate.of(2026, 11, 30)));
                }));
    }

    static Stream<Arguments> respostasInvalidas() {
        return Stream.of(
                caso("pendente com data de resposta",
                        l -> l.put("respondido_em", Timestamp.valueOf(RESPOSTA))),
                caso("atendida sem data de resposta", l -> l.put("situacao", "ATENDIDA")),
                caso("recusada sem data de resposta", l -> {
                    l.put("situacao", "RECUSADA");
                    l.put("resposta", "Sem horário nessa semana");
                }),
                caso("recusada sem resposta", l -> {
                    l.put("situacao", "RECUSADA");
                    l.put("respondido_em", Timestamp.valueOf(RESPOSTA));
                }),
                caso("retirada recusada", l -> {
                    l.put("tipo", "RETIRADA");
                    l.put("visita_agendada_id", null);
                    l.put("situacao", "RECUSADA");
                    l.put("resposta", "Sem horário nessa semana");
                    l.put("respondido_em", Timestamp.valueOf(RESPOSTA));
                }));
    }

    private static Arguments caso(String nome, Consumer<Map<String, Object>> alteracao) {
        return Arguments.of(nome, alteracao);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("camposInvalidosPorTipo")
    @DisplayName("T122 RQ-05 (CT-06): campos incompatíveis com o tipo são recusados")
    void recusaCamposIncompativeisComOTipo(String nome, Consumer<Map<String, Object>> alteracao) {
        Map<String, Object> linha = linhaValida();
        alteracao.accept(linha);

        assertRecusa(linha, "chk_solicitacoes_campos_por_tipo");
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("respostasInvalidas")
    @DisplayName("T122 RQ-06 (CT-07): situação e resposta incoerentes são recusadas")
    void recusaRespostaIncoerente(String nome, Consumer<Map<String, Object>> alteracao) {
        Map<String, Object> linha = linhaValida();
        alteracao.accept(linha);

        assertRecusa(linha, "chk_solicitacoes_resposta");
    }

    @ParameterizedTest(name = "{1}")
    @CsvSource({
            "participacao_id,   fk_solicitacoes_participacao",
            "visita_agendada_id, fk_solicitacoes_visita_agendada",
            "respondido_por_id, fk_solicitacoes_respondido_por"
    })
    @DisplayName("T122 RQ-03 (CT-08): chave estrangeira inexistente é recusada")
    void recusaReferenciaInexistente(String coluna, String constraint) {
        Map<String, Object> linha = linhaValida();
        linha.put(coluna, UUID.randomUUID().toString());

        assertRecusa(linha, constraint);
    }

    @Test
    @DisplayName("T122 RQ-03 (CT-08): visita com solicitação não pode ser apagada (ON DELETE RESTRICT)")
    void naoApagaVisitaComSolicitacao() {
        inserir(linhaValida());

        assertThatThrownBy(() -> jdbc.update("DELETE FROM visitas_agendadas WHERE id = CAST(? AS UUID)",
                visitaAgendada.toString()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .rootCause()
                .message()
                .containsIgnoringCase("fk_solicitacoes_visita_agendada");
    }

    // ---- métodos de domínio ----

    @Test
    @DisplayName("T122 RQ-09 (CT-09): atender grava situação, autor e data, sem resposta")
    void atende() {
        SolicitacaoParticipante salva = repository.saveAndFlush(reagendamento(ids.participacao(), visitaAgendada));

        salva.atender(usuarios.getReferenceById(ids.usuario()), RESPOSTA);
        SolicitacaoParticipante lida = recarregar(salva.getId());

        assertThat(lida.getSituacao()).isEqualTo(SituacaoSolicitacao.ATENDIDA);
        assertThat(lida.pendente()).isFalse();
        assertThat(lida.getRespondidoPor().getId()).isEqualTo(ids.usuario());
        assertThat(lida.getRespondidoEm()).isEqualTo(RESPOSTA);
        assertThat(lida.getResposta()).isNull();
        assertThat(lida.getVersao()).isEqualTo(1L);
    }

    @Test
    @DisplayName("T122 RQ-09 (CT-09): recusar grava também a resposta")
    void recusa() {
        SolicitacaoParticipante salva = repository.saveAndFlush(reagendamento(ids.participacao(), visitaAgendada));

        salva.recusar("Sem horário nessa semana", usuarios.getReferenceById(ids.usuario()), RESPOSTA);
        SolicitacaoParticipante lida = recarregar(salva.getId());

        assertThat(lida.getSituacao()).isEqualTo(SituacaoSolicitacao.RECUSADA);
        assertThat(lida.getResposta()).isEqualTo("Sem horário nessa semana");
        assertThat(lida.getRespondidoPor().getId()).isEqualTo(ids.usuario());
        assertThat(lida.getRespondidoEm()).isEqualTo(RESPOSTA);
    }

    @ParameterizedTest
    @EnumSource(value = SituacaoSolicitacao.class, names = {"ATENDIDA", "RECUSADA"})
    @DisplayName("T122 RQ-09 (CT-10): solicitação respondida não muda, nem ao atender nem ao recusar")
    void naoMudaSolicitacaoRespondida(SituacaoSolicitacao primeira) {
        SolicitacaoParticipante s = reagendamento(ids.participacao(), visitaAgendada);
        var autor = usuarios.getReferenceById(ids.usuario());
        if (primeira == SituacaoSolicitacao.ATENDIDA) {
            s.atender(autor, RESPOSTA);
        } else {
            s.recusar("Primeira resposta", autor, RESPOSTA);
        }
        String respostaOriginal = s.getResposta();

        assertThatThrownBy(() -> s.atender(null, RESPOSTA.plusDays(1))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> s.recusar("Outra resposta", null, RESPOSTA.plusDays(1)))
                .isInstanceOf(IllegalStateException.class);

        assertThat(s.getSituacao()).isEqualTo(primeira);
        assertThat(s.getResposta()).isEqualTo(respostaOriginal);
        assertThat(s.getRespondidoPor()).isSameAs(autor);
        assertThat(s.getRespondidoEm()).isEqualTo(RESPOSTA);
    }

    @Test
    @DisplayName("T122 RQ-01/10 (CT-11): a confirmação é gravada e limpa sem mudar a situação da visita")
    void confirmaELimpaPresenca() {
        VisitaAgendada visita = visitasAgendadas.findById(visitaAgendada).orElseThrow();
        assertThat(visita.presencaConfirmada()).isFalse();

        visita.confirmarPresenca(RESPOSTA);
        entityManager.flush();
        entityManager.clear();

        VisitaAgendada confirmada = visitasAgendadas.findById(visitaAgendada).orElseThrow();
        assertThat(confirmada.presencaConfirmada()).isTrue();
        assertThat(confirmada.getPresencaConfirmadaEm()).isEqualTo(RESPOSTA);
        assertThat(confirmada.getSituacao()).isEqualTo(SituacaoVisita.AGENDADA);

        confirmada.limparConfirmacao();
        entityManager.flush();
        entityManager.clear();

        VisitaAgendada limpa = visitasAgendadas.findById(visitaAgendada).orElseThrow();
        assertThat(limpa.presencaConfirmada()).isFalse();
        assertThat(limpa.getPresencaConfirmadaEm()).isNull();
        assertThat(limpa.getSituacao()).isEqualTo(SituacaoVisita.AGENDADA);
    }

    // ---- consultas ----

    @Test
    @DisplayName("T122 RQ-11 (CT-12): exists e findBy filtram por visita, participação, tipo e situação")
    void consultasPorVisitaEParticipacao() {
        UUID outraVisita = inserirVisita(ids, ids.outraVisita());
        UUID pendente = repository.saveAndFlush(reagendamento(ids.participacao(), visitaAgendada)).getId();

        assertThat(repository.existsByVisitaAgendadaIdAndSituacao(visitaAgendada, SituacaoSolicitacao.PENDENTE))
                .isTrue();
        assertThat(repository.existsByVisitaAgendadaIdAndSituacao(visitaAgendada, SituacaoSolicitacao.ATENDIDA))
                .isFalse();
        assertThat(repository.existsByVisitaAgendadaIdAndSituacao(outraVisita, SituacaoSolicitacao.PENDENTE))
                .isFalse();

        assertThat(repository.existsByParticipacaoIdAndTipoAndSituacao(ids.participacao(),
                TipoSolicitacao.REAGENDAMENTO, SituacaoSolicitacao.PENDENTE)).isTrue();
        assertThat(repository.existsByParticipacaoIdAndTipoAndSituacao(ids.participacao(),
                TipoSolicitacao.RETIRADA, SituacaoSolicitacao.PENDENTE)).isFalse();
        assertThat(repository.existsByParticipacaoIdAndTipoAndSituacao(ids.participacao(),
                TipoSolicitacao.REAGENDAMENTO, SituacaoSolicitacao.RECUSADA)).isFalse();
        assertThat(repository.existsByParticipacaoIdAndTipoAndSituacao(UUID.randomUUID(),
                TipoSolicitacao.REAGENDAMENTO, SituacaoSolicitacao.PENDENTE)).isFalse();

        assertThat(repository.findByVisitaAgendadaIdAndSituacao(visitaAgendada, SituacaoSolicitacao.PENDENTE))
                .extracting(SolicitacaoParticipante::getId).containsExactly(pendente);
        assertThat(repository.findByVisitaAgendadaIdAndSituacao(outraVisita, SituacaoSolicitacao.PENDENTE))
                .isEmpty();
        assertThat(repository.findByParticipacaoIdAndSituacao(ids.participacao(), SituacaoSolicitacao.PENDENTE))
                .extracting(SolicitacaoParticipante::getId).containsExactly(pendente);
        assertThat(repository.findByParticipacaoIdAndSituacao(ids.participacao(), SituacaoSolicitacao.ATENDIDA))
                .isEmpty();
    }

    @Test
    @DisplayName("T122 RQ-11 (CT-13): lista as duas espécies, das mais recentes para as mais antigas, já carregadas")
    void listaDasParticipacoes() {
        Ids segundo = CenarioVisitaAgendada.criar(jdbc);
        Ids deFora = CenarioVisitaAgendada.criar(jdbc);

        SolicitacaoParticipante antiga = reagendamento(ids.participacao(), visitaAgendada);
        SolicitacaoParticipante recente = retirada(segundo.participacao(), null);
        recente.setCriadoEm(CRIACAO.plusDays(2));
        SolicitacaoParticipante intermediaria = retirada(ids.participacao(), "Mudança de cidade");
        intermediaria.setCriadoEm(CRIACAO.plusDays(1));
        repository.saveAndFlush(antiga);
        repository.saveAndFlush(recente);
        repository.saveAndFlush(intermediaria);
        repository.saveAndFlush(retirada(deFora.participacao(), null));
        entityManager.clear();

        List<SolicitacaoParticipante> lista = repository.listarDasParticipacoes(
                List.of(ids.participacao(), segundo.participacao()));

        assertThat(lista).extracting(SolicitacaoParticipante::getId)
                .containsExactly(recente.getId(), intermediaria.getId(), antiga.getId());
        assertThat(lista).allSatisfy(s -> {
            assertThat(Hibernate.isInitialized(s.getParticipacao())).isTrue();
            assertThat(Hibernate.isInitialized(s.getParticipacao().getEstudo())).isTrue();
        });
        VisitaAgendada visita = lista.get(2).getVisitaAgendada();
        assertThat(Hibernate.isInitialized(visita)).isTrue();
        assertThat(Hibernate.isInitialized(visita.getVisitaPlanejada())).isTrue();
        assertThat(lista.get(0).getVisitaAgendada()).isNull();
    }

    @Test
    @DisplayName("T122 RQ-11 (CT-16): buscarComBloqueio encontra pelo id e devolve vazio para id inexistente")
    void buscaComBloqueio() {
        UUID id = repository.saveAndFlush(reagendamento(ids.participacao(), visitaAgendada)).getId();
        entityManager.clear();

        assertThat(repository.buscarComBloqueio(id)).get()
                .extracting(SolicitacaoParticipante::getId).isEqualTo(id);
        assertThat(repository.buscarComBloqueio(UUID.randomUUID())).isEmpty();
    }
}
