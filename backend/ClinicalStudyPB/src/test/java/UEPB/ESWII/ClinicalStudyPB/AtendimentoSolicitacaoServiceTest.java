package UEPB.ESWII.ClinicalStudyPB;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;

import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoVisita;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.SolicitanteRetirada;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.StatusEstudo;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.TipoDesfecho;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.TipoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.model.Estudo;
import UEPB.ESWII.ClinicalStudyPB.domain.model.Participacao;
import UEPB.ESWII.ClinicalStudyPB.domain.model.SolicitacaoParticipante;
import UEPB.ESWII.ClinicalStudyPB.domain.model.Usuario;
import UEPB.ESWII.ClinicalStudyPB.domain.model.VisitaAgendada;
import UEPB.ESWII.ClinicalStudyPB.domain.regra.RegraSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.repository.ParticipacaoRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.SolicitacaoParticipanteRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.SolicitacaoParticipanteRepository.IdentificadoresDaSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.repository.VisitaAgendadaRepository;
import UEPB.ESWII.ClinicalStudyPB.service.AgendamentoService;
import UEPB.ESWII.ClinicalStudyPB.service.AtendimentoSolicitacaoService;
import UEPB.ESWII.ClinicalStudyPB.service.ConflitoRegraException;
import UEPB.ESWII.ClinicalStudyPB.service.DesfechoVisitaService;
import UEPB.ESWII.ClinicalStudyPB.service.DesfechoVisitaService.ComandoDesfecho;
import UEPB.ESWII.ClinicalStudyPB.service.FechamentoDeSolicitacoes;
import UEPB.ESWII.ClinicalStudyPB.service.RecursoNaoEncontradoException;
import UEPB.ESWII.ClinicalStudyPB.service.RetiradaService;
import UEPB.ESWII.ClinicalStudyPB.service.RetiradaService.ComandoRetirada;
import UEPB.ESWII.ClinicalStudyPB.service.RetiradaService.ResultadoRetirada;
import UEPB.ESWII.ClinicalStudyPB.service.UsuarioAutenticado;
import UEPB.ESWII.ClinicalStudyPB.service.ValidacaoRegraException;

/**
 * T130 (RF19, regra 3): testes unitários de {@link AtendimentoSolicitacaoService}, das regras de atendimento/recusa
 * em {@link RegraSolicitacao} e de {@link FechamentoDeSolicitacoes}, com repositórios simulados e {@code Clock} fixo.
 */
class AtendimentoSolicitacaoServiceTest {

    private static final ZoneId FUSO = ZoneId.of("America/Recife");
    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 11, 26, 15, 30);
    private static final LocalDateTime NOVA_DATA = LocalDateTime.of(2026, 12, 2, 10, 0);

    private SolicitacaoParticipanteRepository solicitacoes;
    private ParticipacaoRepository participacoes;
    private VisitaAgendadaRepository visitas;
    private AgendamentoService agendamentoService;
    private RetiradaService retiradaService;
    private UsuarioAutenticado usuarios;
    private AtendimentoSolicitacaoService service;
    private FechamentoDeSolicitacoes fechamento;

    private UUID participacaoId;
    private UUID visitaId;
    private UUID solicitacaoId;
    private Participacao participacao;
    private VisitaAgendada visita;
    private SolicitacaoParticipante pedido;
    private Usuario coordenador;

    @BeforeEach
    void configurar() {
        solicitacoes = mock(SolicitacaoParticipanteRepository.class);
        participacoes = mock(ParticipacaoRepository.class);
        visitas = mock(VisitaAgendadaRepository.class);
        agendamentoService = mock(AgendamentoService.class);
        usuarios = mock(UsuarioAutenticado.class);
        Clock relogio = Clock.fixed(AGORA.atZone(FUSO).toInstant(), FUSO);

        retiradaService = mock(RetiradaService.class);
        service = new AtendimentoSolicitacaoService(solicitacoes, participacoes, visitas, agendamentoService,
                retiradaService, usuarios, relogio);
        fechamento = new FechamentoDeSolicitacoes(solicitacoes);

        participacaoId = UUID.randomUUID();
        visitaId = UUID.randomUUID();
        solicitacaoId = UUID.randomUUID();

        coordenador = new Usuario();
        coordenador.setId(UUID.randomUUID());
        coordenador.setNome("Coordenadora Fictícia");

        participacao = new Participacao();
        participacao.setId(participacaoId);

        visita = new VisitaAgendada();
        visita.setId(visitaId);
        visita.setParticipacao(participacao);

        pedido = new SolicitacaoParticipante();
        pedido.setId(solicitacaoId);
        pedido.setParticipacao(participacao);
        pedido.setVisitaAgendada(visita);
        pedido.setTipo(TipoSolicitacao.REAGENDAMENTO);
        pedido.setMotivo("Consulta no mesmo horário");
        pedido.setCriadoEm(AGORA.minusDays(1));

        when(solicitacoes.identificadores(solicitacaoId))
                .thenReturn(Optional.of(ids(participacaoId, visitaId, TipoSolicitacao.REAGENDAMENTO)));
        when(participacoes.buscarComBloqueio(participacaoId)).thenReturn(Optional.of(participacao));
        when(visitas.buscarComBloqueio(visitaId)).thenReturn(Optional.of(visita));
        when(solicitacoes.buscarComBloqueio(solicitacaoId)).thenReturn(Optional.of(pedido));
        when(usuarios.buscar(coordenador.getId())).thenReturn(coordenador);
        when(solicitacoes.saveAndFlush(any(SolicitacaoParticipante.class))).thenAnswer(i -> i.getArgument(0));
        when(agendamentoService.reagendar(visitaId, NOVA_DATA, coordenador.getId())).thenReturn(visita);
    }

    private static IdentificadoresDaSolicitacao ids(UUID participacaoId, UUID visitaId, TipoSolicitacao tipo) {
        return new IdentificadoresDaSolicitacao() {
            @Override
            public UUID getParticipacaoId() {
                return participacaoId;
            }

            @Override
            public UUID getVisitaAgendadaId() {
                return visitaId;
            }

            @Override
            public TipoSolicitacao getTipo() {
                return tipo;
            }
        };
    }

    // ---- atendimento ----

    @Test
    @DisplayName("T130 RQ-01: atender segue projeção -> bloqueio (participação, visita, solicitação) -> reagendar -> ATENDIDA")
    void atenderSegueOrdemDeBloqueioEReagenda() {
        SolicitacaoParticipante resultado = service.atender(solicitacaoId, NOVA_DATA, coordenador.getId());

        assertThat(resultado.getSituacao()).isEqualTo(SituacaoSolicitacao.ATENDIDA);
        assertThat(resultado.getRespondidoPor()).isSameAs(coordenador);
        assertThat(resultado.getRespondidoEm()).isEqualTo(AGORA);
        assertThat(resultado.getResposta()).isNull();

        InOrder ordem = inOrder(solicitacoes, participacoes, visitas, agendamentoService);
        ordem.verify(solicitacoes).identificadores(solicitacaoId);
        ordem.verify(participacoes).buscarComBloqueio(participacaoId);
        ordem.verify(visitas).buscarComBloqueio(visitaId);
        ordem.verify(solicitacoes).buscarComBloqueio(solicitacaoId);
        ordem.verify(agendamentoService).reagendar(visitaId, NOVA_DATA, coordenador.getId());
        ordem.verify(solicitacoes).saveAndFlush(pedido);
    }

    @Test
    @DisplayName("T130 RQ-01: solicitação inexistente devolve 404 sem adquirir bloqueios")
    void atenderInexistenteDevolve404() {
        UUID outroId = UUID.randomUUID();
        when(solicitacoes.identificadores(outroId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.atender(outroId, NOVA_DATA, coordenador.getId()))
                .isInstanceOf(RecursoNaoEncontradoException.class);

        verifyNoInteractions(participacoes, visitas, agendamentoService);
    }

    @Test
    @DisplayName("T130 RQ-01: se participação, visita ou solicitação desaparecer ao bloquear, devolve 404")
    void atenderRecursoDesapareceAoBloquear() {
        when(visitas.buscarComBloqueio(visitaId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.atender(solicitacaoId, NOVA_DATA, coordenador.getId()))
                .isInstanceOf(RecursoNaoEncontradoException.class);

        when(visitas.buscarComBloqueio(visitaId)).thenReturn(Optional.of(visita));
        when(participacoes.buscarComBloqueio(participacaoId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.atender(solicitacaoId, NOVA_DATA, coordenador.getId()))
                .isInstanceOf(RecursoNaoEncontradoException.class);

        when(participacoes.buscarComBloqueio(participacaoId)).thenReturn(Optional.of(participacao));
        when(solicitacoes.buscarComBloqueio(solicitacaoId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.atender(solicitacaoId, NOVA_DATA, coordenador.getId()))
                .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    @DisplayName("T130 RQ-02: atender pedido de retirada falha com TIPO_DE_SOLICITACAO_INCOMPATIVEL antes dos bloqueios")
    void atenderRetiradaLancaTipoIncompativel() {
        when(solicitacoes.identificadores(solicitacaoId))
                .thenReturn(Optional.of(ids(participacaoId, null, TipoSolicitacao.RETIRADA)));

        assertThatThrownBy(() -> service.atender(solicitacaoId, NOVA_DATA, coordenador.getId()))
                .isInstanceOfSatisfying(ConflitoRegraException.class,
                        erro -> assertThat(erro.getCodigo()).isEqualTo(RegraSolicitacao.TIPO_DE_SOLICITACAO_INCOMPATIVEL));

        verifyNoInteractions(participacoes, visitas, agendamentoService);
    }

    @ParameterizedTest
    @EnumSource(value = SituacaoSolicitacao.class, names = {"ATENDIDA", "RECUSADA"})
    @DisplayName("T130 RQ-02: atender pedido já respondido falha com SOLICITACAO_JA_RESPONDIDA sem reagendar")
    void atenderJaRespondidoLancaConflito(SituacaoSolicitacao situacao) {
        if (situacao == SituacaoSolicitacao.ATENDIDA) {
            pedido.atender(coordenador, AGORA.minusHours(2));
        } else {
            pedido.recusar("Já respondido", coordenador, AGORA.minusHours(2));
        }

        assertThatThrownBy(() -> service.atender(solicitacaoId, NOVA_DATA, coordenador.getId()))
                .isInstanceOfSatisfying(ConflitoRegraException.class,
                        erro -> assertThat(erro.getCodigo()).isEqualTo(RegraSolicitacao.SOLICITACAO_JA_RESPONDIDA));

        verifyNoInteractions(agendamentoService);
        verify(solicitacoes, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "DATA_FORA_DA_JANELA",
            "ESTUDO_FORA_DE_RECRUTAMENTO_OU_EXECUCAO",
            "PARTICIPANTE_RETIRADO",
            "VISITA_NAO_ESTA_AGENDADA"
    })
    @DisplayName("T130 RQ-03: conflito do reagendamento (RF12) propaga sem alterar nem salvar o pedido")
    void atenderPropagaConflitoDoRf12SemAlterarPedido(String codigo) {
        when(agendamentoService.reagendar(visitaId, NOVA_DATA, coordenador.getId()))
                .thenThrow(new ConflitoRegraException(codigo, "Erro RF12"));

        assertThatThrownBy(() -> service.atender(solicitacaoId, NOVA_DATA, coordenador.getId()))
                .isInstanceOfSatisfying(ConflitoRegraException.class,
                        erro -> assertThat(erro.getCodigo()).isEqualTo(codigo));

        assertThat(pedido.pendente()).isTrue();
        assertThat(pedido.getRespondidoEm()).isNull();
        verify(solicitacoes, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("T130 RQ-03: data no passado (400 DATA_NO_PASSADO) propaga sem alterar o pedido")
    void atenderPropagaDataNoPassadoSemAlterarPedido() {
        LocalDateTime passado = AGORA.minusDays(2);
        when(agendamentoService.reagendar(visitaId, passado, coordenador.getId()))
                .thenThrow(new ValidacaoRegraException("DATA_NO_PASSADO", "A data agendada não pode estar no passado."));

        assertThatThrownBy(() -> service.atender(solicitacaoId, passado, coordenador.getId()))
                .isInstanceOfSatisfying(ValidacaoRegraException.class,
                        erro -> assertThat(erro.getCodigo()).isEqualTo("DATA_NO_PASSADO"));

        assertThat(pedido.pendente()).isTrue();
        verify(solicitacoes, never()).saveAndFlush(any());
    }

    // ---- recusa ----

    @Test
    @DisplayName("T130 RQ-06/07: recusar bloqueia na ordem, apara a resposta, marca RECUSADA e não toca a visita")
    void recusarSegueOrdemDeBloqueioEAparaResposta() {
        SolicitacaoParticipante resultado = service.recusar(solicitacaoId, "  Sem horário nesta semana  ",
                coordenador.getId());

        assertThat(resultado.getSituacao()).isEqualTo(SituacaoSolicitacao.RECUSADA);
        assertThat(resultado.getResposta()).isEqualTo("Sem horário nesta semana");
        assertThat(resultado.getRespondidoPor()).isSameAs(coordenador);
        assertThat(resultado.getRespondidoEm()).isEqualTo(AGORA);

        InOrder ordem = inOrder(solicitacoes, participacoes, visitas);
        ordem.verify(solicitacoes).identificadores(solicitacaoId);
        ordem.verify(participacoes).buscarComBloqueio(participacaoId);
        ordem.verify(visitas).buscarComBloqueio(visitaId);
        ordem.verify(solicitacoes).buscarComBloqueio(solicitacaoId);
        ordem.verify(solicitacoes).saveAndFlush(pedido);
        verifyNoInteractions(agendamentoService);
    }

    @Test
    @DisplayName("T130 RQ-07: recusar solicitação inexistente devolve 404")
    void recusarInexistenteDevolve404() {
        UUID outroId = UUID.randomUUID();
        when(solicitacoes.identificadores(outroId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.recusar(outroId, "Sem horário", coordenador.getId()))
                .isInstanceOf(RecursoNaoEncontradoException.class);
        verifyNoInteractions(participacoes, visitas);
    }

    @Test
    @DisplayName("T130 RQ-07: recusar retirada falha com RETIRADA_NAO_PODE_SER_RECUSADA antes da resposta e dos bloqueios")
    void recusarRetiradaLancaConflitoMesmoComRespostaCurta() {
        when(solicitacoes.identificadores(solicitacaoId))
                .thenReturn(Optional.of(ids(participacaoId, null, TipoSolicitacao.RETIRADA)));

        assertThatThrownBy(() -> service.recusar(solicitacaoId, "x", coordenador.getId()))
                .isInstanceOfSatisfying(ConflitoRegraException.class,
                        erro -> assertThat(erro.getCodigo()).isEqualTo(RegraSolicitacao.RETIRADA_NAO_PODE_SER_RECUSADA));

        verifyNoInteractions(participacoes, visitas, agendamentoService);
    }

    @ParameterizedTest
    @EnumSource(value = SituacaoSolicitacao.class, names = {"ATENDIDA", "RECUSADA"})
    @DisplayName("T130 RQ-07: recusar pedido já respondido falha com SOLICITACAO_JA_RESPONDIDA antes de checar resposta")
    void recusarJaRespondidoVemAntesDeRespostaObrigatoria(SituacaoSolicitacao situacao) {
        if (situacao == SituacaoSolicitacao.ATENDIDA) {
            pedido.atender(coordenador, AGORA.minusHours(1));
        } else {
            pedido.recusar("Resposta anterior", coordenador, AGORA.minusHours(1));
        }

        assertThatThrownBy(() -> service.recusar(solicitacaoId, "", coordenador.getId()))
                .isInstanceOfSatisfying(ConflitoRegraException.class,
                        erro -> assertThat(erro.getCodigo()).isEqualTo(RegraSolicitacao.SOLICITACAO_JA_RESPONDIDA));

        verify(solicitacoes, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "abcd", "  ab  ", "ab c"})
    @DisplayName("T130 RQ-07: recusa com resposta ausente ou menor que 5 caracteres após trim dá RESPOSTA_OBRIGATORIA")
    void recusarComRespostaCurtaLancaValidacao(String respostaInvalida) {
        assertThatThrownBy(() -> service.recusar(solicitacaoId, respostaInvalida, coordenador.getId()))
                .isInstanceOfSatisfying(ValidacaoRegraException.class,
                        erro -> assertThat(erro.getCodigo()).isEqualTo(RegraSolicitacao.RESPOSTA_OBRIGATORIA));

        assertThat(pedido.pendente()).isTrue();
        verify(solicitacoes, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("T130 RQ-07: recusa com resposta acima de 500 caracteres dá VALIDACAO_CAMPOS e 500 exatos passa")
    void recusarLimitesDeTamanhoDaResposta() {
        assertThatThrownBy(() -> service.recusar(solicitacaoId, "a".repeat(501), coordenador.getId()))
                .isInstanceOfSatisfying(ValidacaoRegraException.class,
                        erro -> assertThat(erro.getCodigo()).isEqualTo(RegraSolicitacao.VALIDACAO_CAMPOS));

        SolicitacaoParticipante salva = service.recusar(solicitacaoId, "  " + "a".repeat(500) + "  ",
                coordenador.getId());
        assertThat(salva.getResposta()).hasSize(500);
    }

    // ---- fechamento automático (unitário) ----

    @Test
    @DisplayName("T130 RQ-08/09/10/12: FechamentoDeSolicitacoes recusa cada origem com sua resposta padrão e busca com bloqueio")
    void fechamentoRecusaComRespostaPadrao() {
        SolicitacaoParticipante pVisita = novoPedido();
        when(solicitacoes.buscarDaVisitaComBloqueio(visitaId, TipoSolicitacao.REAGENDAMENTO,
                SituacaoSolicitacao.PENDENTE)).thenReturn(List.of(pVisita));

        assertThat(fechamento.recusarPendentesDaVisita(visita, coordenador, AGORA)).isEqualTo(1);
        assertThat(pVisita.getSituacao()).isEqualTo(SituacaoSolicitacao.RECUSADA);
        assertThat(pVisita.getResposta()).isEqualTo(FechamentoDeSolicitacoes.RESPOSTA_DESFECHO);
        assertThat(pVisita.getRespondidoPor()).isSameAs(coordenador);
        assertThat(pVisita.getRespondidoEm()).isEqualTo(AGORA);

        SolicitacaoParticipante pPart = novoPedido();
        when(solicitacoes.buscarDaParticipacaoComBloqueio(participacaoId, TipoSolicitacao.REAGENDAMENTO,
                SituacaoSolicitacao.PENDENTE)).thenReturn(List.of(pPart));

        assertThat(fechamento.recusarReagendamentosDaParticipacao(participacao, coordenador, AGORA)).isEqualTo(1);
        assertThat(pPart.getSituacao()).isEqualTo(SituacaoSolicitacao.RECUSADA);
        assertThat(pPart.getResposta()).isEqualTo(FechamentoDeSolicitacoes.RESPOSTA_RETIRADA);

        Estudo estudo = new Estudo();
        estudo.setId(UUID.randomUUID());
        SolicitacaoParticipante pEstudo = novoPedido();
        when(solicitacoes.buscarDoEstudoComBloqueio(estudo.getId(), TipoSolicitacao.REAGENDAMENTO,
                SituacaoSolicitacao.PENDENTE)).thenReturn(List.of(pEstudo));

        assertThat(fechamento.recusarReagendamentosDoEstudo(estudo, coordenador, AGORA)).isEqualTo(1);
        assertThat(pEstudo.getSituacao()).isEqualTo(SituacaoSolicitacao.RECUSADA);
        assertThat(pEstudo.getResposta()).isEqualTo(FechamentoDeSolicitacoes.RESPOSTA_ESTUDO_ENCERRADO);
    }

    @Test
    @DisplayName("T130 RQ-08/09/10: quando não há pendentes, fechamento devolve 0 sem gravar")
    void fechamentoSemPendentesNaoGrava() {
        when(solicitacoes.buscarDaVisitaComBloqueio(any(), any(), any())).thenReturn(List.of());

        assertThat(fechamento.recusarPendentesDaVisita(visita, coordenador, AGORA)).isZero();
        verify(solicitacoes, never()).saveAllAndFlush(any());
    }

    @Test
    @DisplayName("T134 RQ-01: precedência dos erros — tipo incompatível e retirada bloqueada vencem pedido já respondido")
    void precedenciaTipoAntesDeSituacao() {
        pedido.atender(coordenador, AGORA.minusHours(1));
        when(solicitacoes.identificadores(solicitacaoId))
                .thenReturn(Optional.of(ids(participacaoId, null, TipoSolicitacao.RETIRADA)));

        assertThatThrownBy(() -> service.atender(solicitacaoId, NOVA_DATA, coordenador.getId()))
                .isInstanceOfSatisfying(ConflitoRegraException.class,
                        erro -> assertThat(erro.getCodigo()).isEqualTo(RegraSolicitacao.TIPO_DE_SOLICITACAO_INCOMPATIVEL));

        assertThatThrownBy(() -> service.recusar(solicitacaoId, "Resposta válida", coordenador.getId()))
                .isInstanceOfSatisfying(ConflitoRegraException.class,
                        erro -> assertThat(erro.getCodigo()).isEqualTo(RegraSolicitacao.RETIRADA_NAO_PODE_SER_RECUSADA));

        verifyNoInteractions(participacoes, visitas, agendamentoService);
    }

    @Test
    @DisplayName("T134 RQ-01: recusa quando participação ou solicitação some durante o bloqueio devolve 404")
    void recusarRecursoDesapareceAoBloquear() {
        when(participacoes.buscarComBloqueio(participacaoId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.recusar(solicitacaoId, "Sem horário", coordenador.getId()))
                .isInstanceOf(RecursoNaoEncontradoException.class);

        when(participacoes.buscarComBloqueio(participacaoId)).thenReturn(Optional.of(participacao));
        when(visitas.buscarComBloqueio(visitaId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.recusar(solicitacaoId, "Sem horário", coordenador.getId()))
                .isInstanceOf(RecursoNaoEncontradoException.class);

        when(visitas.buscarComBloqueio(visitaId)).thenReturn(Optional.of(visita));
        when(solicitacoes.buscarComBloqueio(solicitacaoId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.recusar(solicitacaoId, "Sem horário", coordenador.getId()))
                .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    @DisplayName("T134 RQ-01: fechamento automático com múltiplos pedidos pendentes recusa todos com autor e instante")
    void fechamentoRecusaMultiplosPedidosPendentes() {
        SolicitacaoParticipante p1 = novoPedido();
        SolicitacaoParticipante p2 = novoPedido();
        when(solicitacoes.buscarDaParticipacaoComBloqueio(participacaoId, TipoSolicitacao.REAGENDAMENTO,
                SituacaoSolicitacao.PENDENTE)).thenReturn(List.of(p1, p2));

        int recusados = fechamento.recusarReagendamentosDaParticipacao(participacao, coordenador, AGORA);

        assertThat(recusados).isEqualTo(2);
        assertThat(List.of(p1, p2)).allSatisfy(p -> {
            assertThat(p.getSituacao()).isEqualTo(SituacaoSolicitacao.RECUSADA);
            assertThat(p.getResposta()).isEqualTo(FechamentoDeSolicitacoes.RESPOSTA_RETIRADA);
            assertThat(p.getRespondidoPor()).isSameAs(coordenador);
            assertThat(p.getRespondidoEm()).isEqualTo(AGORA);
        });
        verify(solicitacoes).saveAllAndFlush(List.of(p1, p2));
    }

    @ParameterizedTest(name = "T134 RQ-02: desfecho {0} recusa automaticamente o pedido pendente com resposta padrão e autor")
    @EnumSource(TipoDesfecho.class)
    @DisplayName("T134 RQ-02: cada tipo de desfecho (REALIZADA, AUSENTE, CANCELADA) recusa o reagendamento pendente")
    void recusaAutomaticaAposCadaTipoDeDesfecho(TipoDesfecho tipoDesfecho) {
        Clock relogio = Clock.fixed(AGORA.atZone(FUSO).toInstant(), FUSO);
        Estudo estudo = new Estudo();
        estudo.setId(UUID.randomUUID());
        estudo.setStatus(StatusEstudo.EXECUCAO);
        participacao.setEstudo(estudo);
        visita.setSituacao(SituacaoVisita.AGENDADA);
        visita.setDataHoraAgendada(AGORA.minusHours(2));
        when(visitas.buscarComBloqueio(visitaId)).thenReturn(Optional.of(visita));
        when(visitas.saveAndFlush(any(VisitaAgendada.class))).thenAnswer(i -> i.getArgument(0));

        SolicitacaoParticipante pendente = novoPedido();
        when(solicitacoes.buscarDaVisitaComBloqueio(visitaId, TipoSolicitacao.REAGENDAMENTO,
                SituacaoSolicitacao.PENDENTE)).thenReturn(List.of(pendente));

        DesfechoVisitaService desfechoService = new DesfechoVisitaService(visitas, usuarios, fechamento, relogio);
        ComandoDesfecho comando = switch (tipoDesfecho) {
            case REALIZADA -> new ComandoDesfecho(TipoDesfecho.REALIZADA, AGORA.minusMinutes(15), null, "Concluída");
            case AUSENTE -> new ComandoDesfecho(TipoDesfecho.AUSENTE, null, null, "Não compareceu");
            case CANCELADA -> new ComandoDesfecho(TipoDesfecho.CANCELADA, null, "Cancelada pelo centro", null);
        };

        desfechoService.registrar(visitaId, comando, coordenador.getId());

        assertThat(pendente.getSituacao()).isEqualTo(SituacaoSolicitacao.RECUSADA);
        assertThat(pendente.getResposta()).isEqualTo(FechamentoDeSolicitacoes.RESPOSTA_DESFECHO);
        assertThat(pendente.getRespondidoPor()).isSameAs(coordenador);
        assertThat(pendente.getRespondidoEm()).isEqualTo(AGORA);
        verify(solicitacoes).saveAllAndFlush(List.of(pendente));
    }

    private SolicitacaoParticipante novoPedido() {
        SolicitacaoParticipante s = new SolicitacaoParticipante();
        s.setId(UUID.randomUUID());
        s.setParticipacao(participacao);
        s.setVisitaAgendada(visita);
        s.setTipo(TipoSolicitacao.REAGENDAMENTO);
        s.setMotivo("Motivo de teste");
        s.setCriadoEm(AGORA.minusDays(1));
        return s;
    }

    // ---- T138 (RF20, regra 5): efetivação da retirada ----

    private void pedidoDeRetirada() {
        pedido.setTipo(TipoSolicitacao.RETIRADA);
        pedido.setVisitaAgendada(null);
        when(solicitacoes.identificadores(solicitacaoId))
                .thenReturn(Optional.of(ids(participacaoId, null, TipoSolicitacao.RETIRADA)));
    }

    @Test
    @DisplayName("T138 RQ-01/02: efetiva chamando o RF16 com solicitante PARTICIPANTE e devolve o resultado, bloqueando participação e depois o pedido")
    void efetivaComSolicitanteParticipante() {
        pedidoDeRetirada();
        LocalDate data = LocalDate.of(2026, 11, 26);
        ResultadoRetirada esperado = new ResultadoRetirada(null, 2);
        ComandoRetirada comando = new ComandoRetirada("Mudança de cidade", SolicitanteRetirada.PARTICIPANTE, data);
        when(retiradaService.registrar(participacaoId, comando, coordenador.getId())).thenReturn(esperado);

        ResultadoRetirada resultado = service.efetivarRetirada(solicitacaoId, "Mudança de cidade", data,
                coordenador.getId());

        assertThat(resultado).isSameAs(esperado);
        InOrder ordem = inOrder(participacoes, solicitacoes, retiradaService);
        ordem.verify(participacoes).buscarComBloqueio(participacaoId);
        ordem.verify(solicitacoes).buscarComBloqueio(solicitacaoId);
        ordem.verify(retiradaService).registrar(participacaoId, comando, coordenador.getId());
        verifyNoInteractions(visitas, agendamentoService);
    }

    @Test
    @DisplayName("T138 RQ-01: pedido de reagendamento não se efetiva (TIPO_DE_SOLICITACAO_INCOMPATIVEL) e nada é bloqueado")
    void reagendamentoNaoSeEfetiva() {
        assertThatThrownBy(() -> service.efetivarRetirada(solicitacaoId, "Mudança de cidade",
                LocalDate.of(2026, 11, 26), coordenador.getId()))
                .isInstanceOfSatisfying(ConflitoRegraException.class,
                        erro -> assertThat(erro.getCodigo()).isEqualTo(RegraSolicitacao.TIPO_DE_SOLICITACAO_INCOMPATIVEL));

        verifyNoInteractions(retiradaService);
        verify(participacoes, never()).buscarComBloqueio(any());
        verify(solicitacoes, never()).buscarComBloqueio(any());
    }

    @Test
    @DisplayName("T138 RQ-01: solicitação inexistente é 404 e não chama o RF16")
    void inexistente() {
        when(solicitacoes.identificadores(solicitacaoId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.efetivarRetirada(solicitacaoId, "Mudança de cidade",
                LocalDate.of(2026, 11, 26), coordenador.getId()))
                .isInstanceOf(RecursoNaoEncontradoException.class);

        verifyNoInteractions(retiradaService);
    }

    @Test
    @DisplayName("T138 RQ-01: pedido já respondido é SOLICITACAO_JA_RESPONDIDA e não chama o RF16")
    void jaRespondido() {
        pedidoDeRetirada();
        pedido.atender(coordenador, AGORA.minusHours(1));

        assertThatThrownBy(() -> service.efetivarRetirada(solicitacaoId, "Mudança de cidade",
                LocalDate.of(2026, 11, 26), coordenador.getId()))
                .isInstanceOfSatisfying(ConflitoRegraException.class,
                        erro -> assertThat(erro.getCodigo()).isEqualTo(RegraSolicitacao.SOLICITACAO_JA_RESPONDIDA));

        verifyNoInteractions(retiradaService);
    }

    @Test
    @DisplayName("T138 RQ-03/09: a falha do RF16 (motivo, data, estudo encerrado) propaga sem tocar o pedido")
    void falhaDoRf16Propaga() {
        pedidoDeRetirada();
        LocalDate data = LocalDate.of(2026, 11, 26);
        when(retiradaService.registrar(any(), any(), any()))
                .thenThrow(new ValidacaoRegraException(RetiradaService.MOTIVO_OBRIGATORIO, "Informe o motivo"));

        assertThatThrownBy(() -> service.efetivarRetirada(solicitacaoId, "abc", data, coordenador.getId()))
                .isInstanceOf(ValidacaoRegraException.class);

        assertThat(pedido.getSituacao()).isEqualTo(SituacaoSolicitacao.PENDENTE);
        verify(solicitacoes, never()).saveAndFlush(any());
    }
}
