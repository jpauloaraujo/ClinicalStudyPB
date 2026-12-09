package UEPB.ESWII.ClinicalStudyPB.service;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import UEPB.ESWII.ClinicalStudyPB.controller.dto.MeuEstudoDetalheResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.MeuEstudoResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.PedidoRetiradaPendenteDoMeuEstudo;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RetiradaDoMeuEstudo;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoParticipacao;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.TipoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.model.Estudo;
import UEPB.ESWII.ClinicalStudyPB.domain.model.Participacao;
import UEPB.ESWII.ClinicalStudyPB.domain.model.SolicitacaoParticipante;
import UEPB.ESWII.ClinicalStudyPB.domain.regra.RegraSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.repository.RetiradaParticipacaoRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.SolicitacaoParticipanteRepository;

/**
 * Lista e detalhe dos estudos do participante logado (T109, RF17). Somente leitura; o isolamento entre participantes
 * é do {@link AcessoParticipante}.
 */
@Service
@Transactional(readOnly = true)
public class MeusEstudosService {

    private final AcessoParticipante acesso;
    private final RetiradaParticipacaoRepository retiradas;
    private final SolicitacaoParticipanteRepository solicitacoes;
    private final Clock clock;

    public MeusEstudosService(AcessoParticipante acesso, RetiradaParticipacaoRepository retiradas,
            SolicitacaoParticipanteRepository solicitacoes, Clock clock) {
        this.acesso = acesso;
        this.retiradas = retiradas;
        this.solicitacoes = solicitacoes;
        this.clock = clock;
    }

    /** Um item por participação da conta; lista vazia se a conta não tem candidato vinculado. */
    public List<MeuEstudoResponse> listar(UUID usuarioId) {
        return acesso.participacoesDe(usuarioId).stream().map(MeusEstudosService::resumo).toList();
    }

    /**
     * Detalhe do estudo; 404 se o estudo não é da conta (inclusive se pertence a outro participante). Traz o pedido
     * de retirada pendente, se houver, e se o app pode oferecer o botão de pedir a retirada (T137, RF20).
     */
    public MeuEstudoDetalheResponse detalhar(UUID usuarioId, UUID estudoId) {
        Participacao participacao = acesso.participacaoDoEstudo(usuarioId, estudoId);
        Estudo estudo = participacao.getEstudo();
        SolicitacaoParticipante pedidoPendente = pedidoDeRetiradaPendente(participacao);
        // A mesma regra do pedido (RegraSolicitacao): o botão e o 409 do servidor não divergem
        boolean podeSolicitarRetirada = RegraSolicitacao.podeSolicitarRetirada(estudo.getStatus(),
                participacao.estaRetirada(), pedidoPendente != null);
        return new MeuEstudoDetalheResponse(participacao.getId(), estudo.getId(), estudo.getTitulo(),
                MeuEstudoResponse.resumir(estudo.getObjetivo()), estudo.getStatus(), participacao.getDataInclusao(),
                situacaoDe(participacao), estudo.getObjetivo(), estudo.getDataInicio(), estudo.getDataFim(),
                estudo.getResponsavel().getNome(), retiradaDe(participacao),
                pedidoPendente == null ? null : PedidoRetiradaPendenteDoMeuEstudo.de(pedidoPendente, clock),
                podeSolicitarRetirada);
    }

    private static MeuEstudoResponse resumo(Participacao participacao) {
        Estudo estudo = participacao.getEstudo();
        return new MeuEstudoResponse(participacao.getId(), estudo.getId(), estudo.getTitulo(),
                MeuEstudoResponse.resumir(estudo.getObjetivo()), estudo.getStatus(), participacao.getDataInclusao(),
                situacaoDe(participacao));
    }

    /** Único ponto que decide a situação da participação: lê a coluna {@code situacao} (RF16, T101). */
    private static SituacaoParticipacao situacaoDe(Participacao participacao) {
        return participacao.getSituacao();
    }

    /**
     * Só a data da retirada (nunca o motivo nem quem solicitou, T109 RQ-02). Participação ativa, ou retirada sem
     * registro de retirada, devolve nulo.
     */
    private SolicitacaoParticipante pedidoDeRetiradaPendente(Participacao participacao) {
        return solicitacoes.findFirstByParticipacaoIdAndTipoAndSituacaoOrderByCriadoEmDesc(participacao.getId(),
                TipoSolicitacao.RETIRADA, SituacaoSolicitacao.PENDENTE).orElse(null);
    }

    private RetiradaDoMeuEstudo retiradaDe(Participacao participacao) {
        if (!participacao.estaRetirada()) {
            return null;
        }
        return retiradas.findByParticipacaoId(participacao.getId())
                .map(retirada -> new RetiradaDoMeuEstudo(retirada.getDataRetirada()))
                .orElse(null);
    }
}
