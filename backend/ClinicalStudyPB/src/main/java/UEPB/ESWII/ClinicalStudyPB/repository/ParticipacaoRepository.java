package UEPB.ESWII.ClinicalStudyPB.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoParticipacao;
import UEPB.ESWII.ClinicalStudyPB.domain.model.Participacao;
import jakarta.persistence.LockModeType;

public interface ParticipacaoRepository extends JpaRepository<Participacao, UUID> {

    List<Participacao> findByEstudoIdOrderByDataInclusaoAscCandidatoCodigoAsc(UUID estudoId);

    @EntityGraph(attributePaths = "candidato")
    List<Participacao> findByEstudoIdOrderByCandidatoCodigoAsc(UUID estudoId);

    /** Participação com o candidato, para o bloco "participante" do histórico (T96) sem consulta extra. */
    @Query("select p from Participacao p join fetch p.candidato where p.id = :id")
    Optional<Participacao> buscarComCandidato(@Param("id") UUID id);

    /**
     * Carrega a participação com bloqueio de escrita da linha até o fim da transação (T102): serializa retiradas
     * simultâneas para o mesmo participante, garantindo que a segunda já encontre a participação retirada. Sem
     * {@code join fetch}: o PostgreSQL não aceita {@code FOR UPDATE} com junção externa.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Participacao p where p.id = :id")
    Optional<Participacao> buscarComBloqueio(@Param("id") UUID id);

    /** Participações da conta (candidato.usuario), da inclusão mais recente para a mais antiga; sem N+1 (T109). */
    @EntityGraph(attributePaths = {"estudo", "estudo.responsavel"})
    List<Participacao> findByCandidatoUsuarioIdOrderByDataInclusaoDesc(UUID usuarioId);

    @EntityGraph(attributePaths = {"estudo", "estudo.responsavel"})
    Optional<Participacao> findByCandidatoUsuarioIdAndEstudoId(UUID usuarioId, UUID estudoId);

    @EntityGraph(attributePaths = {"estudo", "estudo.responsavel"})
    Optional<Participacao> findByIdAndCandidatoUsuarioId(UUID participacaoId, UUID usuarioId);

    long countByEstudoId(UUID estudoId);

    boolean existsByCandidatoId(UUID candidatoId);

    @Query("select p.id from Participacao p where p.candidato.usuario.id = :usuarioId and p.estudo.id = :estudoId")
    Optional<UUID> buscarIdPorUsuarioIdEEstudoId(@Param("usuarioId") UUID usuarioId, @Param("estudoId") UUID estudoId);

    /** Linha da contagem de participações por estudo e situação (painel, T144). */
    interface ContagemPorEstudoESituacao {
        UUID getEstudoId();

        SituacaoParticipacao getSituacao();

        long getTotal();
    }

    /**
     * Participações dos estudos informados, agrupadas por estudo e situação ({@code ATIVO}, {@code RETIRADO}), numa
     * consulta só e sem carregar entidades (painel e visão geral, T144). A coleção não pode ser vazia.
     */
    @Query("""
            select p.estudo.id as estudoId, p.situacao as situacao, count(p.id) as total
            from Participacao p
            where p.estudo.id in :estudos
            group by p.estudo.id, p.situacao
            """)
    List<ContagemPorEstudoESituacao> contarPorEstudoESituacao(@Param("estudos") Collection<UUID> estudos);

    /** Participações do estudo com data de inclusão em {@code [de, ate]}, retirados inclusive (relatório, T151). */
    @Query("""
            select count(p.id) from Participacao p
            where p.estudo.id = :estudoId and p.dataInclusao >= :de and p.dataInclusao <= :ate
            """)
    long contarIncluidosEntre(@Param("estudoId") UUID estudoId, @Param("de") LocalDate de, @Param("ate") LocalDate ate);
}
