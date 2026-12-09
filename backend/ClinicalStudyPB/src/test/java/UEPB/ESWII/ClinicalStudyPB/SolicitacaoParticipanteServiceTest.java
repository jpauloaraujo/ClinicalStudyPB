package UEPB.ESWII.ClinicalStudyPB;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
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
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;

import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoVisita;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.StatusEstudo;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.TipoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.model.Estudo;
import UEPB.ESWII.ClinicalStudyPB.domain.model.Participacao;
import UEPB.ESWII.ClinicalStudyPB.domain.model.SolicitacaoParticipante;
import UEPB.ESWII.ClinicalStudyPB.domain.model.Usuario;
import UEPB.ESWII.ClinicalStudyPB.domain.model.VisitaAgendada;
import UEPB.ESWII.ClinicalStudyPB.domain.model.VisitaPlanejada;
import UEPB.ESWII.ClinicalStudyPB.repository.ParticipacaoRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.SolicitacaoParticipanteRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.VisitaAgendadaRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.VisitaAgendadaRepository.IdentificadoresDaVisita;
import UEPB.ESWII.ClinicalStudyPB.service.AcessoParticipante;
import UEPB.ESWII.ClinicalStudyPB.service.ConflitoRegraException;
import UEPB.ESWII.ClinicalStudyPB.service.RecursoNaoEncontradoException;
import UEPB.ESWII.ClinicalStudyPB.service.SolicitacaoParticipanteService;
import UEPB.ESWII.ClinicalStudyPB.service.UsuarioAutenticado;
import UEPB.ESWII.ClinicalStudyPB.service.ValidacaoRegraException;

/**
 * T124 (RQ-T124-05 a 10): teste de unidade do {@link SolicitacaoParticipanteService} com os repositórios simulados.
 * Confere a <b>sequência</b> (ids, bloqueio, leitura, validação, gravação), que nada é gravado quando uma regra falha e
 * que o relógio vem do {@code Clock}. O bloqueio de verdade e o banco ficam nos testes de integração e de concorrência.
 */
class SolicitacaoParticipanteServiceTest {

    private static final ZoneId RECIFE = ZoneId.of("America/Recife");
    /** 01/12/2026 10:00 em Recife. */
    private static final Instant INSTANTE = LocalDateTime.of(2026, 12, 1, 10, 0).atZone(RECIFE).toInstant();
    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 12, 1, 10, 0);
    private static final String MOTIVO = "Consulta no mesmo horário";

    private final UUID usuarioId = UUID.randomUUID();
    private final UUID participacaoId = UUID.randomUUID();
    private final UUID visitaId = UUID.randomUUID();

    private AcessoParticipante acesso;
    private ParticipacaoRepository participacoes;
    private VisitaAgendadaRepository visitas;
    private SolicitacaoParticipanteRepository solicitacoes;
    private UsuarioAutenticado usuarios;
    private SolicitacaoParticipanteService servico;

    private Usuario usuario;
    private Participacao participacao;
    private VisitaAgendada visita;

    @BeforeEach
    void preparar() {
        acesso = mock(AcessoParticipante.class);
        participacoes = mock(ParticipacaoRepository.class);
        visitas = mock(VisitaAgendadaRepository.class);
        solicitacoes = mock(SolicitacaoParticipanteRepository.class);
        usuarios = mock(UsuarioAutenticado.class);
        servico = novoServico(Clock.fixed(INSTANTE, RECIFE));

        usuario = new Usuario();
        usuario.setId(usuarioId);
        Estudo estudo = new Estudo();
        estudo.setStatus(StatusEstudo.EXECUCAO);
        participacao = new Participacao();
        participacao.setId(participacaoId);
        participacao.setEstudo(estudo);
        visita = new VisitaAgendada();
        visita.setId(visitaId);
        visita.setParticipacao(participacao);
        visita.setVisitaPlanejada(new VisitaPlanejada());
        visita.setSituacao(SituacaoVisita.AGENDADA);
        visita.setDataHoraAgendada(AGORA.plusDays(2));
        visita.setAlteradoPor(null);
        visita.setAlteradoEm(AGORA.minusDays(10));

        IdentificadoresDaVisita ids = mock(IdentificadoresDaVisita.class);
        when(ids.getParticipacaoId()).thenReturn(participacaoId);
        when(ids.getVisitaAgendadaId()).thenReturn(visitaId);
        when(acesso.idsDaVisita(usuarioId, visitaId)).thenReturn(ids);
        when(participacoes.buscarComBloqueio(participacaoId)).thenReturn(Optional.of(participacao));
        when(visitas.buscarComBloqueio(visitaId)).thenReturn(Optional.of(visita));
        when(usuarios.buscar(usuarioId)).thenReturn(usuario);
        when(visitas.saveAndFlush(any(VisitaAgendada.class))).thenAnswer(i -> i.getArgument(0));
        when(solicitacoes.saveAndFlush(any(SolicitacaoParticipante.class))).thenAnswer(i -> i.getArgument(0));
    }

    private SolicitacaoParticipanteService novoServico(Clock clock) {
        return new SolicitacaoParticipanteService(acesso, participacoes, visitas, solicitacoes, usuarios, clock);
    }

    private void nadaFoiGravado() {
        verify(visitas, never()).saveAndFlush(any());
        verify(visitas, never()).save(any());
        verify(solicitacoes, never()).saveAndFlush(any());
        verify(solicitacoes, never()).save(any());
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

    // ---------------------------------------------------------------------------------------------------------
    // CT-14: confirmação válida
    // ---------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T124 RQ-06 (CT-14): confirmar grava a hora do Clock e o autor, sem mudar a situação nem a data da visita")
    void confirmarGravaAConfirmacao() {
        LocalDateTime dataAntes = visita.getDataHoraAgendada();

        VisitaAgendada resposta = servico.confirmarPresenca(usuarioId, visitaId);

        assertThat(resposta).isSameAs(visita);
        assertThat(visita.getPresencaConfirmadaEm()).isEqualTo(AGORA);
        assertThat(visita.getAlteradoPor()).isSameAs(usuario);
        assertThat(visita.getAlteradoEm()).isEqualTo(AGORA);
        assertThat(visita.getSituacao()).isEqualTo(SituacaoVisita.AGENDADA);
        assertThat(visita.getDataHoraAgendada()).isEqualTo(dataAntes);
        verify(visitas).saveAndFlush(visita);
        verify(solicitacoes, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("T124 RQ-06 (CT-14): a confirmação é gravada com saveAndFlush uma única vez")
    void confirmarGravaUmaVez() {
        servico.confirmarPresenca(usuarioId, visitaId);

        verify(visitas, org.mockito.Mockito.times(1)).saveAndFlush(any());
        verify(visitas, never()).save(any());
    }

    // ---------------------------------------------------------------------------------------------------------
    // CT-15: pedido válido
    // ---------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T124 RQ-07 (CT-15): o pedido grava todos os campos, com motivo aparado e criadoEm do Clock")
    void pedirGravaOPedido() {
        LocalDate preferida = LocalDate.of(2026, 12, 20);

        SolicitacaoParticipante pedido = servico.pedirReagendamento(usuarioId, visitaId, "  " + MOTIVO + "  ",
                preferida);

        ArgumentCaptor<SolicitacaoParticipante> gravado = ArgumentCaptor.forClass(SolicitacaoParticipante.class);
        verify(solicitacoes).saveAndFlush(gravado.capture());
        assertThat(pedido).isSameAs(gravado.getValue());
        assertThat(pedido.getTipo()).isEqualTo(TipoSolicitacao.REAGENDAMENTO);
        assertThat(pedido.getSituacao()).isEqualTo(SituacaoSolicitacao.PENDENTE);
        assertThat(pedido.getParticipacao()).isSameAs(participacao);
        assertThat(pedido.getVisitaAgendada()).isSameAs(visita);
        assertThat(pedido.getMotivo()).isEqualTo(MOTIVO);
        assertThat(pedido.getDataPreferida()).isEqualTo(preferida);
        assertThat(pedido.getCriadoEm()).isEqualTo(AGORA);
    }

    @Test
    @DisplayName("T124 RQ-07 (CT-15): o pedido não altera a visita nem a grava; data preferida é opcional")
    void pedirNaoTocaNaVisita() {
        LocalDateTime dataAntes = visita.getDataHoraAgendada();

        SolicitacaoParticipante pedido = servico.pedirReagendamento(usuarioId, visitaId, MOTIVO, null);

        assertThat(pedido.getDataPreferida()).isNull();
        assertThat(visita.getDataHoraAgendada()).isEqualTo(dataAntes);
        assertThat(visita.getSituacao()).isEqualTo(SituacaoVisita.AGENDADA);
        assertThat(visita.presencaConfirmada()).isFalse();
        assertThat(visita.getAlteradoEm()).isEqualTo(AGORA.minusDays(10));
        verify(visitas, never()).saveAndFlush(any());
        verify(visitas, never()).save(any());
        verify(usuarios, never()).buscar(any());
    }

    @Test
    @DisplayName("T124 RQ-07: presença já confirmada não impede o pedido de reagendamento")
    void confirmadaPodePedirReagendamento() {
        visita.confirmarPresenca(AGORA.minusDays(1));

        assertThat(servico.pedirReagendamento(usuarioId, visitaId, MOTIVO, null).getSituacao())
                .isEqualTo(SituacaoSolicitacao.PENDENTE);
        assertThat(visita.getPresencaConfirmadaEm()).isEqualTo(AGORA.minusDays(1));
    }

    // ---------------------------------------------------------------------------------------------------------
    // CT-11 e CT-12: sequência das chamadas
    // ---------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T124 RQ-05/06 (CT-11): confirmar segue ids, bloqueio da participação, bloqueio da visita, consulta e gravação")
    void sequenciaDaConfirmacao() {
        servico.confirmarPresenca(usuarioId, visitaId);

        InOrder ordem = inOrder(acesso, participacoes, visitas, solicitacoes, usuarios);
        ordem.verify(acesso).idsDaVisita(usuarioId, visitaId);
        ordem.verify(participacoes).buscarComBloqueio(participacaoId);
        ordem.verify(visitas).buscarComBloqueio(visitaId);
        ordem.verify(solicitacoes).existsByParticipacaoIdAndTipoAndSituacao(participacaoId, TipoSolicitacao.RETIRADA,
                SituacaoSolicitacao.PENDENTE);
        ordem.verify(usuarios).buscar(usuarioId);
        ordem.verify(visitas).saveAndFlush(visita);
    }

    @Test
    @DisplayName("T124 RQ-05/07 (CT-11): pedir segue ids, bloqueios, consultas de pedido e retirada e gravação")
    void sequenciaDoPedido() {
        servico.pedirReagendamento(usuarioId, visitaId, MOTIVO, null);

        InOrder ordem = inOrder(acesso, participacoes, visitas, solicitacoes);
        ordem.verify(acesso).idsDaVisita(usuarioId, visitaId);
        ordem.verify(participacoes).buscarComBloqueio(participacaoId);
        ordem.verify(visitas).buscarComBloqueio(visitaId);
        ordem.verify(solicitacoes).existsByVisitaAgendadaIdAndSituacao(visitaId, SituacaoSolicitacao.PENDENTE);
        ordem.verify(solicitacoes).existsByParticipacaoIdAndTipoAndSituacao(participacaoId, TipoSolicitacao.RETIRADA,
                SituacaoSolicitacao.PENDENTE);
        ordem.verify(solicitacoes).saveAndFlush(any(SolicitacaoParticipante.class));
    }

    @Test
    @DisplayName("T124 RQ-05 (CT-12): as escritas nunca carregam participação nem visita por outro caminho antes do bloqueio")
    void escritasNaoCarregamEntidadesPorOutroCaminho() {
        servico.confirmarPresenca(usuarioId, visitaId);
        servico.pedirReagendamento(usuarioId, visitaId, MOTIVO, null);

        verify(acesso, never()).participacoesDe(any());
        verify(acesso, never()).participacaoPorId(any(), any());
        verify(acesso, never()).participacaoDoEstudo(any(), any());
        verify(participacoes, never()).findById(any());
        verify(visitas, never()).findById(any());
        verify(visitas, never()).buscarParaReagendar(any());
        verify(visitas, never()).getReferenceById(any());
        verify(participacoes, never()).getReferenceById(any());
    }

    @Test
    @DisplayName("T124 RQ-06 (CT-11): o Clock é lido depois dos bloqueios, porque a espera pode atravessar o horário da visita")
    void relogioELidoDepoisDosBloqueios() {
        Clock relogio = mock(Clock.class);
        when(relogio.instant()).thenReturn(INSTANTE);
        when(relogio.getZone()).thenReturn(RECIFE);
        servico = novoServico(relogio);

        servico.confirmarPresenca(usuarioId, visitaId);

        InOrder ordem = inOrder(visitas, relogio);
        ordem.verify(visitas).buscarComBloqueio(visitaId);
        ordem.verify(relogio, org.mockito.Mockito.atLeastOnce()).instant();
    }

    // ---------------------------------------------------------------------------------------------------------
    // CT-13: 404
    // ---------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T124 RQ-05 (CT-13): visita inexistente ou de outra conta (ids) dá 404 e não bloqueia nem grava nada")
    void visitaDeOutraContaDa404() {
        UUID outra = UUID.randomUUID();
        when(acesso.idsDaVisita(usuarioId, outra))
                .thenThrow(new RecursoNaoEncontradoException("Visita agendada não encontrada: " + outra));

        assertThatThrownBy(() -> servico.confirmarPresenca(usuarioId, outra))
                .isInstanceOf(RecursoNaoEncontradoException.class);
        assertThatThrownBy(() -> servico.pedirReagendamento(usuarioId, outra, MOTIVO, null))
                .isInstanceOf(RecursoNaoEncontradoException.class);

        verifyNoInteractions(participacoes, solicitacoes, usuarios);
        verify(visitas, never()).buscarComBloqueio(any());
        nadaFoiGravado();
    }

    @Test
    @DisplayName("T124 RQ-05 (CT-13): participação que sumiu entre a projeção e o bloqueio dá 404 sem bloquear a visita")
    void participacaoSumiuDa404() {
        when(participacoes.buscarComBloqueio(participacaoId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.confirmarPresenca(usuarioId, visitaId))
                .isInstanceOf(RecursoNaoEncontradoException.class)
                .hasMessage("Visita agendada não encontrada: " + visitaId);
        assertThatThrownBy(() -> servico.pedirReagendamento(usuarioId, visitaId, MOTIVO, null))
                .isInstanceOf(RecursoNaoEncontradoException.class);

        verify(visitas, never()).buscarComBloqueio(any());
        nadaFoiGravado();
    }

    @Test
    @DisplayName("T124 RQ-05 (CT-13): visita que sumiu entre a projeção e o bloqueio dá 404 e não grava")
    void visitaSumiuDa404() {
        when(visitas.buscarComBloqueio(visitaId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.confirmarPresenca(usuarioId, visitaId))
                .isInstanceOf(RecursoNaoEncontradoException.class);
        assertThatThrownBy(() -> servico.pedirReagendamento(usuarioId, visitaId, MOTIVO, null))
                .isInstanceOf(RecursoNaoEncontradoException.class);

        nadaFoiGravado();
    }

    // ---------------------------------------------------------------------------------------------------------
    // CT-16: retirada pendente
    // ---------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T124 RQ-09 (CT-16): a retirada pendente é consultada por RETIRADA e PENDENTE e recusa as duas ações")
    void retiradaPendenteRecusaAsDuasAcoes() {
        when(solicitacoes.existsByParticipacaoIdAndTipoAndSituacao(participacaoId, TipoSolicitacao.RETIRADA,
                SituacaoSolicitacao.PENDENTE)).thenReturn(true);

        assertThatThrownBy(() -> servico.confirmarPresenca(usuarioId, visitaId))
                .isInstanceOf(ConflitoRegraException.class)
                .extracting(e -> codigoDe(e)).isEqualTo("RETIRADA_PENDENTE");
        assertThatThrownBy(() -> servico.pedirReagendamento(usuarioId, visitaId, MOTIVO, null))
                .isInstanceOf(ConflitoRegraException.class)
                .extracting(e -> codigoDe(e)).isEqualTo("RETIRADA_PENDENTE");

        nadaFoiGravado();
        assertThat(visita.presencaConfirmada()).isFalse();
    }

    @Test
    @DisplayName("T124 RQ-09 (CT-16): só a retirada pendente da própria participação conta (outro tipo ou situação não bloqueia)")
    void soARetiradaPendenteBloqueia() {
        // Um pedido de reagendamento pendente em outra visita não é retirada: a consulta é por tipo RETIRADA
        when(solicitacoes.existsByParticipacaoIdAndTipoAndSituacao(participacaoId, TipoSolicitacao.REAGENDAMENTO,
                SituacaoSolicitacao.PENDENTE)).thenReturn(true);
        when(solicitacoes.existsByParticipacaoIdAndTipoAndSituacao(participacaoId, TipoSolicitacao.RETIRADA,
                SituacaoSolicitacao.ATENDIDA)).thenReturn(true);

        assertThat(servico.confirmarPresenca(usuarioId, visitaId).presencaConfirmada()).isTrue();
    }

    // ---------------------------------------------------------------------------------------------------------
    // CT-17: cada falha pelo serviço, sem gravar
    // ---------------------------------------------------------------------------------------------------------

    @ParameterizedTest(name = "visita {0}")
    @EnumSource(value = SituacaoVisita.class, names = { "REALIZADA", "AUSENTE", "CANCELADA" })
    @DisplayName("T124 RQ-01/02 (CT-17): visita com desfecho dá 409 VISITA_NAO_ESTA_AGENDADA nas duas ações, sem gravar")
    void visitaComDesfechoNaoAceita(SituacaoVisita situacao) {
        visita.setSituacao(situacao);

        assertThatThrownBy(() -> servico.confirmarPresenca(usuarioId, visitaId))
                .extracting(e -> codigoDe(e)).isEqualTo("VISITA_NAO_ESTA_AGENDADA");
        assertThatThrownBy(() -> servico.pedirReagendamento(usuarioId, visitaId, MOTIVO, null))
                .extracting(e -> codigoDe(e)).isEqualTo("VISITA_NAO_ESTA_AGENDADA");

        nadaFoiGravado();
        assertThat(visita.presencaConfirmada()).isFalse();
    }

    @Test
    @DisplayName("T124 RQ-01/02 (CT-17): visita que já passou, no minuto exato ou antes, dá 409 VISITA_JA_OCORREU")
    void visitaQueJaPassou() {
        for (LocalDateTime horario : List.of(AGORA, AGORA.minusMinutes(1), AGORA.minusDays(3))) {
            visita.setDataHoraAgendada(horario);
            assertThatThrownBy(() -> servico.confirmarPresenca(usuarioId, visitaId))
                    .extracting(e -> codigoDe(e)).isEqualTo("VISITA_JA_OCORREU");
            assertThatThrownBy(() -> servico.pedirReagendamento(usuarioId, visitaId, MOTIVO, null))
                    .extracting(e -> codigoDe(e)).isEqualTo("VISITA_JA_OCORREU");
        }
        nadaFoiGravado();
    }

    @ParameterizedTest(name = "estudo em {0}")
    @EnumSource(value = StatusEstudo.class, names = { "PLANEJAMENTO", "ENCERRADO" })
    @DisplayName("T124 RQ-01/02 (CT-17): estudo fora de recrutamento ou execução dá 409, lido da participação bloqueada")
    void estudoForaDoPeriodo(StatusEstudo status) {
        participacao.getEstudo().setStatus(status);

        assertThatThrownBy(() -> servico.confirmarPresenca(usuarioId, visitaId))
                .extracting(e -> codigoDe(e)).isEqualTo("ESTUDO_FORA_DE_RECRUTAMENTO_OU_EXECUCAO");
        assertThatThrownBy(() -> servico.pedirReagendamento(usuarioId, visitaId, MOTIVO, null))
                .extracting(e -> codigoDe(e)).isEqualTo("ESTUDO_FORA_DE_RECRUTAMENTO_OU_EXECUCAO");

        nadaFoiGravado();
    }

    @Test
    @DisplayName("T124 RQ-01/02 (CT-17): participante retirado dá 409 PARTICIPANTE_RETIRADO nas duas ações")
    void participanteRetirado() {
        participacao.retirar();

        assertThatThrownBy(() -> servico.confirmarPresenca(usuarioId, visitaId))
                .extracting(e -> codigoDe(e)).isEqualTo("PARTICIPANTE_RETIRADO");
        assertThatThrownBy(() -> servico.pedirReagendamento(usuarioId, visitaId, MOTIVO, null))
                .extracting(e -> codigoDe(e)).isEqualTo("PARTICIPANTE_RETIRADO");

        nadaFoiGravado();
    }

    @Test
    @DisplayName("T124 RQ-01 (CT-17): presença já confirmada dá 409 PRESENCA_JA_CONFIRMADA e mantém a primeira hora")
    void presencaJaConfirmada() {
        LocalDateTime primeira = AGORA.minusHours(5);
        visita.confirmarPresenca(primeira);

        assertThatThrownBy(() -> servico.confirmarPresenca(usuarioId, visitaId))
                .extracting(e -> codigoDe(e)).isEqualTo("PRESENCA_JA_CONFIRMADA");

        assertThat(visita.getPresencaConfirmadaEm()).isEqualTo(primeira);
        nadaFoiGravado();
    }

    @Test
    @DisplayName("T124 RQ-02 (CT-17): pedido pendente na visita dá 409 PEDIDO_REAGENDAMENTO_PENDENTE e não cria outro")
    void pedidoPendenteNaVisita() {
        when(solicitacoes.existsByVisitaAgendadaIdAndSituacao(visitaId, SituacaoSolicitacao.PENDENTE))
                .thenReturn(true);

        assertThatThrownBy(() -> servico.pedirReagendamento(usuarioId, visitaId, MOTIVO, null))
                .extracting(e -> codigoDe(e)).isEqualTo("PEDIDO_REAGENDAMENTO_PENDENTE");

        nadaFoiGravado();
    }

    @Test
    @DisplayName("T124 RQ-02 (CT-17): a unicidade do pedido pendente é por visita (a consulta usa o id da visita, e não da participação)")
    void unicidadeDoPedidoEPorVisita() {
        servico.pedirReagendamento(usuarioId, visitaId, MOTIVO, null);

        verify(solicitacoes).existsByVisitaAgendadaIdAndSituacao(eq(visitaId), eq(SituacaoSolicitacao.PENDENTE));
        verify(solicitacoes, never()).findByParticipacaoIdAndSituacao(any(), any());
    }

    @ParameterizedTest(name = "motivo [{0}]")
    @org.junit.jupiter.params.provider.NullSource
    @org.junit.jupiter.params.provider.ValueSource(strings = { "", "    ", "abcd", "  abcd  " })
    @DisplayName("T124 RQ-02 (CT-17): motivo ausente ou curto dá 400 MOTIVO_OBRIGATORIO e não grava")
    void motivoInvalido(String motivo) {
        assertThatThrownBy(() -> servico.pedirReagendamento(usuarioId, visitaId, motivo, null))
                .isInstanceOf(ValidacaoRegraException.class)
                .extracting(e -> codigoDe(e)).isEqualTo("MOTIVO_OBRIGATORIO");

        nadaFoiGravado();
    }

    @Test
    @DisplayName("T124 RQ-02 (CT-17, D2): motivo com mais de 500 caracteres dá 400 VALIDACAO_CAMPOS em vez de erro do banco")
    void motivoLongoDemais() {
        assertThatThrownBy(() -> servico.pedirReagendamento(usuarioId, visitaId, "a".repeat(501), null))
                .extracting(e -> codigoDe(e)).isEqualTo("VALIDACAO_CAMPOS");

        nadaFoiGravado();
    }

    @Test
    @DisplayName("T124 RQ-02 (CT-17): data preferida anterior a hoje dá 400 DATA_PREFERIDA_NO_PASSADO e não grava")
    void dataPreferidaNoPassado() {
        assertThatThrownBy(() -> servico.pedirReagendamento(usuarioId, visitaId, MOTIVO, LocalDate.of(2026, 11, 30)))
                .isInstanceOf(ValidacaoRegraException.class)
                .extracting(e -> codigoDe(e)).isEqualTo("DATA_PREFERIDA_NO_PASSADO");

        nadaFoiGravado();
    }

    @Test
    @DisplayName("T124 RQ-06 (CT-17): conta do token sem usuário correspondente dá 404 e a confirmação não é gravada")
    void usuarioInexistenteNaoGrava() {
        when(usuarios.buscar(usuarioId)).thenThrow(new RecursoNaoEncontradoException("Usuário não encontrado"));

        assertThatThrownBy(() -> servico.confirmarPresenca(usuarioId, visitaId))
                .isInstanceOf(RecursoNaoEncontradoException.class);

        nadaFoiGravado();
    }

    // ---------------------------------------------------------------------------------------------------------
    // Falhas do banco
    // ---------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T124 RQ-06: perda de versão ao gravar a confirmação vira 409 VISITA_ALTERADA_CONCORRENTEMENTE")
    void versaoPerdidaNaConfirmacao() {
        when(visitas.saveAndFlush(any(VisitaAgendada.class)))
                .thenThrow(new OptimisticLockingFailureException("versão"));

        assertThatThrownBy(() -> servico.confirmarPresenca(usuarioId, visitaId))
                .isInstanceOf(ConflitoRegraException.class)
                .extracting(e -> codigoDe(e)).isEqualTo("VISITA_ALTERADA_CONCORRENTEMENTE");
    }

    @Test
    @DisplayName("T124 RQ-06: falha de bloqueio do banco ao gravar também vira 409 VISITA_ALTERADA_CONCORRENTEMENTE")
    void bloqueioFalhaNaConfirmacao() {
        when(visitas.saveAndFlush(any(VisitaAgendada.class))).thenThrow(new CannotAcquireLockException("lock"));

        assertThatThrownBy(() -> servico.confirmarPresenca(usuarioId, visitaId))
                .isInstanceOf(ConflitoRegraException.class)
                .extracting(e -> codigoDe(e)).isEqualTo("VISITA_ALTERADA_CONCORRENTEMENTE");
    }

    @Test
    @DisplayName("T124 RQ-07: erro de integridade do banco ao gravar o pedido não é escondido (sobe como está)")
    void erroDeIntegridadeNoPedidoSobe() {
        when(solicitacoes.saveAndFlush(any(SolicitacaoParticipante.class)))
                .thenThrow(new DataIntegrityViolationException("chk_solicitacoes"));

        assertThatThrownBy(() -> servico.pedirReagendamento(usuarioId, visitaId, MOTIVO, null))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    // ---------------------------------------------------------------------------------------------------------
    // CT-18: relógio e fuso
    // ---------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T124 RQ-06/07 (CT-18): 'agora' e 'hoje' saem do fuso do Clock, não do relógio da máquina")
    void agoraEHojeSaemDoFusoDoClock() {
        // 02/12 01:30 UTC = 01/12 22:30 em Recife: "hoje" é 01/12 no fuso da aplicação, e 02/12 na UTC
        Instant instante = Instant.parse("2026-12-02T01:30:00Z");
        servico = novoServico(Clock.fixed(instante, RECIFE));
        visita.setDataHoraAgendada(LocalDateTime.of(2026, 12, 3, 9, 0));

        SolicitacaoParticipante pedido = servico.pedirReagendamento(usuarioId, visitaId, MOTIVO,
                LocalDate.of(2026, 12, 1));

        assertThat(pedido.getCriadoEm()).isEqualTo(LocalDateTime.of(2026, 12, 1, 22, 30));
        assertThat(pedido.getDataPreferida()).isEqualTo(LocalDate.of(2026, 12, 1));
    }

    @Test
    @DisplayName("T124 RQ-06 (CT-18): o mesmo instante em outro fuso muda 'hoje' e recusa a mesma data preferida")
    void omesmoInstanteEmOutroFuso() {
        Instant instante = Instant.parse("2026-12-02T01:30:00Z");
        servico = novoServico(Clock.fixed(instante, ZoneId.of("UTC")));
        visita.setDataHoraAgendada(LocalDateTime.of(2026, 12, 3, 9, 0));

        assertThatThrownBy(() -> servico.pedirReagendamento(usuarioId, visitaId, MOTIVO, LocalDate.of(2026, 12, 1)))
                .extracting(e -> codigoDe(e)).isEqualTo("DATA_PREFERIDA_NO_PASSADO");
    }

    @Test
    @DisplayName("T124 RQ-06 (CT-18): a visita que começa um minuto depois do 'agora' do Clock ainda aceita a confirmação")
    void umMinutoAntesAindaConfirma() {
        visita.setDataHoraAgendada(AGORA.plusMinutes(1));

        assertThat(servico.confirmarPresenca(usuarioId, visitaId).getPresencaConfirmadaEm()).isEqualTo(AGORA);
    }

    // ---------------------------------------------------------------------------------------------------------
    // CT-19: listar
    // ---------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T124 RQ-08 (CT-19): conta sem participação recebe lista vazia sem consultar as solicitações")
    void listarSemParticipacao() {
        when(acesso.participacoesDe(usuarioId)).thenReturn(List.of());

        assertThat(servico.listar(usuarioId)).isEmpty();

        verifyNoInteractions(solicitacoes);
    }

    @Test
    @DisplayName("T124 RQ-08 (CT-19): com duas participações, consulta os ids de todas e mantém a ordem do repositório")
    void listarComDuasParticipacoes() {
        Participacao outra = new Participacao();
        UUID outraId = UUID.randomUUID();
        outra.setId(outraId);
        when(acesso.participacoesDe(usuarioId)).thenReturn(List.of(participacao, outra));
        SolicitacaoParticipante recente = new SolicitacaoParticipante();
        SolicitacaoParticipante antiga = new SolicitacaoParticipante();
        when(solicitacoes.listarDasParticipacoes(any())).thenReturn(List.of(recente, antiga));

        assertThat(servico.listar(usuarioId)).containsExactly(recente, antiga);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<java.util.Collection<UUID>> ids = ArgumentCaptor.forClass(java.util.Collection.class);
        verify(solicitacoes).listarDasParticipacoes(ids.capture());
        assertThat(ids.getValue()).containsExactlyInAnyOrder(participacaoId, outraId);
    }

    @Test
    @DisplayName("T124 RQ-08: usuário nulo (sem token) recebe lista vazia, não erro")
    void listarSemUsuario() {
        when(acesso.participacoesDe(null)).thenReturn(List.of());

        assertThat(servico.listar(null)).isEmpty();
        verifyNoMoreInteractions(solicitacoes);
    }

    // ---------------------------------------------------------------------------------------------------------
    // T136 (RF20): pedido de retirada
    // ---------------------------------------------------------------------------------------------------------

    private final UUID estudoId = UUID.randomUUID();

    private void nadaFoiGravadoNoPedidoDeRetirada() {
        verify(solicitacoes, never()).saveAndFlush(any());
        verify(solicitacoes, never()).save(any());
        verify(participacoes, never()).saveAndFlush(any());
        verify(participacoes, never()).save(any());
        verify(visitas, never()).saveAndFlush(any());
        verify(visitas, never()).save(any());
    }

    private void contaTemAParticipacaoNoEstudo() {
        when(acesso.idDaParticipacaoNoEstudo(usuarioId, estudoId)).thenReturn(participacaoId);
    }

    @Test
    @DisplayName("T136 RQ-01/03/04: o pedido de retirada pega só o id, bloqueia a participação e grava PENDENTE sem visita")
    void pedirRetiradaGravaOPedido() {
        contaTemAParticipacaoNoEstudo();

        SolicitacaoParticipante pedido = servico.pedirRetirada(usuarioId, estudoId, true, "  Mudança de cidade  ");

        assertThat(pedido.getTipo()).isEqualTo(TipoSolicitacao.RETIRADA);
        assertThat(pedido.getSituacao()).isEqualTo(SituacaoSolicitacao.PENDENTE);
        assertThat(pedido.getMotivo()).isEqualTo("Mudança de cidade");
        assertThat(pedido.getVisitaAgendada()).isNull();
        assertThat(pedido.getDataPreferida()).isNull();
        assertThat(pedido.getParticipacao()).isSameAs(participacao);
        assertThat(pedido.getCriadoEm()).isEqualTo(AGORA);

        InOrder ordem = inOrder(acesso, participacoes, solicitacoes);
        ordem.verify(acesso).idDaParticipacaoNoEstudo(usuarioId, estudoId);
        ordem.verify(participacoes).buscarComBloqueio(participacaoId);
        ordem.verify(solicitacoes).saveAndFlush(any(SolicitacaoParticipante.class));
        // não carrega a participação por outro caminho antes do bloqueio
        verify(acesso, never()).participacaoDoEstudo(any(), any());
        verify(acesso, never()).participacoesDe(any());
        verify(participacoes, never()).findById(any());
        verify(participacoes, never()).getReferenceById(any());
    }

    @Test
    @DisplayName("T136 RQ-04: o pedido não muda a participação nem as visitas")
    void pedirRetiradaNaoMudaNada() {
        contaTemAParticipacaoNoEstudo();

        servico.pedirRetirada(usuarioId, estudoId, true, null);

        assertThat(participacao.estaRetirada()).isFalse();
        assertThat(visita.getSituacao()).isEqualTo(SituacaoVisita.AGENDADA);
        verify(participacoes, never()).saveAndFlush(any());
        verify(visitas, never()).saveAndFlush(any());
        verify(visitas, never()).save(any());
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"", "   "})
    @DisplayName("T136 RQ-03: motivo vazio ou em branco vira nulo, sem erro")
    void motivoVazioViraNulo(String motivo) {
        contaTemAParticipacaoNoEstudo();

        assertThat(servico.pedirRetirada(usuarioId, estudoId, true, motivo).getMotivo()).isNull();
    }

    @Test
    @DisplayName("T136 RQ-03: motivo com 500 caracteres passa; com 501 dá 400 VALIDACAO_CAMPOS e não grava")
    void motivoNoLimiteEAcima() {
        contaTemAParticipacaoNoEstudo();

        assertThat(servico.pedirRetirada(usuarioId, estudoId, true, "m".repeat(500)).getMotivo()).hasSize(500);

        assertThatThrownBy(() -> servico.pedirRetirada(usuarioId, estudoId, true, "m".repeat(501)))
                .isInstanceOf(ValidacaoRegraException.class)
                .extracting(e -> codigoDe(e)).isEqualTo("VALIDACAO_CAMPOS");
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.NullSource
    @org.junit.jupiter.params.provider.ValueSource(booleans = false)
    @DisplayName("T136 RQ-02: sem ciência dos efeitos (nula ou falsa) dá 400 CIENCIA_OBRIGATORIA e não grava")
    void semCiencia(Boolean ciencia) {
        contaTemAParticipacaoNoEstudo();

        assertThatThrownBy(() -> servico.pedirRetirada(usuarioId, estudoId, ciencia, "Mudança de cidade"))
                .isInstanceOf(ValidacaoRegraException.class)
                .extracting(e -> codigoDe(e)).isEqualTo("CIENCIA_OBRIGATORIA");

        nadaFoiGravadoNoPedidoDeRetirada();
    }

    @Test
    @DisplayName("T136 RQ-02: estudo encerrado dá 409 ESTUDO_ENCERRADO e não grava")
    void estudoEncerrado() {
        contaTemAParticipacaoNoEstudo();
        participacao.getEstudo().setStatus(StatusEstudo.ENCERRADO);

        assertThatThrownBy(() -> servico.pedirRetirada(usuarioId, estudoId, true, null))
                .isInstanceOf(ConflitoRegraException.class)
                .extracting(e -> codigoDe(e)).isEqualTo("ESTUDO_ENCERRADO");

        nadaFoiGravadoNoPedidoDeRetirada();
    }

    @Test
    @DisplayName("T136 RQ-02: participação já retirada dá 409 PARTICIPANTE_JA_RETIRADO e não grava")
    void participanteJaRetirado() {
        contaTemAParticipacaoNoEstudo();
        participacao.retirar();

        assertThatThrownBy(() -> servico.pedirRetirada(usuarioId, estudoId, true, null))
                .isInstanceOf(ConflitoRegraException.class)
                .extracting(e -> codigoDe(e)).isEqualTo("PARTICIPANTE_JA_RETIRADO");

        nadaFoiGravadoNoPedidoDeRetirada();
    }

    @Test
    @DisplayName("T136 RQ-02: segundo pedido pendente dá 409 PEDIDO_RETIRADA_PENDENTE e não grava")
    void pedidoDeRetiradaDuplicado() {
        contaTemAParticipacaoNoEstudo();
        when(solicitacoes.existsByParticipacaoIdAndTipoAndSituacao(participacaoId, TipoSolicitacao.RETIRADA,
                SituacaoSolicitacao.PENDENTE)).thenReturn(true);

        assertThatThrownBy(() -> servico.pedirRetirada(usuarioId, estudoId, true, null))
                .isInstanceOf(ConflitoRegraException.class)
                .extracting(e -> codigoDe(e)).isEqualTo("PEDIDO_RETIRADA_PENDENTE");

        nadaFoiGravadoNoPedidoDeRetirada();
    }

    @Test
    @DisplayName("T136 RQ-02: com tudo errado, o primeiro código da ordem é o devolvido (encerrado antes de retirado, retirado antes de duplicado)")
    void ordemDosCodigosNoServico() {
        contaTemAParticipacaoNoEstudo();
        participacao.getEstudo().setStatus(StatusEstudo.ENCERRADO);
        participacao.retirar();
        when(solicitacoes.existsByParticipacaoIdAndTipoAndSituacao(participacaoId, TipoSolicitacao.RETIRADA,
                SituacaoSolicitacao.PENDENTE)).thenReturn(true);

        assertThatThrownBy(() -> servico.pedirRetirada(usuarioId, estudoId, false, "m".repeat(501)))
                .extracting(e -> codigoDe(e)).isEqualTo("ESTUDO_ENCERRADO");

        participacao.getEstudo().setStatus(StatusEstudo.EXECUCAO);
        assertThatThrownBy(() -> servico.pedirRetirada(usuarioId, estudoId, false, "m".repeat(501)))
                .extracting(e -> codigoDe(e)).isEqualTo("PARTICIPANTE_JA_RETIRADO");
    }

    @Test
    @DisplayName("T136 RQ-06: reagendamento pendente não impede o pedido de retirada e continua pendente")
    void reagendamentoPendenteContinuaPendente() {
        contaTemAParticipacaoNoEstudo();
        when(solicitacoes.existsByParticipacaoIdAndTipoAndSituacao(participacaoId, TipoSolicitacao.REAGENDAMENTO,
                SituacaoSolicitacao.PENDENTE)).thenReturn(true);

        assertThat(servico.pedirRetirada(usuarioId, estudoId, true, null).getTipo()).isEqualTo(TipoSolicitacao.RETIRADA);

        // só a consulta da retirada pendente; nenhum pedido de reagendamento é lido nem alterado
        verify(solicitacoes).existsByParticipacaoIdAndTipoAndSituacao(participacaoId, TipoSolicitacao.RETIRADA,
                SituacaoSolicitacao.PENDENTE);
        verify(solicitacoes, never()).existsByParticipacaoIdAndTipoAndSituacao(participacaoId,
                TipoSolicitacao.REAGENDAMENTO, SituacaoSolicitacao.PENDENTE);
        verify(solicitacoes, never()).findByParticipacaoIdAndSituacao(any(), any());
    }

    @Test
    @DisplayName("T136 RQ-01: estudo de outra conta (ou inexistente) dá 404 e nada é bloqueado nem gravado")
    void estudoDeOutraContaDa404() {
        when(acesso.idDaParticipacaoNoEstudo(usuarioId, estudoId))
                .thenThrow(new RecursoNaoEncontradoException("Recurso não encontrado"));

        assertThatThrownBy(() -> servico.pedirRetirada(usuarioId, estudoId, true, null))
                .isInstanceOf(RecursoNaoEncontradoException.class);

        verifyNoInteractions(participacoes);
        nadaFoiGravadoNoPedidoDeRetirada();
    }

    @Test
    @DisplayName("T136 RQ-01: participação que sumiu entre a consulta do id e o bloqueio dá 404")
    void participacaoSumiuNoPedidoDeRetirada() {
        contaTemAParticipacaoNoEstudo();
        when(participacoes.buscarComBloqueio(participacaoId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.pedirRetirada(usuarioId, estudoId, true, null))
                .isInstanceOf(RecursoNaoEncontradoException.class);

        nadaFoiGravadoNoPedidoDeRetirada();
    }
}
