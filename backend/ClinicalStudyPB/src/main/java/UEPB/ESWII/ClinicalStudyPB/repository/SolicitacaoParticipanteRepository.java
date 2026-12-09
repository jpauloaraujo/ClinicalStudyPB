package UEPB.ESWII.ClinicalStudyPB.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.TipoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.model.SolicitacaoParticipante;
import jakarta.persistence.LockModeType;

/** Solicitações do participante (T122, T129). */
public interface SolicitacaoParticipanteRepository extends JpaRepository<SolicitacaoParticipante, UUID> {

    /** Total de solicitações por tipo (contagem de pendentes do estudo, T129). */
    interface ContagemPorTipo {
        TipoSolicitacao getTipo();

        long getTotal();
    }

    /**
     * Só os identificadores e o tipo da solicitação (T130; reutilizado na T138): nenhuma entidade é carregada antes
     * do bloqueio pessimista na ordem participação → visita → solicitação. {@code visitaAgendadaId} é nulo na retirada.
     */
    interface IdentificadoresDaSolicitacao {
        UUID getParticipacaoId();

        UUID getVisitaAgendadaId();

        TipoSolicitacao getTipo();
    }

    /**
     * Projeção dos identificadores sem carregar entidades: {@code left join} na visita para incluir pedidos de
     * retirada (onde {@code visita_agendada_id} é nulo).
     */
    @Query("""
            select s.participacao.id as participacaoId,
                   v.id as visitaAgendadaId,
                   s.tipo as tipo
            from SolicitacaoParticipante s
            left join s.visitaAgendada v
            where s.id = :id
            """)
    Optional<IdentificadoresDaSolicitacao> identificadores(@Param("id") UUID id);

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
     * O pedido mais recente de um tipo e situação da participação. Para o pedido de retirada pendente (T137) devolve
     * no máximo um, pela regra do serviço; o {@code First} evita um erro 500 na leitura se o banco tiver uma duplicata.
     */
    Optional<SolicitacaoParticipante> findFirstByParticipacaoIdAndTipoAndSituacaoOrderByCriadoEmDesc(
            UUID participacaoId, TipoSolicitacao tipo, SituacaoSolicitacao situacao);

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

    /**
     * Solicitações de um estudo para a aba da web (T129), com filtros por tipo e situação e paginação, sem N+1.
     *
     * <p>Nenhum parâmetro de filtro pode ser nulo (o PostgreSQL não infere o tipo de {@code ? is null}); quem chama
     * passa todos os valores do enum no lugar de "sem filtro". {@code visitaAgendada}, {@code visitaPlanejada} e
     * {@code respondidoPor} usam {@code left join fetch}: pedidos de retirada não têm visita, e pedidos pendentes
     * não têm quem respondeu.</p>
     *
     * <p>Ordenação (RQ-T129-04): pendentes primeiro (por {@code criadoEm} crescente), depois respondidas (por
     * {@code criadoEm} decrescente), com desempate por {@code id}.</p>
     */
    @Query(value = """
            select s from SolicitacaoParticipante s
            join fetch s.participacao p
            join fetch p.estudo
            join fetch p.candidato
            left join fetch s.visitaAgendada v
            left join fetch v.visitaPlanejada
            left join fetch s.respondidoPor
            where p.estudo.id = :estudoId
              and s.tipo in :tipos
              and s.situacao in :situacoes
            order by
              case when s.situacao = UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoSolicitacao.PENDENTE then 0 else 1 end asc,
              case when s.situacao = UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoSolicitacao.PENDENTE then s.criadoEm end asc,
              case when s.situacao <> UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoSolicitacao.PENDENTE then s.criadoEm end desc,
              s.id asc
            """,
            countQuery = """
                    select count(s) from SolicitacaoParticipante s
                    where s.participacao.estudo.id = :estudoId
                      and s.tipo in :tipos
                      and s.situacao in :situacoes
                    """)
    Page<SolicitacaoParticipante> buscarDoEstudo(@Param("estudoId") UUID estudoId,
            @Param("tipos") Collection<TipoSolicitacao> tipos,
            @Param("situacoes") Collection<SituacaoSolicitacao> situacoes,
            Pageable pageable);

    /**
     * Contagem de solicitações de um estudo em uma situação (ex.: {@code PENDENTE}), agrupadas por tipo numa única
     * consulta (T129, RQ-T129-06).
     */
    @Query("""
            select s.tipo as tipo, count(s.id) as total
            from SolicitacaoParticipante s
            where s.participacao.estudo.id = :estudoId
              and s.situacao = :situacao
            group by s.tipo
            """)
    List<ContagemPorTipo> contarPorTipoNoEstudo(@Param("estudoId") UUID estudoId,
            @Param("situacao") SituacaoSolicitacao situacao);

    /**
     * Busca solicitações da visita com bloqueio de escrita ({@code FOR UPDATE}) para fechamento automático no
     * desfecho ou cancelamento (T130, RQ-T130-12). Ordenada por {@code id} para evitar inversão de bloqueios.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select s from SolicitacaoParticipante s
            where s.visitaAgendada.id = :visitaAgendadaId
              and s.tipo = :tipo
              and s.situacao = :situacao
            order by s.id asc
            """)
    List<SolicitacaoParticipante> buscarDaVisitaComBloqueio(
            @Param("visitaAgendadaId") UUID visitaAgendadaId,
            @Param("tipo") TipoSolicitacao tipo,
            @Param("situacao") SituacaoSolicitacao situacao);

    /**
     * Busca solicitações da participação com bloqueio de escrita ({@code FOR UPDATE}) para fechamento na retirada
     * (T130/T138, RQ-T130-12). Ordenada por {@code id} para evitar inversão de bloqueios.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select s from SolicitacaoParticipante s
            where s.participacao.id = :participacaoId
              and s.tipo = :tipo
              and s.situacao = :situacao
            order by s.id asc
            """)
    List<SolicitacaoParticipante> buscarDaParticipacaoComBloqueio(
            @Param("participacaoId") UUID participacaoId,
            @Param("tipo") TipoSolicitacao tipo,
            @Param("situacao") SituacaoSolicitacao situacao);

    /**
     * Todas as solicitações de uma participação em ordem cronológica ({@code criadoEm asc, id asc}), numa única
     * consulta (T133, RQ-T133-02/03). Usa {@code left join fetch} na visita para também trazer pedidos de retirada
     * (sem visita) e permitir que a T140 reaproveite esta mesma consulta sem consulta adicional (RQ-T140-05).
     */
    @Query("""
            select s from SolicitacaoParticipante s
            left join fetch s.visitaAgendada
            where s.participacao.id = :participacaoId
            order by s.criadoEm asc, s.id asc
            """)
    List<SolicitacaoParticipante> listarDaParticipacaoEmOrdemCronologica(
            @Param("participacaoId") UUID participacaoId);

    /**
     * Busca solicitações do estudo com bloqueio de escrita ({@code FOR UPDATE}) ao encerrar o estudo (T130,
     * RQ-T130-10/12). Usa subconsulta em vez de {@code join} para o PostgreSQL bloquear apenas a tabela de
     * solicitações, preservando a ordem estudo → solicitação sem inverter bloqueios de participação.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select s from SolicitacaoParticipante s
            where s.participacao.id in (select p.id from Participacao p where p.estudo.id = :estudoId)
              and s.tipo = :tipo
              and s.situacao = :situacao
            order by s.id asc
            """)
    List<SolicitacaoParticipante> buscarDoEstudoComBloqueio(
            @Param("estudoId") UUID estudoId,
            @Param("tipo") TipoSolicitacao tipo,
            @Param("situacao") SituacaoSolicitacao situacao);

    /** Linha da contagem de solicitações por estudo e tipo (painel e visão geral, T144). */
    interface ContagemPorEstudoETipo {
        UUID getEstudoId();

        TipoSolicitacao getTipo();

        long getTotal();
    }

    /**
     * Solicitações dos estudos informados numa situação (no painel, {@code PENDENTE}), agrupadas por estudo e tipo,
     * numa consulta só (T144). A coleção não pode ser vazia.
     */
    @Query("""
            select p.estudo.id as estudoId, s.tipo as tipo, count(s.id) as total
            from SolicitacaoParticipante s
            join s.participacao p
            where p.estudo.id in :estudos
              and s.situacao = :situacao
            group by p.estudo.id, s.tipo
            """)
    List<ContagemPorEstudoETipo> contarPorEstudoETipo(@Param("estudos") Collection<UUID> estudos,
            @Param("situacao") SituacaoSolicitacao situacao);

    /** Pedidos do estudo de um tipo e uma situação (relatório, T151). */
    interface ContagemPorTipoESituacao {
        TipoSolicitacao getTipo();

        SituacaoSolicitacao getSituacao();

        long getTotal();
    }

    /**
     * Pedidos do estudo por tipo e situação (relatório, T151). Com {@code comPeriodo}, só os criados em
     * {@code [de, antesDe)}. As {@code PENDENTE} sem período são as do painel.
     */
    @Query("""
            select s.tipo as tipo, s.situacao as situacao, count(s.id) as total
            from SolicitacaoParticipante s
            join s.participacao p
            where p.estudo.id = :estudoId
              and (:comPeriodo = false or (s.criadoEm >= :de and s.criadoEm < :antesDe))
            group by s.tipo, s.situacao
            """)
    List<ContagemPorTipoESituacao> contarPorTipoESituacaoNoEstudo(@Param("estudoId") UUID estudoId,
            @Param("comPeriodo") boolean comPeriodo, @Param("de") LocalDateTime de,
            @Param("antesDe") LocalDateTime antesDe);
}
