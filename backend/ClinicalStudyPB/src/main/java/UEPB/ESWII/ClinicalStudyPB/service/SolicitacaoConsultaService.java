package UEPB.ESWII.ClinicalStudyPB.service;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import UEPB.ESWII.ClinicalStudyPB.controller.dto.ContagemPendentesResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.PaginaResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.SolicitacaoResponse;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.TipoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.model.SolicitacaoParticipante;
import UEPB.ESWII.ClinicalStudyPB.repository.EstudoRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.SolicitacaoParticipanteRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.SolicitacaoParticipanteRepository.ContagemPorTipo;

/**
 * Consulta paginada e contagem de pendentes das solicitações de um estudo (RF19/RF20, T129).
 *
 * <p>Somente leitura: filtra sempre pelo estudo informado (404 se inexistente), valida a paginação
 * ({@code PARAMETRO_INVALIDO}) e carrega os dados da lista sem consulta por pedido.</p>
 */
@Service
@Transactional(readOnly = true)
public class SolicitacaoConsultaService {

    private final EstudoRepository estudos;
    private final SolicitacaoParticipanteRepository solicitacoes;
    private final Clock clock;

    public SolicitacaoConsultaService(EstudoRepository estudos, SolicitacaoParticipanteRepository solicitacoes,
            Clock clock) {
        this.estudos = estudos;
        this.solicitacoes = solicitacoes;
        this.clock = clock;
    }

    /**
     * Solicitações do estudo, com filtros opcionais por tipo e situação e paginação base 0.
     *
     * <p>Ordenação: pendentes primeiro (por {@code criadoEm} crescente), depois respondidas (por {@code criadoEm}
     * decrescente), com desempate por {@code id}.</p>
     *
     * @throws RecursoNaoEncontradoException 404 quando o estudo não existe
     * @throws ValidacaoRegraException       400 {@code PARAMETRO_INVALIDO} quando {@code pagina < 0} ou
     *                                       {@code tamanho} fora de 1 a 100
     */
    public PaginaResponse<SolicitacaoResponse> listar(UUID estudoId, TipoSolicitacao tipo,
            SituacaoSolicitacao situacao, int pagina, int tamanho) {
        exigirEstudo(estudoId);
        if (pagina < 0 || tamanho < 1 || tamanho > 100) {
            throw new ValidacaoRegraException("PARAMETRO_INVALIDO",
                    "A página deve ser maior ou igual a 0 e o tamanho deve estar entre 1 e 100.");
        }

        Page<SolicitacaoParticipante> resultado = solicitacoes.buscarDoEstudo(
                estudoId,
                tipo == null ? List.of(TipoSolicitacao.values()) : List.of(tipo),
                situacao == null ? List.of(SituacaoSolicitacao.values()) : List.of(situacao),
                PageRequest.of(pagina, tamanho));
        return PaginaResponse.de(resultado, pedido -> SolicitacaoResponse.de(pedido, clock));
    }

    /**
     * Contagem de solicitações {@code PENDENTE} do estudo, separada por tipo; tipos sem pedido pendente voltam com
     * zero.
     *
     * @throws RecursoNaoEncontradoException 404 quando o estudo não existe
     */
    public ContagemPendentesResponse contarPendentes(UUID estudoId) {
        exigirEstudo(estudoId);
        long reagendamento = 0;
        long retirada = 0;
        for (ContagemPorTipo linha : solicitacoes.contarPorTipoNoEstudo(estudoId, SituacaoSolicitacao.PENDENTE)) {
            if (linha.getTipo() == TipoSolicitacao.REAGENDAMENTO) {
                reagendamento = linha.getTotal();
            } else if (linha.getTipo() == TipoSolicitacao.RETIRADA) {
                retirada = linha.getTotal();
            }
        }
        return ContagemPendentesResponse.de(reagendamento, retirada);
    }

    private void exigirEstudo(UUID estudoId) {
        if (!estudos.existsById(estudoId)) {
            throw new RecursoNaoEncontradoException("Estudo não encontrado: " + estudoId);
        }
    }
}
