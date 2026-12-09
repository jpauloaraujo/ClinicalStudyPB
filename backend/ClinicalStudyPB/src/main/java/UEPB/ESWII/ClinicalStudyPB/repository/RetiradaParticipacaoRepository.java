package UEPB.ESWII.ClinicalStudyPB.repository;

import UEPB.ESWII.ClinicalStudyPB.domain.enums.SolicitanteRetirada;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import UEPB.ESWII.ClinicalStudyPB.domain.model.RetiradaParticipacao;

/** Repositório dos registros de retirada de participante (RF16, T101). */
public interface RetiradaParticipacaoRepository extends JpaRepository<RetiradaParticipacao, UUID> {

    @EntityGraph(attributePaths = {"participacao", "registradoPor"})
    Optional<RetiradaParticipacao> findByParticipacaoId(UUID participacaoId);

    boolean existsByParticipacaoId(UUID participacaoId);

    /** Uma retirada do estudo para o relatório (T151): só o código do participante, nunca o nome. */
    interface LinhaDoRelatorio {
        String getParticipanteCodigo();

        LocalDate getDataRetirada();

        String getMotivo();

        SolicitanteRetirada getSolicitante();
    }

    /** Retiradas do estudo com data em {@code [de, ate]}, da mais antiga para a mais recente (relatório, T151). */
    @Query("""
            select c.codigo as participanteCodigo, r.dataRetirada as dataRetirada, r.motivo as motivo,
                   r.solicitante as solicitante
            from RetiradaParticipacao r
            join r.participacao p
            join p.candidato c
            where p.estudo.id = :estudoId and r.dataRetirada >= :de and r.dataRetirada <= :ate
            order by r.dataRetirada asc, c.codigo asc
            """)
    List<LinhaDoRelatorio> listarDoEstudoParaORelatorio(@Param("estudoId") UUID estudoId,
            @Param("de") LocalDate de, @Param("ate") LocalDate ate);
}
