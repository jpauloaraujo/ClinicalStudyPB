package UEPB.ESWII.ClinicalStudyPB.service;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import UEPB.ESWII.ClinicalStudyPB.domain.model.Participacao;
import UEPB.ESWII.ClinicalStudyPB.repository.ParticipacaoRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.VisitaAgendadaRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.VisitaAgendadaRepository.IdentificadoresDaVisita;

/**
 * Resolve, a partir do usuário logado, as participações vinculadas à conta (regra 7: caminho
 * {@code Usuario -> Candidato -> Participacao}). Base de todos os endpoints {@code /api/me/**} (T109) e das consultas
 * de visitas do participante (T116).
 *
 * <p>Recebe só o {@link UUID} do usuário (vindo do token); não conhece {@code Jwt} nem a camada web. Participação que
 * não é da conta devolve <b>404</b>, nunca 403, para não revelar que o dado existe.</p>
 */
@Component
@Transactional(readOnly = true)
public class AcessoParticipante {

    private final ParticipacaoRepository participacoes;
    private final VisitaAgendadaRepository visitas;

    public AcessoParticipante(ParticipacaoRepository participacoes, VisitaAgendadaRepository visitas) {
        this.participacoes = participacoes;
        this.visitas = visitas;
    }

    /** Todas as participações da conta (inclusive as retiradas), da inclusão mais recente para a mais antiga. */
    public List<Participacao> participacoesDe(UUID usuarioId) {
        if (usuarioId == null) {
            return List.of();
        }
        return participacoes.findByCandidatoUsuarioIdOrderByDataInclusaoDesc(usuarioId);
    }

    /** Participação da conta no estudo; 404 se o estudo não existe ou a conta não participa dele. */
    public Participacao participacaoDoEstudo(UUID usuarioId, UUID estudoId) {
        if (usuarioId == null || estudoId == null) {
            throw naoEncontrada();
        }
        return participacoes.findByCandidatoUsuarioIdAndEstudoId(usuarioId, estudoId)
                .orElseThrow(AcessoParticipante::naoEncontrada);
    }

    /** Participação pelo id, desde que seja da conta; 404 se for de outro participante ou não existir. */
    public Participacao participacaoPorId(UUID usuarioId, UUID participacaoId) {
        if (usuarioId == null || participacaoId == null) {
            throw naoEncontrada();
        }
        return participacoes.findByIdAndCandidatoUsuarioId(participacaoId, usuarioId)
                .orElseThrow(AcessoParticipante::naoEncontrada);
    }

    /**
     * Identificadores (e só eles) da visita agendada, desde que seja da conta (T124). Serve de primeiro passo das
     * escritas do participante: com os ids, o serviço bloqueia a participação e a visita e só então as lê. A mesma
     * mensagem vale para a visita inexistente e para a de outra conta (404, nunca 403).
     */
    public IdentificadoresDaVisita idsDaVisita(UUID usuarioId, UUID visitaAgendadaId) {
        if (usuarioId == null || visitaAgendadaId == null) {
            throw visitaNaoEncontrada(visitaAgendadaId);
        }
        return visitas.identificadoresDaVisitaDaConta(visitaAgendadaId, usuarioId)
                .orElseThrow(() -> visitaNaoEncontrada(visitaAgendadaId));
    }

    private static RecursoNaoEncontradoException visitaNaoEncontrada(UUID visitaAgendadaId) {
        return new RecursoNaoEncontradoException("Visita agendada não encontrada: " + visitaAgendadaId);
    }

    private static RecursoNaoEncontradoException naoEncontrada() {
        return new RecursoNaoEncontradoException("Recurso não encontrado");
    }

    /**
     * Apenas o id da participação da conta no estudo (projeção), sem carregar a entidade;
     * 404 se o estudo não existe ou a conta não participa dele.
     */
    public UUID idDaParticipacaoNoEstudo(UUID usuarioId, UUID estudoId) {
        if (usuarioId == null || estudoId == null) {
            throw naoEncontrada();
        }
        return participacoes.buscarIdPorUsuarioIdEEstudoId(usuarioId, estudoId)
                .orElseThrow(AcessoParticipante::naoEncontrada);
    }
}
