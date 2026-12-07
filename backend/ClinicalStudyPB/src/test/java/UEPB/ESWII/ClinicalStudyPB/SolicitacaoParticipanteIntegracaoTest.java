package UEPB.ESWII.ClinicalStudyPB;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.TipoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.model.SolicitacaoParticipante;
import UEPB.ESWII.ClinicalStudyPB.domain.model.VisitaAgendada;
import UEPB.ESWII.ClinicalStudyPB.service.AcessoParticipante;
import UEPB.ESWII.ClinicalStudyPB.service.ConflitoRegraException;
import UEPB.ESWII.ClinicalStudyPB.service.RecursoNaoEncontradoException;
import UEPB.ESWII.ClinicalStudyPB.service.SolicitacaoParticipanteService;
import UEPB.ESWII.ClinicalStudyPB.service.ValidacaoRegraException;
import UEPB.ESWII.ClinicalStudyPB.support.CenarioSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.support.CenarioSolicitacao.Participacao;

/**
 * T124 (RQ-T124-05 a 10): o serviço contra o banco de verdade, com as transações reais.
 *
 * <p><b>Sem {@code @Transactional} na classe</b>, de propósito: o retorno é lido <i>fora</i> da transação do serviço
 * (prova que nada fica preguiçoso, com {@code open-in-view=false}) e o desfazimento de uma falha é real, não o de um
 * teste que reverte tudo no fim. Os dados vêm do {@link CenarioSolicitacao} e são removidos a cada teste.</p>
 *
 * <p>Cada conta tem um só candidato (índice único {@code uk_candidatos_usuario}), então uma conta tem no máximo uma
 * participação; "duas participações" só existe no teste de unidade com Mockito.</p>
 */
@SpringBootTest
class SolicitacaoParticipanteIntegracaoTest {

    @Autowired
    private SolicitacaoParticipanteService servico;
    @Autowired
    private AcessoParticipante acesso;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private Clock clock;

    private CenarioSolicitacao cenario;
    private UUID estudo;
    private Participacao participacao;
    private UUID visita;

    @BeforeEach
    void preparar() {
        cenario = new CenarioSolicitacao(jdbc, clock);
        estudo = cenario.novoEstudo("EXECUCAO");
        participacao = cenario.novaParticipacao(estudo);
        visita = cenario.novaVisita(participacao, 3);
    }

    @AfterEach
    void limpar() {
        cenario.limpar();
    }

    private UUID usuario() {
        return participacao.conta().id();
    }

    private static String codigoDe(Throwable t) {
        if (t instanceof ConflitoRegraException c) {
            return c.getCodigo();
        }
        if (t instanceof ValidacaoRegraException v) {
            return v.getCodigo();
        }
        return t.getClass().getSimpleName();
    }

    /** Estado do banco que uma ação recusada não pode alterar. */
    private record Retrato(Map<String, Object> linhaDaVisita, int solicitacoesDaVisita, int solicitacoesDaParticipacao) {
    }

    private Retrato retrato() {
        return new Retrato(cenario.linhaDaVisita(visita), cenario.contarSolicitacoesDaVisita(visita),
                cenario.contarSolicitacoesDaParticipacao(participacao.id()));
    }

    // ---------------------------------------------------------------------------------------------------------
    // CT-21: projeção e isolamento entre contas
    // ---------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T124 RQ-05 (CT-21): só a conta dona encontra a visita; outra conta com visitas, conta sem participação e id inexistente dão o mesmo 404")
    void soADonaEncontraAVisita() {
        Participacao outra = cenario.novaParticipacao(estudo);
        UUID visitaDaOutra = cenario.novaVisita(outra, 4);
        UUID contaSemParticipacao = cenario.novaConta().id();

        var ids = acesso.idsDaVisita(usuario(), visita);
        assertThat(ids.getVisitaAgendadaId()).isEqualTo(visita);
        assertThat(ids.getParticipacaoId()).isEqualTo(participacao.id());
        assertThat(acesso.idsDaVisita(outra.conta().id(), visitaDaOutra).getVisitaAgendadaId())
                .isEqualTo(visitaDaOutra);

        assertThatThrownBy(() -> acesso.idsDaVisita(outra.conta().id(), visita))
                .isInstanceOf(RecursoNaoEncontradoException.class)
                .hasMessage("Visita agendada não encontrada: " + visita);
        assertThatThrownBy(() -> acesso.idsDaVisita(usuario(), visitaDaOutra))
                .isInstanceOf(RecursoNaoEncontradoException.class);
        assertThatThrownBy(() -> acesso.idsDaVisita(contaSemParticipacao, visita))
                .isInstanceOf(RecursoNaoEncontradoException.class);
        UUID inexistente = UUID.randomUUID();
        assertThatThrownBy(() -> acesso.idsDaVisita(usuario(), inexistente))
                .isInstanceOf(RecursoNaoEncontradoException.class)
                .hasMessage("Visita agendada não encontrada: " + inexistente);
    }

    @Test
    @DisplayName("T124 RQ-05 (CT-21): as ações de uma conta sobre a visita de outra dão 404 e não alteram nada")
    void acaoSobreVisitaDeOutraContaDa404() {
        Participacao outra = cenario.novaParticipacao(estudo);
        Retrato antes = retrato();

        assertThatThrownBy(() -> servico.confirmarPresenca(outra.conta().id(), visita))
                .isInstanceOf(RecursoNaoEncontradoException.class);
        assertThatThrownBy(() -> servico.pedirReagendamento(outra.conta().id(), visita, "Motivo qualquer", null))
                .isInstanceOf(RecursoNaoEncontradoException.class);

        assertThat(retrato()).isEqualTo(antes);
        assertThat(cenario.contarSolicitacoesDaParticipacao(outra.id())).isZero();
    }

    // ---------------------------------------------------------------------------------------------------------
    // CT-22 e CT-23: confirmar
    // ---------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T124 RQ-06 (CT-22): confirmar persiste a hora e o autor, incrementa a versão e não muda situação nem data")
    void confirmarPersiste() {
        Map<String, Object> antes = cenario.linhaDaVisita(visita);
        LocalDateTime antesDaChamada = LocalDateTime.now(clock);

        servico.confirmarPresenca(usuario(), visita);

        Map<String, Object> depois = cenario.linhaDaVisita(visita);
        LocalDateTime confirmadaEm = ((Timestamp) depois.get("presenca_confirmada_em")).toLocalDateTime();
        // O banco persiste TIMESTAMP com precisão de microssegundos (6 dígitos), podendo arredondar os nanossegundos.
        assertThat(confirmadaEm).isBetween(
                antesDaChamada.truncatedTo(ChronoUnit.MICROS),
                LocalDateTime.now(clock).truncatedTo(ChronoUnit.MICROS).plus(1, ChronoUnit.MICROS));
        assertThat(depois.get("situacao")).isEqualTo(antes.get("situacao")).isEqualTo("AGENDADA");
        assertThat(depois.get("data_hora_agendada")).isEqualTo(antes.get("data_hora_agendada"));
        assertThat(((Number) depois.get("versao")).longValue()).isEqualTo(((Number) antes.get("versao")).longValue() + 1);
        assertThat(depois.get("alterado_por_id").toString()).isEqualTo(usuario().toString());
        assertThat(((Timestamp) depois.get("alterado_em")).toLocalDateTime()).isEqualTo(confirmadaEm);
    }

    @Test
    @DisplayName("T124 RQ-06 (CT-22): a segunda confirmação dá 409 PRESENCA_JA_CONFIRMADA e mantém a primeira hora")
    void segundaConfirmacaoMantemAPrimeira() {
        servico.confirmarPresenca(usuario(), visita);
        Map<String, Object> aposAPrimeira = cenario.linhaDaVisita(visita);

        assertThatThrownBy(() -> servico.confirmarPresenca(usuario(), visita))
                .isInstanceOf(ConflitoRegraException.class)
                .extracting(e -> codigoDe(e)).isEqualTo("PRESENCA_JA_CONFIRMADA");

        assertThat(cenario.linhaDaVisita(visita)).isEqualTo(aposAPrimeira);
    }

    @Test
    @DisplayName("T124 RQ-10 (CT-23): o retorno de confirmar é legível fora da transação (sem LazyInitializationException)")
    void retornoDaConfirmacaoEstaInicializado() {
        VisitaAgendada resposta = servico.confirmarPresenca(usuario(), visita);

        assertThat(resposta.getParticipacao().getEstudo().getTitulo()).startsWith("Cenario T124");
        assertThat(resposta.getParticipacao().getEstudo().getStatus().name()).isEqualTo("EXECUCAO");
        assertThat(resposta.getVisitaPlanejada().getNome()).startsWith("Visita T124");
        assertThat(resposta.presencaConfirmada()).isTrue();
    }

    // ---------------------------------------------------------------------------------------------------------
    // CT-24 e CT-28: pedir
    // ---------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T124 RQ-07 (CT-24): pedir cria uma linha PENDENTE e deixa a linha da visita idêntica, inclusive a versão")
    void pedirNaoTocaNaLinhaDaVisita() {
        Map<String, Object> antes = cenario.linhaDaVisita(visita);
        LocalDate preferida = LocalDate.now(clock).plusDays(7);

        SolicitacaoParticipante pedido = servico.pedirReagendamento(usuario(), visita, "  Consulta médica  ", preferida);

        assertThat(cenario.linhaDaVisita(visita)).isEqualTo(antes);
        Map<String, Object> linha = jdbc.queryForMap(
                "SELECT * FROM solicitacoes_participante WHERE id = CAST(? AS UUID)", pedido.getId().toString());
        assertThat(linha.get("tipo")).isEqualTo("REAGENDAMENTO");
        assertThat(linha.get("situacao")).isEqualTo("PENDENTE");
        assertThat(linha.get("motivo")).isEqualTo("Consulta médica");
        assertThat(linha.get("data_preferida")).isEqualTo(java.sql.Date.valueOf(preferida));
        assertThat(linha.get("visita_agendada_id").toString()).isEqualTo(visita.toString());
        assertThat(linha.get("participacao_id").toString()).isEqualTo(participacao.id().toString());
        assertThat(linha.get("respondido_em")).isNull();
        assertThat(cenario.contarSolicitacoesDaVisita(visita)).isEqualTo(1);
    }

    @Test
    @DisplayName("T124 RQ-10 (CT-23): o retorno de pedir é legível fora da transação")
    void retornoDoPedidoEstaInicializado() {
        SolicitacaoParticipante pedido = servico.pedirReagendamento(usuario(), visita, "Motivo válido", null);

        assertThat(pedido.getParticipacao().getEstudo().getTitulo()).startsWith("Cenario T124");
        assertThat(pedido.getVisitaAgendada().getVisitaPlanejada().getNome()).startsWith("Visita T124");
        assertThat(pedido.getId()).isNotNull();
        assertThat(pedido.getVersao()).isNotNull();
    }

    @Test
    @DisplayName("T124 RQ-07: um segundo pedido na mesma visita dá 409 PEDIDO_REAGENDAMENTO_PENDENTE e não cria outra linha")
    void segundoPedidoNaMesmaVisita() {
        servico.pedirReagendamento(usuario(), visita, "Primeiro motivo", null);

        assertThatThrownBy(() -> servico.pedirReagendamento(usuario(), visita, "Segundo motivo", null))
                .isInstanceOf(ConflitoRegraException.class)
                .extracting(e -> codigoDe(e)).isEqualTo("PEDIDO_REAGENDAMENTO_PENDENTE");

        assertThat(cenario.contarSolicitacoesDaVisita(visita)).isEqualTo(1);
    }

    @Test
    @DisplayName("T124 RQ-07: o limite de um pedido pendente é por visita; outra visita da mesma participação aceita o seu")
    void pedidoPendenteEPorVisita() {
        UUID outraVisita = cenario.novaVisita(participacao, 5);
        servico.pedirReagendamento(usuario(), visita, "Primeiro motivo", null);

        servico.pedirReagendamento(usuario(), outraVisita, "Segundo motivo", null);

        assertThat(cenario.contarSolicitacoesDaParticipacao(participacao.id())).isEqualTo(2);
    }

    @ParameterizedTest(name = "pedido {0} na visita")
    @ValueSource(strings = { "ATENDIDA", "RECUSADA" })
    @DisplayName("T124 RQ-07 (CT-28): pedido já respondido (ATENDIDA ou RECUSADA) não impede um novo pedido")
    void pedidoRespondidoNaoImpedeNovoPedido(String situacao) {
        cenario.novaSolicitacao(participacao, "REAGENDAMENTO", visita, situacao);

        SolicitacaoParticipante novo = servico.pedirReagendamento(usuario(), visita, "Novo motivo", null);

        assertThat(novo.getSituacao()).isEqualTo(SituacaoSolicitacao.PENDENTE);
        assertThat(cenario.contarSolicitacoesDaVisita(visita)).isEqualTo(2);
    }

    @Test
    @DisplayName("T124 RQ-07: pedido pendente de outra conta, em outra visita, não bloqueia o pedido desta")
    void pedidoDeOutraContaNaoBloqueia() {
        Participacao outra = cenario.novaParticipacao(estudo);
        UUID visitaDaOutra = cenario.novaVisita(outra, 4);
        servico.pedirReagendamento(outra.conta().id(), visitaDaOutra, "Motivo da outra", null);

        servico.pedirReagendamento(usuario(), visita, "Motivo desta", null);

        assertThat(cenario.contarSolicitacoesDaVisita(visita)).isEqualTo(1);
        assertThat(cenario.contarSolicitacoesDaVisita(visitaDaOutra)).isEqualTo(1);
    }

    // ---------------------------------------------------------------------------------------------------------
    // CT-25: retirada pendente por SQL
    // ---------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T124 RQ-09 (CT-25): retirada pendente (inserida por SQL) dá 409 RETIRADA_PENDENTE nas duas ações e nada muda")
    void retiradaPendentePorSql() {
        cenario.novaSolicitacao(participacao, "RETIRADA", null, "PENDENTE");
        Retrato antes = retrato();

        assertThatThrownBy(() -> servico.confirmarPresenca(usuario(), visita))
                .extracting(e -> codigoDe(e)).isEqualTo("RETIRADA_PENDENTE");
        assertThatThrownBy(() -> servico.pedirReagendamento(usuario(), visita, "Motivo válido", null))
                .extracting(e -> codigoDe(e)).isEqualTo("RETIRADA_PENDENTE");

        assertThat(retrato()).isEqualTo(antes);
    }

    @Test
    @DisplayName("T124 RQ-09 (CT-25): retirada já atendida não bloqueia mais (só a pendente conta)")
    void retiradaAtendidaNaoBloqueia() {
        cenario.novaSolicitacao(participacao, "RETIRADA", null, "ATENDIDA");

        assertThat(servico.confirmarPresenca(usuario(), visita).presencaConfirmada()).isTrue();
    }

    // ---------------------------------------------------------------------------------------------------------
    // CT-26: falhas contra o banco real
    // ---------------------------------------------------------------------------------------------------------

    private void recusadaSemAlterarNada(Runnable acao, String codigoEsperado) {
        Retrato antes = retrato();

        assertThatThrownBy(acao::run).extracting(e -> codigoDe(e)).isEqualTo(codigoEsperado);

        assertThat(retrato()).as("estado do banco depois da falha " + codigoEsperado).isEqualTo(antes);
    }

    @Test
    @DisplayName("T124 RQ-01/02 (CT-26): visita cancelada, passada ou de estudo encerrado recusa as duas ações sem alterar o banco")
    void falhasDeEstadoNaoAlteramOBanco() {
        UUID cancelada = cenario.novaVisita(participacao, LocalDateTime.now(clock).plusDays(2), "CANCELADA");
        UUID passada = cenario.novaVisita(participacao, LocalDateTime.now(clock).minusHours(2), "AGENDADA");

        for (UUID alvo : List.of(cancelada, passada)) {
            Map<String, Object> antes = cenario.linhaDaVisita(alvo);
            assertThatThrownBy(() -> servico.confirmarPresenca(usuario(), alvo)).isInstanceOf(ConflitoRegraException.class);
            assertThatThrownBy(() -> servico.pedirReagendamento(usuario(), alvo, "Motivo válido", null))
                    .isInstanceOf(ConflitoRegraException.class);
            assertThat(cenario.linhaDaVisita(alvo)).isEqualTo(antes);
            assertThat(cenario.contarSolicitacoesDaVisita(alvo)).isZero();
        }

        cenario.mudarStatusDoEstudo(estudo, "ENCERRADO");
        recusadaSemAlterarNada(() -> servico.confirmarPresenca(usuario(), visita),
                "ESTUDO_FORA_DE_RECRUTAMENTO_OU_EXECUCAO");
        recusadaSemAlterarNada(() -> servico.pedirReagendamento(usuario(), visita, "Motivo válido", null),
                "ESTUDO_FORA_DE_RECRUTAMENTO_OU_EXECUCAO");
    }

    @Test
    @DisplayName("T124 RQ-01/02 (CT-26): participante retirado recusa as duas ações sem alterar o banco")
    void participanteRetiradoNaoAlteraOBanco() {
        jdbc.update("UPDATE participacoes SET situacao = 'RETIRADO' WHERE id = CAST(? AS UUID)",
                participacao.id().toString());

        recusadaSemAlterarNada(() -> servico.confirmarPresenca(usuario(), visita), "PARTICIPANTE_RETIRADO");
        recusadaSemAlterarNada(() -> servico.pedirReagendamento(usuario(), visita, "Motivo válido", null),
                "PARTICIPANTE_RETIRADO");
    }

    @Test
    @DisplayName("T124 RQ-02 (CT-26): motivo curto ou longo e data no passado dão 400 sem criar linha")
    void dadosInvalidosNaoCriamLinha() {
        recusadaSemAlterarNada(() -> servico.pedirReagendamento(usuario(), visita, "abc", null), "MOTIVO_OBRIGATORIO");
        recusadaSemAlterarNada(() -> servico.pedirReagendamento(usuario(), visita, "a".repeat(501), null),
                "VALIDACAO_CAMPOS");
        recusadaSemAlterarNada(
                () -> servico.pedirReagendamento(usuario(), visita, "Motivo válido", LocalDate.now(clock).minusDays(1)),
                "DATA_PREFERIDA_NO_PASSADO");
    }

    @Test
    @DisplayName("T124 RQ-02 (CT-26, D2): motivo de 500 caracteres cabe na coluna; o de 501 nunca chega ao banco")
    void motivoNoLimiteDaColuna() {
        SolicitacaoParticipante pedido = servico.pedirReagendamento(usuario(), visita, "a".repeat(500), null);

        assertThat(pedido.getMotivo()).hasSize(500);
        assertThat(jdbc.queryForObject("SELECT LENGTH(motivo) FROM solicitacoes_participante WHERE id = CAST(? AS UUID)",
                Integer.class, pedido.getId().toString())).isEqualTo(500);
    }

    @Test
    @DisplayName("T124 RQ-02: data preferida de hoje é aceita (a fronteira é 'antes de hoje')")
    void dataPreferidaDeHojeEAceita() {
        SolicitacaoParticipante pedido = servico.pedirReagendamento(usuario(), visita, "Motivo válido",
                LocalDate.now(clock));

        assertThat(pedido.getDataPreferida()).isEqualTo(LocalDate.now(clock));
    }

    // ---------------------------------------------------------------------------------------------------------
    // CT-27: listar
    // ---------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T124 RQ-08 (CT-27): listar traz os dois tipos, do mais recente ao mais antigo, e nada de outra conta")
    void listarDaConta() {
        UUID outraVisita = cenario.novaVisita(participacao, 6);
        UUID antiga = cenario.novaSolicitacao(participacao, "REAGENDAMENTO", visita, "RECUSADA");
        UUID retirada = cenario.novaSolicitacao(participacao, "RETIRADA", null, "PENDENTE");
        UUID recente = cenario.novaSolicitacao(participacao, "REAGENDAMENTO", outraVisita, "PENDENTE");
        LocalDateTime base = LocalDateTime.now(clock).minusDays(5);
        cenario.definirCriacao(antiga, base);
        cenario.definirCriacao(retirada, base.plusDays(1));
        cenario.definirCriacao(recente, base.plusDays(2));

        Participacao outra = cenario.novaParticipacao(estudo);
        cenario.novaSolicitacao(outra, "REAGENDAMENTO", cenario.novaVisita(outra, 4), "PENDENTE");

        List<SolicitacaoParticipante> lista = servico.listar(usuario());

        assertThat(lista).extracting(SolicitacaoParticipante::getId).containsExactly(recente, retirada, antiga);
        // Tudo legível fora da transação, inclusive a retirada, que não tem visita
        assertThat(lista).allSatisfy(s -> assertThat(s.getParticipacao().getEstudo().getTitulo()).isNotBlank());
        assertThat(lista.get(0).getVisitaAgendada().getVisitaPlanejada().getNome()).startsWith("Visita T124");
        assertThat(lista.get(1).getTipo()).isEqualTo(TipoSolicitacao.RETIRADA);
        assertThat(lista.get(1).getVisitaAgendada()).isNull();
    }

    @Test
    @DisplayName("T124 RQ-08 (CT-19/27): conta sem participação e conta sem pedidos recebem lista vazia")
    void listarVazia() {
        assertThat(servico.listar(cenario.novaConta().id())).isEmpty();
        assertThat(servico.listar(usuario())).isEmpty();
        assertThat(servico.listar(null)).isEmpty();
    }

    // ---------------------------------------------------------------------------------------------------------
    // T136 (RF20): pedido de retirada contra o banco, com as transações reais
    // ---------------------------------------------------------------------------------------------------------

    private List<Map<String, Object>> pedidosDeRetirada() {
        return jdbc.queryForList("SELECT tipo, situacao, visita_agendada_id, motivo, data_preferida "
                + "FROM solicitacoes_participante WHERE participacao_id = CAST(? AS UUID) AND tipo = 'RETIRADA'",
                participacao.id().toString());
    }

    private String situacaoDaParticipacao(UUID id) {
        return jdbc.queryForObject("SELECT situacao FROM participacoes WHERE id = CAST(? AS UUID)", String.class,
                id.toString());
    }

    @Test
    @DisplayName("T136 RQ-01/04/06 (CT-30): o pedido de retirada grava PENDENTE sem visita e não muda participação, visitas nem reagendamentos")
    void pedirRetiradaGravaSemMudarNada() {
        servico.pedirReagendamento(usuario(), visita, "Consulta no mesmo horário", null);
        Retrato antes = retrato();

        SolicitacaoParticipante pedido = servico.pedirRetirada(usuario(), estudo, true, "  Mudança de cidade  ");

        assertThat(pedido.getTipo()).isEqualTo(TipoSolicitacao.RETIRADA);
        assertThat(pedido.getSituacao()).isEqualTo(SituacaoSolicitacao.PENDENTE);
        assertThat(pedidosDeRetirada()).singleElement().satisfies(linha -> {
            assertThat(linha.get("situacao")).isEqualTo("PENDENTE");
            assertThat(linha.get("visita_agendada_id")).isNull();
            assertThat(linha.get("motivo")).isEqualTo("Mudança de cidade");
            assertThat(linha.get("data_preferida")).isNull();
        });
        assertThat(situacaoDaParticipacao(participacao.id())).isEqualTo("ATIVO");
        assertThat(cenario.linhaDaVisita(visita)).isEqualTo(antes.linhaDaVisita());
        // o reagendamento que já estava pendente continua pendente
        assertThat(jdbc.queryForObject("SELECT situacao FROM solicitacoes_participante "
                + "WHERE visita_agendada_id = CAST(? AS UUID)", String.class, visita.toString())).isEqualTo("PENDENTE");
        assertThat(servico.listar(usuario())).extracting(SolicitacaoParticipante::getTipo)
                .containsExactlyInAnyOrder(TipoSolicitacao.RETIRADA, TipoSolicitacao.REAGENDAMENTO);
    }

    @Test
    @DisplayName("T136 RQ-03: motivo ausente fica nulo no banco (a retirada não exige justificativa)")
    void pedirRetiradaSemMotivo() {
        servico.pedirRetirada(usuario(), estudo, true, "   ");

        assertThat(pedidosDeRetirada()).singleElement().satisfies(linha -> assertThat(linha.get("motivo")).isNull());
    }

    @Test
    @DisplayName("T136 RQ-02/05 (CT-31): o segundo pedido dá PEDIDO_RETIRADA_PENDENTE, não grava e o RF19 passa a dar RETIRADA_PENDENTE")
    void segundoPedidoEBloqueioDoRf19() {
        servico.pedirRetirada(usuario(), estudo, true, null);

        assertThatThrownBy(() -> servico.pedirRetirada(usuario(), estudo, true, null))
                .isInstanceOf(ConflitoRegraException.class)
                .extracting(e -> codigoDe(e)).isEqualTo("PEDIDO_RETIRADA_PENDENTE");
        assertThat(pedidosDeRetirada()).hasSize(1);

        assertThatThrownBy(() -> servico.confirmarPresenca(usuario(), visita))
                .extracting(e -> codigoDe(e)).isEqualTo("RETIRADA_PENDENTE");
        assertThatThrownBy(() -> servico.pedirReagendamento(usuario(), visita, "Consulta no mesmo horário", null))
                .extracting(e -> codigoDe(e)).isEqualTo("RETIRADA_PENDENTE");
    }

    @Test
    @DisplayName("T136 RQ-02 (CT-32): sem ciência, estudo encerrado e participação retirada não gravam nada")
    void pedidosRecusadosNaoGravam() {
        assertThatThrownBy(() -> servico.pedirRetirada(usuario(), estudo, false, null))
                .extracting(e -> codigoDe(e)).isEqualTo("CIENCIA_OBRIGATORIA");
        assertThat(pedidosDeRetirada()).isEmpty();

        cenario.mudarStatusDoEstudo(estudo, "ENCERRADO");
        assertThatThrownBy(() -> servico.pedirRetirada(usuario(), estudo, true, null))
                .extracting(e -> codigoDe(e)).isEqualTo("ESTUDO_ENCERRADO");
        assertThat(pedidosDeRetirada()).isEmpty();

        cenario.mudarStatusDoEstudo(estudo, "EXECUCAO");
        UUID estudoDaRetirada = cenario.novoEstudo("EXECUCAO");
        Participacao retirada = cenario.novaParticipacao(estudoDaRetirada, cenario.novaConta(), "RETIRADO");
        assertThatThrownBy(() -> servico.pedirRetirada(retirada.conta().id(), estudoDaRetirada, true, null))
                .extracting(e -> codigoDe(e)).isEqualTo("PARTICIPANTE_JA_RETIRADO");
        assertThat(cenario.contarSolicitacoesDaParticipacao(retirada.id())).isZero();
    }

    @Test
    @DisplayName("T136 RQ-01 (CT-33): estudo de outra conta, conta sem participação e estudo inexistente dão o mesmo 404")
    void estudoDeOutraContaDa404() {
        UUID outroEstudo = cenario.novoEstudo("EXECUCAO");
        Participacao outra = cenario.novaParticipacao(outroEstudo);

        assertThat(acesso.idDaParticipacaoNoEstudo(usuario(), estudo)).isEqualTo(participacao.id());
        assertThat(acesso.idDaParticipacaoNoEstudo(outra.conta().id(), outroEstudo)).isEqualTo(outra.id());

        assertThatThrownBy(() -> servico.pedirRetirada(usuario(), outroEstudo, true, null))
                .isInstanceOf(RecursoNaoEncontradoException.class);
        assertThatThrownBy(() -> servico.pedirRetirada(cenario.novaConta().id(), estudo, true, null))
                .isInstanceOf(RecursoNaoEncontradoException.class);
        assertThatThrownBy(() -> servico.pedirRetirada(usuario(), UUID.randomUUID(), true, null))
                .isInstanceOf(RecursoNaoEncontradoException.class);
        assertThat(cenario.contarSolicitacoesDaParticipacao(outra.id())).isZero();
        assertThat(pedidosDeRetirada()).isEmpty();
    }
}
