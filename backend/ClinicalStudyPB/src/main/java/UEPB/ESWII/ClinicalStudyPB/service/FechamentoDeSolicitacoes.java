package UEPB.ESWII.ClinicalStudyPB.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.TipoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.model.Estudo;
import UEPB.ESWII.ClinicalStudyPB.domain.model.Participacao;
import UEPB.ESWII.ClinicalStudyPB.domain.model.SolicitacaoParticipante;
import UEPB.ESWII.ClinicalStudyPB.domain.model.Usuario;
import UEPB.ESWII.ClinicalStudyPB.domain.model.VisitaAgendada;
import UEPB.ESWII.ClinicalStudyPB.repository.SolicitacaoParticipanteRepository;

/**
 * Fechamento automático de solicitações {@code PENDENTE} quando um evento externo encerra o seu ciclo (RF19/RF20,
 * T130): desfecho ou cancelamento da visita (T81), retirada do participante (T138) ou encerramento do estudo (ajuste 7).
 *
 * <p>Todos os métodos exigem transação já aberta ({@link Propagation#MANDATORY}, RQ-T130-11) e buscam apenas pedidos
 * {@code PENDENTE} com bloqueio de escrita ({@code PESSIMISTIC_WRITE}, RQ-T130-12), para nunca sobrescrever um pedido
 * já respondido concorrentemente. Pedidos de {@code RETIRADA} nunca são recusados (regra 5).</p>
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class FechamentoDeSolicitacoes {

    public static final String RESPOSTA_DESFECHO = "A visita recebeu desfecho antes do atendimento do pedido.";
    public static final String RESPOSTA_RETIRADA = "participante retirado";
    public static final String RESPOSTA_ESTUDO_ENCERRADO = "Estudo encerrado antes do atendimento do pedido.";

    private final SolicitacaoParticipanteRepository solicitacoes;

    public FechamentoDeSolicitacoes(SolicitacaoParticipanteRepository solicitacoes) {
        this.solicitacoes = solicitacoes;
    }

    /**
     * Recusa o pedido de reagendamento pendente da visita quando ela recebe desfecho (realizada, ausente ou cancelada)
     * (RQ-T130-08). Deve ser chamado na mesma transação após o bloqueio da visita.
     */
    public int recusarPendentesDaVisita(VisitaAgendada visita, Usuario usuario, LocalDateTime agora) {
        List<SolicitacaoParticipante> pendentes = solicitacoes.buscarDaVisitaComBloqueio(
                visita.getId(), TipoSolicitacao.REAGENDAMENTO, SituacaoSolicitacao.PENDENTE);
        return recusarTodos(pendentes, RESPOSTA_DESFECHO, usuario, agora);
    }

    /**
     * Marca como {@code ATENDIDA} o pedido de retirada pendente da participação, com quem efetivou a retirada e
     * quando (RQ-T138-04 e 06). Vale para a efetivação a partir do pedido e para a retirada direta do RF16, qualquer
     * que seja o solicitante informado. Sem pedido pendente, não faz nada. Só há um pedido de retirada pendente por
     * participação (regra 4), mas a lista é tratada por inteiro por segurança.
     */
    public int atenderPedidoDeRetirada(Participacao participacao, Usuario usuario, LocalDateTime agora) {
        List<SolicitacaoParticipante> pendentes = solicitacoes.buscarDaParticipacaoComBloqueio(
                participacao.getId(), TipoSolicitacao.RETIRADA, SituacaoSolicitacao.PENDENTE);
        if (pendentes.isEmpty()) {
            return 0;
        }
        for (SolicitacaoParticipante pedido : pendentes) {
            pedido.atender(usuario, agora);
        }
        solicitacoes.saveAllAndFlush(pendentes);
        return pendentes.size();
    }

    /**
     * Recusa todos os pedidos de reagendamento pendentes da participação na retirada do participante (RQ-T130-09 e
     * RQ-T138-04), com a resposta {@value #RESPOSTA_RETIRADA}. Não toca pedidos de retirada.
     */
    public int recusarReagendamentosDaParticipacao(Participacao participacao, Usuario usuario, LocalDateTime agora) {
        List<SolicitacaoParticipante> pendentes = solicitacoes.buscarDaParticipacaoComBloqueio(
                participacao.getId(), TipoSolicitacao.REAGENDAMENTO, SituacaoSolicitacao.PENDENTE);
        return recusarTodos(pendentes, RESPOSTA_RETIRADA, usuario, agora);
    }

    /**
     * Recusa todos os pedidos de reagendamento pendentes do estudo ao encerrá-lo (RQ-T130-10; ajuste 7). Pedidos de
     * retirada pendentes permanecem {@code PENDENTE} (regra 5).
     */
    public int recusarReagendamentosDoEstudo(Estudo estudo, Usuario usuario, LocalDateTime agora) {
        List<SolicitacaoParticipante> pendentes = solicitacoes.buscarDoEstudoComBloqueio(
                estudo.getId(), TipoSolicitacao.REAGENDAMENTO, SituacaoSolicitacao.PENDENTE);
        return recusarTodos(pendentes, RESPOSTA_ESTUDO_ENCERRADO, usuario, agora);
    }

    private int recusarTodos(List<SolicitacaoParticipante> pendentes, String resposta, Usuario usuario,
            LocalDateTime agora) {
        if (pendentes.isEmpty()) {
            return 0;
        }
        for (SolicitacaoParticipante pedido : pendentes) {
            pedido.recusar(resposta, usuario, agora);
        }
        solicitacoes.saveAllAndFlush(pendentes);
        return pendentes.size();
    }
}
