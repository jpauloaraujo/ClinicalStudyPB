package UEPB.ESWII.ClinicalStudyPB.repository;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import UEPB.ESWII.ClinicalStudyPB.domain.model.AvaliacaoElegibilidade;

public interface AvaliacaoElegibilidadeRepository extends JpaRepository<AvaliacaoElegibilidade, UUID> {

    List<AvaliacaoElegibilidade> findByCandidatoIdOrderByDataAvaliacaoDesc(UUID candidatoId);

    Optional<AvaliacaoElegibilidade> findByCandidatoIdAndVigenteTrue(UUID candidatoId);

    /**
     * Avaliações vigentes {@code REPROVADO} dos candidatos do estudo, com as respostas, numa consulta só (relatório,
     * T151). Com {@code comPeriodo}, só candidatos cadastrados em {@code [de, antesDe)}; sem período entram todos,
     * inclusive os sem data de cadastro.
     */
    @Query("""
            select distinct a from AvaliacaoElegibilidade a
            join fetch a.respostas
            where a.candidato.estudo.id = :estudoId
              and a.vigente = true
              and a.resultado = UEPB.ESWII.ClinicalStudyPB.domain.enums.ResultadoAvaliacao.REPROVADO
              and (:comPeriodo = false
                   or (a.candidato.criadoEm >= :de and a.candidato.criadoEm < :antesDe))
            """)
    List<AvaliacaoElegibilidade> reprovadasVigentesDoEstudo(@Param("estudoId") UUID estudoId,
            @Param("comPeriodo") boolean comPeriodo, @Param("de") LocalDateTime de,
            @Param("antesDe") LocalDateTime antesDe);
}
