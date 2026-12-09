package UEPB.ESWII.ClinicalStudyPB.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import UEPB.ESWII.ClinicalStudyPB.domain.model.VisitaPlanejada;

public interface VisitaPlanejadaRepository extends JpaRepository<VisitaPlanejada, UUID> {

    @EntityGraph(attributePaths = "acoes")
    List<VisitaPlanejada> findByEstudoIdOrderByOrdemAsc(UUID estudoId);

    /**
     * Visitas previstas do estudo no cronograma, do dia previsto mais próximo ao mais distante (e, no empate, pela
     * ordem). Não carrega as atividades: é a consulta do histórico do participante (T96).
     */
    List<VisitaPlanejada> findByEstudoIdOrderByDiaPrevistoAscOrdemAsc(UUID estudoId);

    /** Descobre o estudo sem carregar seu estado antes de obter o bloqueio de escrita. */
    @Query("select v.estudo.id from VisitaPlanejada v where v.id = :visitaId")
    Optional<UUID> buscarEstudoId(@Param("visitaId") UUID visitaId);

    long countByEstudoId(UUID estudoId);

    boolean existsByEstudoIdAndDiaPrevisto(UUID estudoId, int diaPrevisto);

    boolean existsByEstudoIdAndDiaPrevistoAndIdNot(UUID estudoId, int diaPrevisto, UUID id);

    /** Quantidade de visitas previstas do estudo (painel, T144: base das não agendadas). */
    @Query("select count(v.id) from VisitaPlanejada v where v.estudo.id = :estudoId")
    long contarDoEstudo(@Param("estudoId") UUID estudoId);

    /** Uma visita prevista do estudo, para as linhas do relatório (T151). */
    interface LinhaDoRelatorio {
        UUID getId();

        String getNome();

        int getOrdem();

        int getDiaPrevisto();
    }

    /** Visitas previstas do estudo na ordem da visita, sem carregar as ações (relatório, T151). */
    @Query("""
            select v.id as id, v.nome as nome, v.ordem as ordem, v.diaPrevisto as diaPrevisto
            from VisitaPlanejada v
            where v.estudo.id = :estudoId
            order by v.ordem asc, v.id asc
            """)
    List<LinhaDoRelatorio> listarParaORelatorio(@Param("estudoId") UUID estudoId);
}
