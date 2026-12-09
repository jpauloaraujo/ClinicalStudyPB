package UEPB.ESWII.ClinicalStudyPB.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.hibernate.Hibernate;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.TipoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.model.Participacao;
import UEPB.ESWII.ClinicalStudyPB.domain.model.SolicitacaoParticipante;
import UEPB.ESWII.ClinicalStudyPB.domain.model.Usuario;
import UEPB.ESWII.ClinicalStudyPB.domain.model.VisitaAgendada;
import UEPB.ESWII.ClinicalStudyPB.domain.regra.RegraSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.repository.ParticipacaoRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.SolicitacaoParticipanteRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.VisitaAgendadaRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.VisitaAgendadaRepository.IdentificadoresDaVisita;

/**
 * Ações do participante sobre as próprias visitas (RF19; T124): confirmar a presença, pedir o reagendamento e listar
 * os pedidos. As regras ficam na {@link RegraSolicitacao}; aqui ficam o acesso (só a conta dona), o bloqueio e a
 * gravação. Não conhece {@code Jwt}, DTO nem segurança: quem chama (T125) entrega o id do usuário e monta a resposta.
 *
 * <h2>Sequência das escritas (padrão "ids, bloqueio, leitura")</h2>
 * <ol>
 *   <li>obtém <b>só os identificadores</b> da visita da conta ({@link AcessoParticipante#idsDaVisita}), sem carregar
 *       nenhuma entidade: se a participação ou a visita já estivessem carregadas, o Hibernate as devolveria com o
 *       dado antigo depois do bloqueio;</li>
 *   <li>bloqueia a <b>participação e depois a visita</b> (a ordem das convenções; 404 se sumiram);</li>
 *   <li>só então lê o relógio, a retirada pendente e o pedido pendente: o bloqueio pode ter esperado e atravessado o
 *       horário da visita;</li>
 *   <li>valida com a {@link RegraSolicitacao}; nada é alterado antes disso;</li>
 *   <li>grava com {@code saveAndFlush}, para uma falha do banco aparecer aqui dentro.</li>
 * </ol>
 * Uma ação nova do participante (a retirada, na T136) segue o mesmo caminho e muda só o que bloqueia e o que valida.
 *
 * <h2>Retorno</h2>
 * Com {@code spring.jpa.open-in-view=false}, as entidades saem da transação com o que a T125 vai ler já carregado
 * (ver cada método).
 */
@Service
public class SolicitacaoParticipanteService {

    private final AcessoParticipante acesso;
    private final ParticipacaoRepository participacoes;
    private final VisitaAgendadaRepository visitas;
    private final SolicitacaoParticipanteRepository solicitacoes;
    private final UsuarioAutenticado usuarios;
    private final Clock clock;

    public SolicitacaoParticipanteService(AcessoParticipante acesso, ParticipacaoRepository participacoes,
            VisitaAgendadaRepository visitas, SolicitacaoParticipanteRepository solicitacoes,
            UsuarioAutenticado usuarios, Clock clock) {
        this.acesso = acesso;
        this.participacoes = participacoes;
        this.visitas = visitas;
        this.solicitacoes = solicitacoes;
        this.usuarios = usuarios;
        this.clock = clock;
    }

    /** Participação e visita já bloqueadas, na ordem das convenções. */
    private record Bloqueadas(Participacao participacao, VisitaAgendada visita) {
    }

    /**
     * Confirma a presença do participante na visita. A situação e a data da visita não mudam.
     *
     * <p>Retorna a visita com {@code participacao}, {@code participacao.estudo} e {@code visitaPlanejada}
     * inicializados.</p>
     *
     * @throws RecursoNaoEncontradoException 404: visita inexistente ou de outra conta
     * @throws ConflitoRegraException        409 com o código da regra violada
     */
    @Transactional
    public VisitaAgendada confirmarPresenca(UUID usuarioId, UUID visitaAgendadaId) {
        Bloqueadas b = bloquear(usuarioId, visitaAgendadaId);
        LocalDateTime agora = LocalDateTime.now(clock);

        RegraSolicitacao.validarConfirmacao(b.visita(), b.participacao().getEstudo().getStatus(),
                b.participacao().estaRetirada(), retiradaPendente(b.participacao()), agora);

        Usuario autor = usuarios.buscar(usuarioId);
        VisitaAgendada visita = b.visita();
        visita.confirmarPresenca(agora);
        visita.setAlteradoPor(autor);
        visita.setAlteradoEm(agora);
        VisitaAgendada salva = gravar(visita);

        Hibernate.initialize(salva.getParticipacao().getEstudo());
        Hibernate.initialize(salva.getVisitaPlanejada());
        return salva;
    }

    /**
     * Registra o pedido de reagendamento da visita, {@code PENDENTE}. A visita não muda: só o coordenador altera a
     * data (regra 2).
     *
     * <p>Retorna a solicitação com {@code participacao.estudo} e {@code visitaAgendada.visitaPlanejada}
     * inicializados.</p>
     *
     * @param motivo        obrigatório, de 5 a 500 caracteres depois do {@code trim}
     * @param dataPreferida opcional; não pode ser anterior a hoje
     * @throws RecursoNaoEncontradoException 404: visita inexistente ou de outra conta
     * @throws ConflitoRegraException        409 com o código da regra violada
     * @throws ValidacaoRegraException       400 {@code MOTIVO_OBRIGATORIO}, {@code VALIDACAO_CAMPOS} ou
     *                                       {@code DATA_PREFERIDA_NO_PASSADO}
     */
    @Transactional
    public SolicitacaoParticipante pedirReagendamento(UUID usuarioId, UUID visitaAgendadaId, String motivo,
            LocalDate dataPreferida) {
        Bloqueadas b = bloquear(usuarioId, visitaAgendadaId);
        LocalDateTime agora = LocalDateTime.now(clock);
        LocalDate hoje = agora.toLocalDate();

        boolean haPedidoPendente = solicitacoes.existsByVisitaAgendadaIdAndSituacao(b.visita().getId(),
                SituacaoSolicitacao.PENDENTE);
        String motivoAparado = RegraSolicitacao.validarPedidoReagendamento(b.visita(),
                b.participacao().getEstudo().getStatus(), b.participacao().estaRetirada(),
                retiradaPendente(b.participacao()), agora, haPedidoPendente, motivo, dataPreferida, hoje);

        SolicitacaoParticipante pedido = new SolicitacaoParticipante();
        pedido.setParticipacao(b.participacao());
        pedido.setVisitaAgendada(b.visita());
        pedido.setTipo(TipoSolicitacao.REAGENDAMENTO);
        pedido.setMotivo(motivoAparado);
        pedido.setDataPreferida(dataPreferida);
        pedido.setCriadoEm(agora);
        SolicitacaoParticipante salvo = solicitacoes.saveAndFlush(pedido);

        Hibernate.initialize(salvo.getParticipacao().getEstudo());
        Hibernate.initialize(salvo.getVisitaAgendada().getVisitaPlanejada());
        return salvo;
    }

    /**
     * Pedidos de todas as participações da conta, do mais recente para o mais antigo; lista vazia para a conta sem
     * participação. A consulta já traz participação, estudo, visita e visita prevista.
     */
    @Transactional(readOnly = true)
    public List<SolicitacaoParticipante> listar(UUID usuarioId) {
        List<UUID> ids = acesso.participacoesDe(usuarioId).stream().map(Participacao::getId).toList();
        if (ids.isEmpty()) {
            return List.of();
        }
        return solicitacoes.listarDasParticipacoes(ids);
    }

    /**
     * Passos 1 e 2 da sequência: ids da conta, depois bloqueio da participação e da visita, nesta ordem. Não carregar
     * a participação nem a visita por outro caminho antes daqui (ver a documentação da classe).
     */
    private Bloqueadas bloquear(UUID usuarioId, UUID visitaAgendadaId) {
        IdentificadoresDaVisita ids = acesso.idsDaVisita(usuarioId, visitaAgendadaId);
        Participacao participacao = participacoes.buscarComBloqueio(ids.getParticipacaoId())
                .orElseThrow(() -> visitaNaoEncontrada(visitaAgendadaId));
        VisitaAgendada visita = visitas.buscarComBloqueio(ids.getVisitaAgendadaId())
                .orElseThrow(() -> visitaNaoEncontrada(visitaAgendadaId));
        return new Bloqueadas(participacao, visita);
    }

    /** Há pedido de retirada pendente na participação; a T136 passa a criar esses pedidos. */
    private boolean retiradaPendente(Participacao participacao) {
        return solicitacoes.existsByParticipacaoIdAndTipoAndSituacao(participacao.getId(), TipoSolicitacao.RETIRADA,
                SituacaoSolicitacao.PENDENTE);
    }

    private VisitaAgendada gravar(VisitaAgendada visita) {
        try {
            return visitas.saveAndFlush(visita);
        } catch (ConcurrencyFailureException ex) {
            // reagendamento direto não bloqueia a linha e usa @Version: um dos dois perde
            ConflitoRegraException erro = new ConflitoRegraException(
                    DesfechoVisitaService.VISITA_ALTERADA_CONCORRENTEMENTE,
                    "A visita foi alterada por outra requisição; recarregue e tente de novo");
            erro.initCause(ex);
            throw erro;
        }
    }

    private static RecursoNaoEncontradoException visitaNaoEncontrada(UUID visitaAgendadaId) {
        return new RecursoNaoEncontradoException("Visita agendada não encontrada: " + visitaAgendadaId);
    }

    /**
     * Registra o pedido de retirada do participante no estudo, {@code PENDENTE}.
     * Não altera a participação, não cancela visitas e não altera reagendamentos pendentes.
     */
    @Transactional
    public SolicitacaoParticipante pedirRetirada(UUID usuarioId, UUID estudoId, Boolean cienteDosEfeitos,
            String motivo) {
        UUID participacaoId = acesso.idDaParticipacaoNoEstudo(usuarioId, estudoId);
        Participacao participacao = participacoes.buscarComBloqueio(participacaoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Participação não encontrada para o estudo: " + estudoId));

        LocalDateTime agora = LocalDateTime.now(clock);
        boolean haRetiradaPendente = retiradaPendente(participacao);
        String motivoNormalizado = RegraSolicitacao.validarPedidoRetirada(
                participacao.getEstudo().getStatus(),
                participacao.estaRetirada(),
                haRetiradaPendente,
                cienteDosEfeitos,
                motivo);

        SolicitacaoParticipante pedido = new SolicitacaoParticipante();
        pedido.setParticipacao(participacao);
        pedido.setTipo(TipoSolicitacao.RETIRADA);
        pedido.setMotivo(motivoNormalizado);
        pedido.setCriadoEm(agora);

        SolicitacaoParticipante salva = solicitacoes.saveAndFlush(pedido);
        Hibernate.initialize(salva.getParticipacao().getEstudo());
        return salva;
    }
}
