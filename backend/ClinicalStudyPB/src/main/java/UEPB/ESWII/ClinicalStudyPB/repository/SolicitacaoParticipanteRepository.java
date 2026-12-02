package UEPB.ESWII.ClinicalStudyPB.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.TipoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.model.SolicitacaoParticipante;
import jakarta.persistence.LockModeType;

/** Solicitações do participante (T122). */
public interface SolicitacaoParticipanteRepository extends JpaRepository<SolicitacaoParticipante, UUID> {

    boolean existsByVisitaAgendadaIdAndSituacao(UUID visitaAgendadaId, SituacaoSolicitacao situacao);

    boolean existsByParticipacaoIdAndTipoAndSituacao(UUID participacaoId, TipoSolicitacao tipo,
            SituacaoSolicitacao situacao);

    /**
     * Devolve lista porque o banco não garante um único pedido pendente por visita (a unicidade é do serviço, com
     * bloqueio): uma duplicata não deve virar erro 500 na leitura.
     */
    List<SolicitacaoParticipante> findByVisitaAgendadaIdAndSituacao(UUID visitaAgendadaId,
            SituacaoSolicitacao situacao);

    List<SolicitacaoParticipante> findByParticipacaoIdAndSituacao(UUID participacaoId, SituacaoSolicitacao situacao);

    /**
     * Solicitações das participações informadas, da mais recente para a mais antiga, com participação, estudo, visita
     * e visita prevista na mesma consulta. A visita é {@code left join}: o pedido de retirada não tem visita e sumiria
     * com uma junção interna. {@code participacoes} não pode ser vazio (quem chama devolve a lista vazia antes).
     */
    @Query("""
            select s from SolicitacaoParticipante s
            join fetch s.participacao p
            join fetch p.estudo
            left join fetch s.visitaAgendada v
            left join fetch v.visitaPlanejada
            where p.id in :participacoes
            order by s.criadoEm desc, s.id desc
            """)
    List<SolicitacaoParticipante> listarDasParticipacoes(@Param("participacoes") Collection<UUID> participacoes);

    /**
     * Pedidos {@code PENDENTE} (reagendamento e retirada juntos) das participações, para montar os selos das visitas
     * do app numa consulta só (T125). {@code left join fetch} da visita porque a retirada não tem visita.
     * {@code participacoes} não pode ser vazio (quem chama devolve antes). Mais recentes primeiro.
     */
    @Query("""
            select s from SolicitacaoParticipante s
            left join fetch s.visitaAgendada
            where s.participacao.id in :participacoes and s.situacao = :situacao
            order by s.criadoEm desc, s.id desc
            """)
    List<SolicitacaoParticipante> pendentesDasParticipacoes(@Param("participacoes") Collection<UUID> participacoes,
            @Param("situacao") SituacaoSolicitacao situacao);

    /**
     * Carrega a solicitação com bloqueio de escrita da linha até o fim da transação. A ordem de bloqueio é
     * participação, visita agendada e solicitação. Sem {@code join fetch}: o PostgreSQL não aceita
     * {@code FOR UPDATE} com junção externa.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from SolicitacaoParticipante s where s.id = :id")
    Optional<SolicitacaoParticipante> buscarComBloqueio(@Param("id") UUID id);
}
