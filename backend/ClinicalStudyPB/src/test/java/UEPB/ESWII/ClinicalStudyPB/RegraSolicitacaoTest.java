package UEPB.ESWII.ClinicalStudyPB;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoVisita;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.StatusEstudo;
import UEPB.ESWII.ClinicalStudyPB.domain.model.VisitaAgendada;
import UEPB.ESWII.ClinicalStudyPB.domain.regra.MaquinaEstadosVisita;
import UEPB.ESWII.ClinicalStudyPB.domain.regra.RegraSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.service.ConflitoRegraException;
import UEPB.ESWII.ClinicalStudyPB.service.DesfechoVisitaService;
import UEPB.ESWII.ClinicalStudyPB.service.RetiradaService;
import UEPB.ESWII.ClinicalStudyPB.service.ValidacaoRegraException;

/**
 * T124 (RQ-T124-01 a 04): teste de unidade da {@link RegraSolicitacao}. Sem Spring, sem banco e com o instante fixo.
 *
 * <p>Estratégia: um impedimento por vez (cada teste viola só uma regra, o que também pega argumentos trocados), a
 * ordem pela violação de tudo e correção de um item por vez, e a equivalência entre {@code pode...} e
 * {@code validar...} em todas as combinações.</p>
 */
class RegraSolicitacaoTest {

    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 12, 1, 10, 0);
    private static final LocalDate HOJE = AGORA.toLocalDate();
    private static final String MOTIVO = "Consulta no mesmo horário";

    // ---------------------------------------------------------------------------------------------------------
    // Montagem
    // ---------------------------------------------------------------------------------------------------------

    private static VisitaAgendada visita(SituacaoVisita situacao, LocalDateTime dataHora, boolean confirmada) {
        VisitaAgendada v = new VisitaAgendada();
        v.setSituacao(situacao);
        v.setDataHoraAgendada(dataHora);
        if (confirmada) {
            v.confirmarPresenca(AGORA.minusDays(1));
        }
        return v;
    }

    private static VisitaAgendada visitaValida() {
        return visita(SituacaoVisita.AGENDADA, AGORA.plusDays(1), false);
    }

    /** O estado de uma chamada: tudo válido, e cada teste altera só o que quer violar. */
    private record Entrada(VisitaAgendada visita, StatusEstudo estudo, boolean retirado, boolean retiradaPendente,
            LocalDateTime agora, boolean pedidoPendente, String motivo, LocalDate dataPreferida) {

        static Entrada valida() {
            return new Entrada(visitaValida(), StatusEstudo.EXECUCAO, false, false, AGORA, false, MOTIVO, null);
        }

        Entrada comVisita(VisitaAgendada v) {
            return new Entrada(v, estudo, retirado, retiradaPendente, agora, pedidoPendente, motivo, dataPreferida);
        }

        Entrada comEstudo(StatusEstudo e) {
            return new Entrada(visita, e, retirado, retiradaPendente, agora, pedidoPendente, motivo, dataPreferida);
        }

        Entrada comRetirado(boolean r) {
            return new Entrada(visita, estudo, r, retiradaPendente, agora, pedidoPendente, motivo, dataPreferida);
        }

        Entrada comRetiradaPendente(boolean r) {
            return new Entrada(visita, estudo, retirado, r, agora, pedidoPendente, motivo, dataPreferida);
        }

        Entrada comAgora(LocalDateTime a) {
            return new Entrada(visita, estudo, retirado, retiradaPendente, a, pedidoPendente, motivo, dataPreferida);
        }

        Entrada comPedidoPendente(boolean p) {
            return new Entrada(visita, estudo, retirado, retiradaPendente, agora, p, motivo, dataPreferida);
        }

        Entrada comMotivo(String m) {
            return new Entrada(visita, estudo, retirado, retiradaPendente, agora, pedidoPendente, m, dataPreferida);
        }

        Entrada comDataPreferida(LocalDate d) {
            return new Entrada(visita, estudo, retirado, retiradaPendente, agora, pedidoPendente, motivo, d);
        }

        void validarConfirmacao() {
            RegraSolicitacao.validarConfirmacao(visita, estudo, retirado, retiradaPendente, agora);
        }

        boolean podeConfirmar() {
            return RegraSolicitacao.podeConfirmar(visita, estudo, retirado, retiradaPendente, agora);
        }

        String validarPedido() {
            return RegraSolicitacao.validarPedidoReagendamento(visita, estudo, retirado, retiradaPendente, agora,
                    pedidoPendente, motivo, dataPreferida, agora.toLocalDate());
        }

        boolean podePedir() {
            return RegraSolicitacao.podePedirReagendamento(visita, estudo, retirado, retiradaPendente, agora,
                    pedidoPendente);
        }
    }

    /** Código lançado pela confirmação, ou {@code null} se ela é aceita. */
    private static String codigoDaConfirmacao(Entrada e) {
        try {
            e.validarConfirmacao();
            return null;
        } catch (ConflitoRegraException ex) {
            return ex.getCodigo();
        }
    }

    /** Código lançado pelo pedido (409 ou 400), ou {@code null} se ele é aceito. */
    private static String codigoDoPedido(Entrada e) {
        try {
            e.validarPedido();
            return null;
        } catch (ConflitoRegraException ex) {
            return ex.getCodigo();
        } catch (ValidacaoRegraException ex) {
            return ex.getCodigo();
        }
    }

    // ---------------------------------------------------------------------------------------------------------
    // CT-01: caso válido
    // ---------------------------------------------------------------------------------------------------------

    @ParameterizedTest(name = "estudo em {0}")
    @EnumSource(value = StatusEstudo.class, names = { "RECRUTAMENTO", "EXECUCAO" })
    @DisplayName("T124 RQ-01/02/03 (CT-01): visita futura, participação ativa e estudo em recrutamento ou execução são aceitos")
    void casoValidoEAceito(StatusEstudo estudo) {
        Entrada e = Entrada.valida().comEstudo(estudo);

        assertThatCode(e::validarConfirmacao).doesNotThrowAnyException();
        assertThat(e.podeConfirmar()).isTrue();
        assertThat(e.validarPedido()).isEqualTo(MOTIVO);
        assertThat(e.podePedir()).isTrue();
    }

    // ---------------------------------------------------------------------------------------------------------
    // CT-02: um impedimento por vez, nas duas operações
    // ---------------------------------------------------------------------------------------------------------

    private record Impedimento(String codigo, Entrada entrada) {
        @Override
        public String toString() {
            return codigo;
        }
    }

    private static Stream<Impedimento> impedimentosComuns() {
        Stream.Builder<Impedimento> b = Stream.builder();
        for (SituacaoVisita s : SituacaoVisita.values()) {
            if (s != SituacaoVisita.AGENDADA) {
                b.add(new Impedimento("VISITA_NAO_ESTA_AGENDADA",
                        Entrada.valida().comVisita(visita(s, AGORA.plusDays(1), false))));
            }
        }
        b.add(new Impedimento("VISITA_JA_OCORREU",
                Entrada.valida().comVisita(visita(SituacaoVisita.AGENDADA, AGORA.minusMinutes(1), false))));
        b.add(new Impedimento("VISITA_JA_OCORREU",
                Entrada.valida().comVisita(visita(SituacaoVisita.AGENDADA, AGORA, false))));
        b.add(new Impedimento("VISITA_JA_OCORREU",
                Entrada.valida().comVisita(visita(SituacaoVisita.AGENDADA, AGORA.minusDays(30), false))));
        b.add(new Impedimento("ESTUDO_FORA_DE_RECRUTAMENTO_OU_EXECUCAO",
                Entrada.valida().comEstudo(StatusEstudo.PLANEJAMENTO)));
        b.add(new Impedimento("ESTUDO_FORA_DE_RECRUTAMENTO_OU_EXECUCAO",
                Entrada.valida().comEstudo(StatusEstudo.ENCERRADO)));
        b.add(new Impedimento("ESTUDO_FORA_DE_RECRUTAMENTO_OU_EXECUCAO", Entrada.valida().comEstudo(null)));
        b.add(new Impedimento("PARTICIPANTE_RETIRADO", Entrada.valida().comRetirado(true)));
        b.add(new Impedimento("RETIRADA_PENDENTE", Entrada.valida().comRetiradaPendente(true)));
        return b.build();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("impedimentosComuns")
    @DisplayName("T124 RQ-01 (CT-02): cada impedimento comum recusa a confirmação com o próprio código (409)")
    void impedimentoComumRecusaAConfirmacao(Impedimento imp) {
        assertThatThrownBy(imp.entrada()::validarConfirmacao)
                .isInstanceOf(ConflitoRegraException.class)
                .extracting(ex -> ((ConflitoRegraException) ex).getCodigo()).isEqualTo(imp.codigo());
        assertThat(imp.entrada().podeConfirmar()).isFalse();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("impedimentosComuns")
    @DisplayName("T124 RQ-02 (CT-02): cada impedimento comum recusa o pedido de reagendamento com o próprio código (409)")
    void impedimentoComumRecusaOPedido(Impedimento imp) {
        assertThatThrownBy(imp.entrada()::validarPedido)
                .isInstanceOf(ConflitoRegraException.class)
                .extracting(ex -> ((ConflitoRegraException) ex).getCodigo()).isEqualTo(imp.codigo());
        assertThat(imp.entrada().podePedir()).isFalse();
    }

    @Test
    @DisplayName("T124 RQ-01 (CT-02): um minuto no futuro ainda é aceito, e no instante exato já não é")
    void fronteiraDoHorarioDaVisita() {
        Entrada nomeMinuto = Entrada.valida().comVisita(visita(SituacaoVisita.AGENDADA, AGORA.plusMinutes(1), false));
        assertThat(nomeMinuto.podeConfirmar()).isTrue();
        assertThat(nomeMinuto.podePedir()).isTrue();

        Entrada noInstante = Entrada.valida().comVisita(visita(SituacaoVisita.AGENDADA, AGORA, false));
        assertThat(noInstante.podeConfirmar()).isFalse();
        assertThat(noInstante.podePedir()).isFalse();
    }

    @Test
    @DisplayName("T124 RQ-01 (CT-02): o instante vem do parâmetro; o mesmo horário é futuro ou passado conforme o 'agora'")
    void oInstanteVemPorParametro() {
        VisitaAgendada v = visita(SituacaoVisita.AGENDADA, AGORA.plusHours(2), false);
        assertThat(Entrada.valida().comVisita(v).comAgora(AGORA).podeConfirmar()).isTrue();
        assertThat(Entrada.valida().comVisita(v).comAgora(AGORA.plusHours(3)).podeConfirmar()).isFalse();
    }

    // ---------------------------------------------------------------------------------------------------------
    // CT-03: impedimentos de cada operação
    // ---------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T124 RQ-01 (CT-03): presença já confirmada recusa só a confirmação (409 PRESENCA_JA_CONFIRMADA)")
    void presencaJaConfirmadaRecusaSoAConfirmacao() {
        Entrada e = Entrada.valida().comVisita(visita(SituacaoVisita.AGENDADA, AGORA.plusDays(1), true));

        assertThat(codigoDaConfirmacao(e)).isEqualTo("PRESENCA_JA_CONFIRMADA");
        assertThat(e.podeConfirmar()).isFalse();
        // A confirmação não impede o pedido: o participante pode confirmar e depois pedir outra data
        assertThat(codigoDoPedido(e)).isNull();
        assertThat(e.podePedir()).isTrue();
    }

    @Test
    @DisplayName("T124 RQ-02 (CT-03): pedido pendente recusa só o pedido (409 PEDIDO_REAGENDAMENTO_PENDENTE)")
    void pedidoPendenteRecusaSoOPedido() {
        Entrada e = Entrada.valida().comPedidoPendente(true);

        assertThat(codigoDoPedido(e)).isEqualTo("PEDIDO_REAGENDAMENTO_PENDENTE");
        assertThat(e.podePedir()).isFalse();
        // Um pedido pendente não impede confirmar a presença
        assertThat(codigoDaConfirmacao(e)).isNull();
        assertThat(e.podeConfirmar()).isTrue();
    }

    // ---------------------------------------------------------------------------------------------------------
    // CT-04: ordem
    // ---------------------------------------------------------------------------------------------------------

    /** Tudo violado ao mesmo tempo, na confirmação (seis impedimentos possíveis). */
    private static Entrada tudoViolado() {
        return new Entrada(visita(SituacaoVisita.CANCELADA, AGORA.minusDays(1), true), StatusEstudo.ENCERRADO, true,
                true, AGORA, true, "abc", HOJE.minusDays(1));
    }

    @Test
    @DisplayName("T124 RQ-01 (CT-04): com tudo violado, a confirmação percorre os 6 códigos na ordem das convenções")
    void ordemDaConfirmacao() {
        List<String> observados = new ArrayList<>();
        Entrada e = tudoViolado();

        observados.add(codigoDaConfirmacao(e));
        e = e.comVisita(visita(SituacaoVisita.AGENDADA, AGORA.minusDays(1), true));          // corrige a situação
        observados.add(codigoDaConfirmacao(e));
        e = e.comVisita(visita(SituacaoVisita.AGENDADA, AGORA.plusDays(1), true));           // corrige o horário
        observados.add(codigoDaConfirmacao(e));
        e = e.comEstudo(StatusEstudo.EXECUCAO);                                              // corrige o estudo
        observados.add(codigoDaConfirmacao(e));
        e = e.comRetirado(false);                                                            // corrige a retirada
        observados.add(codigoDaConfirmacao(e));
        e = e.comRetiradaPendente(false);                                                    // corrige o pedido de retirada
        observados.add(codigoDaConfirmacao(e));
        e = e.comVisita(visitaValida());                                                     // corrige a confirmação
        observados.add(codigoDaConfirmacao(e));

        assertThat(observados).containsExactly("VISITA_NAO_ESTA_AGENDADA", "VISITA_JA_OCORREU",
                "ESTUDO_FORA_DE_RECRUTAMENTO_OU_EXECUCAO", "PARTICIPANTE_RETIRADO", "RETIRADA_PENDENTE",
                "PRESENCA_JA_CONFIRMADA", null);
    }

    /** Sequência observada do pedido de reagendamento; é a que o CT-08 compara com o contrato da T123. */
    static List<String> sequenciaObservadaDoPedido() {
        List<String> observados = new ArrayList<>();
        Entrada e = tudoViolado();

        observados.add(codigoDoPedido(e));
        e = e.comVisita(visita(SituacaoVisita.AGENDADA, AGORA.minusDays(1), false));
        observados.add(codigoDoPedido(e));
        e = e.comVisita(visitaValida());
        observados.add(codigoDoPedido(e));
        e = e.comEstudo(StatusEstudo.EXECUCAO);
        observados.add(codigoDoPedido(e));
        e = e.comRetirado(false);
        observados.add(codigoDoPedido(e));
        e = e.comRetiradaPendente(false);
        observados.add(codigoDoPedido(e));
        e = e.comPedidoPendente(false);
        observados.add(codigoDoPedido(e));
        e = e.comMotivo(MOTIVO);
        observados.add(codigoDoPedido(e));
        e = e.comDataPreferida(null);
        observados.add(codigoDoPedido(e));
        return observados;
    }

    @Test
    @DisplayName("T124 RQ-02 (CT-04): com tudo violado, o pedido percorre os 8 códigos na ordem das convenções")
    void ordemDoPedido() {
        assertThat(sequenciaObservadaDoPedido()).containsExactly("VISITA_NAO_ESTA_AGENDADA", "VISITA_JA_OCORREU",
                "ESTUDO_FORA_DE_RECRUTAMENTO_OU_EXECUCAO", "PARTICIPANTE_RETIRADO", "RETIRADA_PENDENTE",
                "PEDIDO_REAGENDAMENTO_PENDENTE", "MOTIVO_OBRIGATORIO", "DATA_PREFERIDA_NO_PASSADO", null);
    }

    @Test
    @DisplayName("T124 RQ-02 (CT-04): o estado da visita (409) vence os dados digitados (400), mesmo com motivo inválido")
    void estadoDaVisitaVenceODadoDigitado() {
        Entrada e = Entrada.valida().comPedidoPendente(true).comMotivo("").comDataPreferida(HOJE.minusDays(5));

        assertThatThrownBy(e::validarPedido).isInstanceOf(ConflitoRegraException.class);
    }

    // ---------------------------------------------------------------------------------------------------------
    // CT-05: motivo
    // ---------------------------------------------------------------------------------------------------------

    @ParameterizedTest(name = "[{0}]")
    @ValueSource(strings = { "", " ", "     ", "abcd", " abcd ", "\tabcd\n", "ab c" })
    @DisplayName("T124 RQ-02 (CT-05): motivo vazio, em branco ou com menos de 5 caracteres depois do trim dá 400 MOTIVO_OBRIGATORIO")
    void motivoCurtoOuEmBranco(String motivo) {
        Entrada e = Entrada.valida().comMotivo(motivo);

        assertThatThrownBy(e::validarPedido)
                .isInstanceOf(ValidacaoRegraException.class)
                .extracting(ex -> ((ValidacaoRegraException) ex).getCodigo()).isEqualTo("MOTIVO_OBRIGATORIO");
    }

    @Test
    @DisplayName("T124 RQ-02 (CT-05): motivo nulo dá 400 MOTIVO_OBRIGATORIO, e não NullPointerException")
    void motivoNulo() {
        Entrada e = Entrada.valida().comMotivo(null);

        assertThatThrownBy(e::validarPedido)
                .isInstanceOf(ValidacaoRegraException.class)
                .extracting(ex -> ((ValidacaoRegraException) ex).getCodigo()).isEqualTo("MOTIVO_OBRIGATORIO");
    }

    @Test
    @DisplayName("T124 RQ-02 (CT-05): motivo de 5 caracteres passa e volta aparado; de 4 com espaços nas pontas não passa")
    void motivoNoLimiteMinimoVoltaAparado() {
        assertThat(Entrada.valida().comMotivo("abcde").validarPedido()).isEqualTo("abcde");
        assertThat(Entrada.valida().comMotivo("  abcde  ").validarPedido()).isEqualTo("abcde");
        // D-T124-01: espaços internos contam como caracteres; o trim só age nas pontas
        assertThat(Entrada.valida().comMotivo("ab  cd").validarPedido()).isEqualTo("ab  cd");
        assertThat(codigoDoPedido(Entrada.valida().comMotivo("  abcd  "))).isEqualTo("MOTIVO_OBRIGATORIO");
    }

    @Test
    @DisplayName("T124 RQ-02 (CT-05, D2): motivo de 500 caracteres passa; de 501 dá 400 VALIDACAO_CAMPOS")
    void motivoNoLimiteMaximo() {
        String quinhentos = "a".repeat(500);

        assertThat(Entrada.valida().comMotivo(quinhentos).validarPedido()).hasSize(500);
        assertThat(codigoDoPedido(Entrada.valida().comMotivo(quinhentos + "a"))).isEqualTo("VALIDACAO_CAMPOS");
    }

    @Test
    @DisplayName("T124 RQ-02 (CT-05): o limite de 500 vale depois do trim (500 letras com espaços nas pontas passam)")
    void limiteMaximoValeDepoisDoTrim() {
        assertThat(Entrada.valida().comMotivo("  " + "a".repeat(500) + "  ").validarPedido()).hasSize(500);
    }

    // ---------------------------------------------------------------------------------------------------------
    // CT-06: data preferida
    // ---------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T124 RQ-02 (CT-06): data preferida de ontem dá 400 DATA_PREFERIDA_NO_PASSADO; hoje, amanhã e nula passam")
    void dataPreferida() {
        assertThat(codigoDoPedido(Entrada.valida().comDataPreferida(HOJE.minusDays(1))))
                .isEqualTo("DATA_PREFERIDA_NO_PASSADO");
        assertThat(codigoDoPedido(Entrada.valida().comDataPreferida(HOJE))).isNull();
        assertThat(codigoDoPedido(Entrada.valida().comDataPreferida(HOJE.plusDays(1)))).isNull();
        assertThat(codigoDoPedido(Entrada.valida().comDataPreferida(null))).isNull();
    }

    @Test
    @DisplayName("T124 RQ-02 (CT-06): 'hoje' é o parâmetro, não o relógio da máquina")
    void hojeVemPorParametro() {
        VisitaAgendada v = visitaValida();
        LocalDate ontem = HOJE.minusDays(1);

        assertThatCode(() -> RegraSolicitacao.validarPedidoReagendamento(v, StatusEstudo.EXECUCAO, false, false,
                AGORA, false, MOTIVO, ontem, ontem)).doesNotThrowAnyException();
        assertThatThrownBy(() -> RegraSolicitacao.validarPedidoReagendamento(v, StatusEstudo.EXECUCAO, false, false,
                AGORA, false, MOTIVO, ontem, HOJE)).isInstanceOf(ValidacaoRegraException.class);
    }

    // ---------------------------------------------------------------------------------------------------------
    // CT-07: constantes e mensagens
    // ---------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T124 RQ-04 (CT-07): os códigos da regra são iguais aos dos serviços que já os usam")
    void codigosIguaisAosDosServicos() {
        assertThat(RegraSolicitacao.ESTUDO_FORA_DE_RECRUTAMENTO_OU_EXECUCAO)
                .isEqualTo(DesfechoVisitaService.ESTUDO_FORA_DE_RECRUTAMENTO_OU_EXECUCAO);
        assertThat(RegraSolicitacao.PARTICIPANTE_RETIRADO).isEqualTo(DesfechoVisitaService.PARTICIPANTE_RETIRADO)
                .isEqualTo(RetiradaService.PARTICIPANTE_RETIRADO);
        assertThat(RegraSolicitacao.MOTIVO_OBRIGATORIO).isEqualTo(MaquinaEstadosVisita.MOTIVO_OBRIGATORIO);
        assertThat(RegraSolicitacao.MOTIVO_TAMANHO_MINIMO).isEqualTo(MaquinaEstadosVisita.MOTIVO_TAMANHO_MINIMO);
    }

    @Test
    @DisplayName("T124 RQ-04 (CT-07): todo impedimento tem mensagem em português que não é vazia nem repete o código")
    void mensagensDizemARegra() {
        List<String> mensagens = new ArrayList<>();
        impedimentosComuns().forEach(i -> mensagens.add(mensagemDe(i.entrada())));
        mensagens.add(mensagemDe(Entrada.valida().comPedidoPendente(true)));
        mensagens.add(mensagemDe(Entrada.valida().comMotivo("")));
        mensagens.add(mensagemDe(Entrada.valida().comMotivo("a".repeat(501))));
        mensagens.add(mensagemDe(Entrada.valida().comDataPreferida(HOJE.minusDays(1))));
        mensagens.add(mensagemDe(Entrada.valida().comVisita(visita(SituacaoVisita.AGENDADA, AGORA.plusDays(1), true))));

        assertThat(mensagens).isNotEmpty().allSatisfy(m -> {
            assertThat(m).isNotBlank().endsWith(".");
            assertThat(m).doesNotMatch(".*[A-Z]{3,}_[A-Z_]+.*");
        });
    }

    /** Mensagem do primeiro impedimento do pedido; para a presença confirmada, o da confirmação. */
    private static String mensagemDe(Entrada e) {
        try {
            e.validarPedido();
        } catch (ConflitoRegraException | ValidacaoRegraException ex) {
            return ex.getMessage();
        }
        try {
            e.validarConfirmacao();
        } catch (ConflitoRegraException ex) {
            return ex.getMessage();
        }
        throw new AssertionError("a entrada deveria violar alguma regra");
    }

    @Test
    @DisplayName("T124 RQ-04 (CT-07): as mensagens dos três exemplos do contrato (T123) são as da regra")
    void mensagensDosExemplosDoContrato() {
        assertThatThrownBy(() -> Entrada.valida()
                .comVisita(visita(SituacaoVisita.AGENDADA, AGORA.plusDays(1), true)).validarConfirmacao())
                .hasMessage("A presença nesta visita já foi confirmada.");
        assertThatThrownBy(() -> Entrada.valida().comPedidoPendente(true).validarPedido())
                .hasMessage("Já há um pedido de reagendamento pendente para esta visita.");
        assertThatThrownBy(() -> Entrada.valida().comMotivo("abc").validarPedido())
                .hasMessage("O motivo deve ter ao menos 5 caracteres.");
    }

    // ---------------------------------------------------------------------------------------------------------
    // CT-08: ordem da regra x ordem do contrato da T123
    // ---------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T124 RQ-01/02 (CT-08): a ordem observada da regra é a ordem documentada no contrato da T123")
    void ordemDaRegraIgualAoContrato() {
        var confirmacao = ContratoOpenApiSprint4Test.CATALOGO.stream()
                .filter(o -> o.assinatura().endsWith("/confirmacao")).findFirst().orElseThrow();
        var pedido = ContratoOpenApiSprint4Test.CATALOGO.stream()
                .filter(o -> o.assinatura().endsWith("/pedidos-reagendamento")).findFirst().orElseThrow();

        List<String> observadaConfirmacao = new ArrayList<>();
        Entrada e = tudoViolado();
        observadaConfirmacao.add(codigoDaConfirmacao(e));
        e = e.comVisita(visita(SituacaoVisita.AGENDADA, AGORA.minusDays(1), true));
        observadaConfirmacao.add(codigoDaConfirmacao(e));
        e = e.comVisita(visita(SituacaoVisita.AGENDADA, AGORA.plusDays(1), true));
        observadaConfirmacao.add(codigoDaConfirmacao(e));
        e = e.comEstudo(StatusEstudo.EXECUCAO);
        observadaConfirmacao.add(codigoDaConfirmacao(e));
        e = e.comRetirado(false);
        observadaConfirmacao.add(codigoDaConfirmacao(e));
        e = e.comRetiradaPendente(false);
        observadaConfirmacao.add(codigoDaConfirmacao(e));

        assertThat(observadaConfirmacao).isEqualTo(confirmacao.codigosNaOrdem());
        assertThat(sequenciaObservadaDoPedido().stream().filter(c -> c != null).toList())
                .isEqualTo(pedido.codigosNaOrdem());
    }

    // ---------------------------------------------------------------------------------------------------------
    // CT-09: equivalência entre pode... e validar...
    // ---------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T124 RQ-03 (CT-09): em todas as combinações, pode... é verdadeiro se e somente se validar... não lança")
    void podeEValidarSempreConcordam() {
        LocalDateTime[] horarios = { AGORA.minusDays(1), AGORA, AGORA.plusMinutes(1), AGORA.plusDays(1) };
        int combinacoes = 0;

        for (SituacaoVisita situacao : SituacaoVisita.values()) {
            for (LocalDateTime horario : horarios) {
                for (boolean confirmada : new boolean[] { false, true }) {
                    for (StatusEstudo estudo : StatusEstudo.values()) {
                        for (boolean retirado : new boolean[] { false, true }) {
                            for (boolean retiradaPendente : new boolean[] { false, true }) {
                                for (boolean pedidoPendente : new boolean[] { false, true }) {
                                    Entrada e = new Entrada(visita(situacao, horario, confirmada), estudo, retirado,
                                            retiradaPendente, AGORA, pedidoPendente, MOTIVO, null);
                                    String contexto = situacao + " " + horario + " confirmada=" + confirmada + " "
                                            + estudo + " retirado=" + retirado + " retiradaPendente="
                                            + retiradaPendente + " pedidoPendente=" + pedidoPendente;

                                    assertThat(e.podeConfirmar()).as("podeConfirmar: " + contexto)
                                            .isEqualTo(codigoDaConfirmacao(e) == null);
                                    assertThat(e.podePedir()).as("podePedir: " + contexto)
                                            .isEqualTo(codigoDoPedido(e) == null);
                                    combinacoes++;
                                }
                            }
                        }
                    }
                }
            }
        }
        assertThat(combinacoes).isEqualTo(4 * 4 * 2 * StatusEstudo.values().length * 2 * 2 * 2);
    }

    // ---------------------------------------------------------------------------------------------------------
    // Robustez
    // ---------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T124 RQ-02: a regra não altera a visita (nem a confirmação, nem o pedido)")
    void aRegraNaoAlteraAVisita() {
        VisitaAgendada v = visitaValida();
        LocalDateTime dataAntes = v.getDataHoraAgendada();

        RegraSolicitacao.validarConfirmacao(v, StatusEstudo.EXECUCAO, false, false, AGORA);
        RegraSolicitacao.validarPedidoReagendamento(v, StatusEstudo.EXECUCAO, false, false, AGORA, false, MOTIVO,
                null, HOJE);

        assertThat(v.presencaConfirmada()).isFalse();
        assertThat(v.getSituacao()).isEqualTo(SituacaoVisita.AGENDADA);
        assertThat(v.getDataHoraAgendada()).isEqualTo(dataAntes);
    }

    @Test
    @DisplayName("T124 RQ-01: visita nula é erro de programação (NullPointerException), não um código de regra")
    void visitaNulaNaoViraCodigoDeRegra() {
        assertThatThrownBy(() -> RegraSolicitacao.validarConfirmacao(null, StatusEstudo.EXECUCAO, false, false, AGORA))
                .isInstanceOf(NullPointerException.class);
    }

    // ---------------------------------------------------------------------------------------------------------
    // T136 (RF20): pedido de retirada e bloqueio do RF19 com retirada pendente
    // ---------------------------------------------------------------------------------------------------------

    private static String codigoDoPedidoRetirada(StatusEstudo estudo, boolean retirado, boolean retiradaPendente,
            Boolean cienteDosEfeitos, String motivo) {
        try {
            RegraSolicitacao.validarPedidoRetirada(estudo, retirado, retiradaPendente, cienteDosEfeitos, motivo);
            return null;
        } catch (ConflitoRegraException ex) {
            return ex.getCodigo();
        } catch (ValidacaoRegraException ex) {
            return ex.getCodigo();
        }
    }

    @Test
    @DisplayName("T136: pedido de retirada válido aceita motivo opcional nulo, em branco ou até 500 caracteres")
    void pedidoDeRetiradaValidoENormalizacaoDoMotivo() {
        assertThat(RegraSolicitacao.validarPedidoRetirada(StatusEstudo.EXECUCAO, false, false, true, null))
                .isNull();
        assertThat(RegraSolicitacao.validarPedidoRetirada(StatusEstudo.RECRUTAMENTO, false, false, true, ""))
                .isNull();
        assertThat(RegraSolicitacao.validarPedidoRetirada(StatusEstudo.EXECUCAO, false, false, true, "   "))
                .isNull();
        assertThat(RegraSolicitacao.validarPedidoRetirada(StatusEstudo.EXECUCAO, false, false, true,
                "  Mudança de cidade  ")).isEqualTo("Mudança de cidade");

        String quinhentos = "m".repeat(500);
        assertThat(RegraSolicitacao.validarPedidoRetirada(StatusEstudo.EXECUCAO, false, false, true, quinhentos))
                .hasSize(500);
        assertThat(codigoDoPedidoRetirada(StatusEstudo.EXECUCAO, false, false, true, quinhentos + "x"))
                .isEqualTo("VALIDACAO_CAMPOS");
    }

    @Test
    @DisplayName("T136: pedido de retirada percorre os códigos na ordem definida")
    void ordemDoPedidoDeRetirada() {
        List<String> observados = new ArrayList<>();

        observados.add(codigoDoPedidoRetirada(StatusEstudo.ENCERRADO, true, true, false, "x".repeat(501)));
        observados.add(codigoDoPedidoRetirada(StatusEstudo.EXECUCAO, true, true, false, "x".repeat(501)));
        observados.add(codigoDoPedidoRetirada(StatusEstudo.EXECUCAO, false, true, false, "x".repeat(501)));
        observados.add(codigoDoPedidoRetirada(StatusEstudo.EXECUCAO, false, false, false, "x".repeat(501)));
        observados.add(codigoDoPedidoRetirada(StatusEstudo.EXECUCAO, false, false, null, "x".repeat(501)));
        observados.add(codigoDoPedidoRetirada(StatusEstudo.EXECUCAO, false, false, true, "x".repeat(501)));
        observados.add(codigoDoPedidoRetirada(StatusEstudo.EXECUCAO, false, false, true, "Motivo válido"));

        assertThat(observados).containsExactly(
                "ESTUDO_ENCERRADO",
                "PARTICIPANTE_JA_RETIRADO",
                "PEDIDO_RETIRADA_PENDENTE",
                "CIENCIA_OBRIGATORIA",
                "CIENCIA_OBRIGATORIA",
                "VALIDACAO_CAMPOS",
                null);
    }

    @ParameterizedTest
    @EnumSource(value = StatusEstudo.class, names = "ENCERRADO", mode = EnumSource.Mode.EXCLUDE)
    @DisplayName("T136 RQ-02: só o estudo encerrado impede o pedido de retirada; os outros estados não")
    void soOEstudoEncerradoImpedeOPedidoDeRetirada(StatusEstudo estudo) {
        assertThat(codigoDoPedidoRetirada(estudo, false, false, true, null)).isNull();
        assertThat(RegraSolicitacao.podeSolicitarRetirada(estudo, false, false)).isTrue();
        assertThat(RegraSolicitacao.podeSolicitarRetirada(StatusEstudo.ENCERRADO, false, false)).isFalse();
    }

    @Test
    @DisplayName("T136 RQ-02: o segundo pedido pendente tem código próprio, diferente do bloqueio do RF19")
    void segundoPedidoDeRetiradaTemCodigoProprio() {
        assertThat(codigoDoPedidoRetirada(StatusEstudo.EXECUCAO, false, true, true, null))
                .isEqualTo("PEDIDO_RETIRADA_PENDENTE")
                .isNotEqualTo(RegraSolicitacao.RETIRADA_PENDENTE);
        assertThat(RegraSolicitacao.podeSolicitarRetirada(StatusEstudo.EXECUCAO, false, true)).isFalse();
        assertThat(RegraSolicitacao.podeSolicitarRetirada(StatusEstudo.EXECUCAO, true, false)).isFalse();
        assertThat(RegraSolicitacao.podeSolicitarRetirada(StatusEstudo.EXECUCAO, false, false)).isTrue();
    }

    @Test
    @DisplayName("T136 RQ-02: o 409 do pedido de retirada é conflito e a ciência ausente é erro 400, com código")
    void naturezaDosErrosDoPedidoDeRetirada() {
        assertThatThrownBy(() -> RegraSolicitacao.validarPedidoRetirada(StatusEstudo.ENCERRADO, false, false, true, null))
                .isInstanceOf(ConflitoRegraException.class).hasMessageContaining("encerrado");
        assertThatThrownBy(() -> RegraSolicitacao.validarPedidoRetirada(StatusEstudo.EXECUCAO, false, false, false, null))
                .isInstanceOf(ValidacaoRegraException.class)
                .extracting(e -> ((ValidacaoRegraException) e).getCodigo()).isEqualTo("CIENCIA_OBRIGATORIA");
    }

    @Test
    @DisplayName("T136: retirada pendente bloqueia confirmação e pedido de reagendamento no RF19")
    void retiradaPendenteBloqueiaConfirmacaoEReagendamento() {
        Entrada e = Entrada.valida().comRetiradaPendente(true);

        assertThat(codigoDaConfirmacao(e)).isEqualTo("RETIRADA_PENDENTE");
        assertThat(e.podeConfirmar()).isFalse();
        assertThat(codigoDoPedido(e)).isEqualTo("RETIRADA_PENDENTE");
        assertThat(e.podePedir()).isFalse();
    }
}
