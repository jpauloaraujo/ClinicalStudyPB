package UEPB.ESWII.ClinicalStudyPB.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import org.hibernate.Hibernate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import UEPB.ESWII.ClinicalStudyPB.domain.enums.SolicitanteRetirada;
import UEPB.ESWII.ClinicalStudyPB.domain.model.SolicitacaoParticipante;
import UEPB.ESWII.ClinicalStudyPB.domain.model.Usuario;
import UEPB.ESWII.ClinicalStudyPB.domain.regra.RegraSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.repository.ParticipacaoRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.SolicitacaoParticipanteRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.SolicitacaoParticipanteRepository.IdentificadoresDaSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.repository.VisitaAgendadaRepository;

/**
 * Atendimento e recusa de solicitações de reagendamento pelo coordenador (RF19, regra 3; T130) e
 * efetivação de pedidos de retirada pelo coordenador (RF20; T138).
 *
 * <h2>Sequência e ordem de bloqueio ("ids, bloqueio, validação")</h2>
 * <ol>
 *   <li>obtém por projeção só {@code participacaoId}, {@code visitaAgendadaId} e {@code tipo}, sem carregar entidades
 *       (404 se inexistente);</li>
 *   <li>valida o {@code tipo} (que é imutável): atendimento recusa retirada ({@code TIPO_DE_SOLICITACAO_INCOMPATIVEL}),
 *       recusa bloqueia retirada ({@code RETIRADA_NAO_PODE_SER_RECUSADA}) e efetivação exige retirada
 *       ({@code TIPO_DE_SOLICITACAO_INCOMPATIVEL});</li>
 *   <li>bloqueia na ordem fixa <b>participação → visita agendada → solicitação</b> ({@code PESSIMISTIC_WRITE});</li>
 *   <li>só então confere {@code PENDENTE} ({@code SOLICITACAO_JA_RESPONDIDA}) e executa a operação:
 *       no atendimento, delega o reagendamento ao serviço da T75 ({@link AgendamentoService#reagendar}, que também
 *       limpa a confirmação de presença) e marca {@code ATENDIDA} na mesma transação; na recusa, valida a resposta
 *       ({@code RESPOSTA_OBRIGATORIA}) e marca {@code RECUSADA} sem alterar a visita; na efetivação de retirada,
 *       delega ao {@link RetiradaService#registrar} e marca {@code ATENDIDA} na mesma transação.</li>
 * </ol>
 *
 * <p>Qualquer erro reverte a transação inteira. As associações necessárias para {@code SolicitacaoResponse}
 * são inicializadas antes de sair da transação ({@code spring.jpa.open-in-view=false}).</p>
 */
@Service
public class AtendimentoSolicitacaoService {

    private final SolicitacaoParticipanteRepository solicitacoes;
    private final ParticipacaoRepository participacoes;
    private final VisitaAgendadaRepository visitas;
    private final AgendamentoService agendamentoService;
    private final RetiradaService retiradaService;
    private final UsuarioAutenticado usuarios;
    private final Clock clock;

    public AtendimentoSolicitacaoService(SolicitacaoParticipanteRepository solicitacoes,
            ParticipacaoRepository participacoes, VisitaAgendadaRepository visitas,
            AgendamentoService agendamentoService, RetiradaService retiradaService,
            UsuarioAutenticado usuarios, Clock clock) {
        this.solicitacoes = solicitacoes;
        this.participacoes = participacoes;
        this.visitas = visitas;
        this.agendamentoService = agendamentoService;
        this.retiradaService = retiradaService;
        this.usuarios = usuarios;
        this.clock = clock;
    }

    /**
     * Atende um pedido de reagendamento em uma única transação: reagenda a visita pelas regras do RF12 (limpando a
     * confirmação de presença) e marca o pedido como {@code ATENDIDA} com quem respondeu e quando (RQ-T130-01 a 04).
     *
     * @throws RecursoNaoEncontradoException 404 se a solicitação não existir
     * @throws ConflitoRegraException        409 ({@code TIPO_DE_SOLICITACAO_INCOMPATIVEL},
     *                                       {@code SOLICITACAO_JA_RESPONDIDA} ou regra do RF12)
     * @throws ValidacaoRegraException       400 ({@code DATA_NO_PASSADO})
     */
    @Transactional
    public SolicitacaoParticipante atender(UUID solicitacaoId, LocalDateTime dataHora, UUID usuarioId) {
        IdentificadoresDaSolicitacao ids = obterIdentificadores(solicitacaoId);
        RegraSolicitacao.validarTipoParaAtendimentoReagendamento(ids.getTipo());

        SolicitacaoParticipante solicitacao = bloquearEmOrdem(solicitacaoId, ids);
        RegraSolicitacao.validarPendente(solicitacao);

        agendamentoService.reagendar(ids.getVisitaAgendadaId(), dataHora, usuarioId);

        Usuario autor = usuarios.buscar(usuarioId);
        LocalDateTime agora = LocalDateTime.now(clock);
        solicitacao.atender(autor, agora);
        SolicitacaoParticipante salva = solicitacoes.saveAndFlush(solicitacao);
        inicializarParaResposta(salva);
        return salva;
    }

    /**
     * Recusa um pedido de reagendamento com resposta obrigatória (5 a 500 caracteres após {@code trim}), sem alterar
     * a visita agendada (RQ-T130-06 e 07). Pedidos de retirada não podem ser recusados (regra 5).
     *
     * @throws RecursoNaoEncontradoException 404 se a solicitação não existir
     * @throws ConflitoRegraException        409 ({@code RETIRADA_NAO_PODE_SER_RECUSADA} ou
     *                                       {@code SOLICITACAO_JA_RESPONDIDA})
     * @throws ValidacaoRegraException       400 ({@code RESPOSTA_OBRIGATORIA} ou {@code VALIDACAO_CAMPOS})
     */
    @Transactional
    public SolicitacaoParticipante recusar(UUID solicitacaoId, String resposta, UUID usuarioId) {
        IdentificadoresDaSolicitacao ids = obterIdentificadores(solicitacaoId);
        RegraSolicitacao.validarTipoParaRecusa(ids.getTipo());

        SolicitacaoParticipante solicitacao = bloquearEmOrdem(solicitacaoId, ids);
        RegraSolicitacao.validarPendente(solicitacao);

        String respostaAparada = RegraSolicitacao.validarRespostaRecusa(resposta);

        Usuario autor = usuarios.buscar(usuarioId);
        LocalDateTime agora = LocalDateTime.now(clock);
        solicitacao.recusar(respostaAparada, autor, agora);
        SolicitacaoParticipante salva = solicitacoes.saveAndFlush(solicitacao);
        inicializarParaResposta(salva);
        return salva;
    }

    /**
     * Efetiva um pedido de retirada {@code PENDENTE} em uma única transação (T138): chama o registro de retirada do
     * RF16 com o solicitante sempre {@code PARTICIPANTE} (definido aqui, nunca pelo corpo). O próprio
     * {@link RetiradaService#registrar} cancela as visitas futuras, marca este pedido como {@code ATENDIDA} com quem
     * respondeu e quando, e recusa os reagendamentos pendentes com a resposta "participante retirado".
     *
     * <p>Ordem: 404, {@code TIPO_DE_SOLICITACAO_INCOMPATIVEL}, {@code SOLICITACAO_JA_RESPONDIDA} e, por fim, as regras
     * do RF16 ({@code PARTICIPANTE_JA_RETIRADO}, {@code ESTUDO_ENCERRADO}, {@code MOTIVO_OBRIGATORIO},
     * {@code DATA_RETIRADA_FUTURA}). Qualquer falha desfaz tudo (RQ-T138-09).</p>
     *
     * @return a retirada gravada e a quantidade de visitas canceladas
     */
    @Transactional
    public RetiradaService.ResultadoRetirada efetivarRetirada(UUID solicitacaoId, String motivo,
            LocalDate dataRetirada, UUID usuarioId) {
        IdentificadoresDaSolicitacao ids = obterIdentificadores(solicitacaoId);
        RegraSolicitacao.validarTipoParaEfetivacaoRetirada(ids.getTipo());

        SolicitacaoParticipante solicitacao = bloquearEmOrdem(solicitacaoId, ids);
        RegraSolicitacao.validarPendente(solicitacao);

        return retiradaService.registrar(ids.getParticipacaoId(),
                new RetiradaService.ComandoRetirada(motivo, SolicitanteRetirada.PARTICIPANTE, dataRetirada),
                usuarioId);
    }

    private IdentificadoresDaSolicitacao obterIdentificadores(UUID solicitacaoId) {
        return solicitacoes.identificadores(solicitacaoId)
                .orElseThrow(() -> solicitacaoNaoEncontrada(solicitacaoId));
    }

    /** Bloqueia participação → visita (se houver) → solicitação, na ordem das convenções da Sprint 4. */
    private SolicitacaoParticipante bloquearEmOrdem(UUID solicitacaoId, IdentificadoresDaSolicitacao ids) {
        participacoes.buscarComBloqueio(ids.getParticipacaoId())
                .orElseThrow(() -> solicitacaoNaoEncontrada(solicitacaoId));
        if (ids.getVisitaAgendadaId() != null) {
            visitas.buscarComBloqueio(ids.getVisitaAgendadaId())
                    .orElseThrow(() -> solicitacaoNaoEncontrada(solicitacaoId));
        }
        return solicitacoes.buscarComBloqueio(solicitacaoId)
                .orElseThrow(() -> solicitacaoNaoEncontrada(solicitacaoId));
    }

    private static void inicializarParaResposta(SolicitacaoParticipante pedido) {
        if (pedido.getParticipacao() != null) {
            Hibernate.initialize(pedido.getParticipacao().getEstudo());
            Hibernate.initialize(pedido.getParticipacao().getCandidato());
        }
        if (pedido.getVisitaAgendada() != null) {
            Hibernate.initialize(pedido.getVisitaAgendada().getVisitaPlanejada());
        }
        if (pedido.getRespondidoPor() != null) {
            Hibernate.initialize(pedido.getRespondidoPor());
        }
    }

    private static RecursoNaoEncontradoException solicitacaoNaoEncontrada(UUID solicitacaoId) {
        return new RecursoNaoEncontradoException("Solicitação não encontrada: " + solicitacaoId);
    }
}
