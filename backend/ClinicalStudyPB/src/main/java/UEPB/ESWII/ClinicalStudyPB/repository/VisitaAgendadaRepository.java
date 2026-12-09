package UEPB.ESWII.ClinicalStudyPB.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.time.LocalDateTime;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoParticipacao;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoVisita;
import UEPB.ESWII.ClinicalStudyPB.domain.model.VisitaAgendada;
import jakarta.persistence.LockModeType;

public interface VisitaAgendadaRepository extends JpaRepository<VisitaAgendada, UUID> {

    interface ContagemPorParticipacao {
        UUID getParticipacaoId();
        long getTotal();
    }

    /** Só os identificadores da visita e da sua participação (T124); nenhuma entidade é carregada. */
    interface IdentificadoresDaVisita {
        UUID getParticipacaoId();

        UUID getVisitaAgendadaId();
    }

    /**
     * Identificadores da visita <b>se ela for da conta</b> (caminho {@code candidato.usuario}). É uma projeção, e não
     * uma entidade, de propósito: as escritas do participante bloqueiam a participação e a visita antes de lê-las, e
     * uma entidade já carregada aqui seria devolvida pelo Hibernate com o dado antigo, sem reler o banco.
     */
    @Query("""
            select va.participacao.id as participacaoId, va.id as visitaAgendadaId
            from VisitaAgendada va
            where va.id = :visitaAgendadaId
              and va.participacao.candidato.usuario.id = :usuarioId
            """)
    Optional<IdentificadoresDaVisita> identificadoresDaVisitaDaConta(
            @Param("visitaAgendadaId") UUID visitaAgendadaId, @Param("usuarioId") UUID usuarioId);

    boolean existsByParticipacaoIdAndVisitaPlanejadaId(UUID participacaoId, UUID visitaPlanejadaId);

    Optional<VisitaAgendada> findByParticipacaoIdAndVisitaPlanejadaId(UUID participacaoId, UUID visitaPlanejadaId);

    @EntityGraph(attributePaths = {"visitaPlanejada", "participacao.candidato", "participacao.estudo",
            "criadoPor", "alteradoPor"})
    List<VisitaAgendada> findByParticipacaoIdOrderByVisitaPlanejadaOrdemAsc(UUID participacaoId);

    @EntityGraph(attributePaths = {"visitaPlanejada", "participacao.candidato", "participacao.estudo",
            "criadoPor", "alteradoPor"})
    @Query("select va from VisitaAgendada va where va.id = :id")
    Optional<VisitaAgendada> buscarParaReagendar(@Param("id") UUID id);

    long countByParticipacaoId(UUID participacaoId);

    @Query(value = """
            select va from VisitaAgendada va
            join fetch va.visitaPlanejada
            join fetch va.participacao p
            join fetch p.candidato
            where p.estudo.id = :estudoId
              and va.dataHoraAgendada >= :de
              and va.dataHoraAgendada <= :ate
              and va.dataHoraAgendada < :antesDe
              and va.situacao in :situacoes
              and p.situacao in :situacoesParticipacao
              and ((:aceitarConfirmadas = true and va.presencaConfirmadaEm is not null)
                or (:aceitarNaoConfirmadas = true and va.presencaConfirmadaEm is null))
            """,
            countQuery = """
                    select count(va) from VisitaAgendada va
                    where va.participacao.estudo.id = :estudoId
                      and va.dataHoraAgendada >= :de
                      and va.dataHoraAgendada <= :ate
                      and va.dataHoraAgendada < :antesDe
                      and va.situacao in :situacoes
                      and va.participacao.situacao in :situacoesParticipacao
                      and ((:aceitarConfirmadas = true and va.presencaConfirmadaEm is not null)
                        or (:aceitarNaoConfirmadas = true and va.presencaConfirmadaEm is null))
                    """)
    /**
     * Nenhum parâmetro pode ser nulo: o PostgreSQL não infere o tipo de {@code ? is null}. Quem chama passa um
     * intervalo amplo no lugar de "sem filtro de data", a lista de todas as situações no lugar de "sem filtro" e
     * os dois booleanos {@code true} no lugar de "sem filtro de confirmação" (T133). {@code antesDe} é o limite
     * exclusivo usado pelo filtro {@code atrasada=true} (data e hora anterior a agora) e {@code situacoesParticipacao}
     * restringe o mesmo filtro aos participantes ativos (T146); sem o filtro, um instante distante e todas as
     * situações.
     */
    Page<VisitaAgendada> buscarAgenda(@Param("estudoId") UUID estudoId,
            @Param("de") LocalDateTime de, @Param("ate") LocalDateTime ate,
            @Param("antesDe") LocalDateTime antesDe,
            @Param("situacoes") Collection<SituacaoVisita> situacoes,
            @Param("situacoesParticipacao") Collection<SituacaoParticipacao> situacoesParticipacao,
            @Param("aceitarConfirmadas") boolean aceitarConfirmadas,
            @Param("aceitarNaoConfirmadas") boolean aceitarNaoConfirmadas, Pageable pageable);

    @Query("""
            select va.participacao.id as participacaoId, count(va.id) as total
            from VisitaAgendada va
            where va.participacao.estudo.id = :estudoId
            group by va.participacao.id
            """)
    List<ContagemPorParticipacao> contarPorParticipacaoNoEstudo(@Param("estudoId") UUID estudoId);

    /** Agendamentos da participação com a visita prevista, numa consulta só (histórico do participante, T96). */
    @Query("select va from VisitaAgendada va join fetch va.visitaPlanejada where va.participacao.id = :participacaoId")
    List<VisitaAgendada> listarComVisitaPlanejada(@Param("participacaoId") UUID participacaoId);

    /**
     * Carrega a visita com bloqueio de escrita da linha até o fim da transação: dois desfechos simultâneos para a
     * mesma visita são atendidos um por vez, e o segundo já encontra a visita finalizada (T81). A consulta não faz
     * {@code join fetch}: o PostgreSQL não aceita {@code FOR UPDATE} com junção externa.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from VisitaAgendada v where v.id = :id")
    Optional<VisitaAgendada> buscarComBloqueio(@Param("id") UUID id);

    /**
     * Visitas futuras de uma participação em uma situação específica (usada na retirada de participante, T102,
     * para cancelar em cascata apenas as visitas {@code AGENDADA} com {@code dataHoraAgendada > agora}).
     *
     * <p>Bloqueia as linhas (T141, RQ-T141-05): sem isso, um desfecho que confirma no meio da retirada faz o
     * {@code UPDATE} da retirada falhar por versão (500). Com o bloqueio, a retirada espera o desfecho e relê a visita já
     * cancelada, que então nem entra na lista. Ordem de bloqueio: participação, visita, solicitação.</p>
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select va from VisitaAgendada va
            where va.participacao.id = :participacaoId
              and va.situacao = :situacao
              and va.dataHoraAgendada > :agora
            order by va.dataHoraAgendada asc, va.id asc
            """)
    List<VisitaAgendada> listarFuturasPorSituacao(@Param("participacaoId") UUID participacaoId,
            @Param("situacao") SituacaoVisita situacao, @Param("agora") LocalDateTime agora);

    long countByParticipacaoIdAndSituacaoAndMotivo(UUID participacaoId, SituacaoVisita situacao, String motivo);

    /** Total de visitas de uma situação (resumo de comparecimento do app, T116). */
    interface ContagemPorSituacao {
        SituacaoVisita getSituacao();
        long getTotal();
    }

    /**
     * Próximas visitas do participante (T116): as de uma situação (AGENDADA) a partir de {@code agora}, da mais
     * próxima para a mais distante. Parte das <b>participações da conta logada</b> (nunca de um id do cliente) e traz a
     * visita prevista e o estudo na mesma consulta, para não haver consulta por linha. {@code participacoes} não pode
     * ser vazio (quem chama devolve a lista vazia antes).
     */
    @Query("""
            select va from VisitaAgendada va
            join fetch va.visitaPlanejada
            join fetch va.participacao p
            join fetch p.estudo
            where p.id in :participacoes
              and va.situacao = :situacao
              and va.dataHoraAgendada >= :agora
            order by va.dataHoraAgendada asc, va.id asc
            """)
    List<VisitaAgendada> proximasDasParticipacoes(@Param("participacoes") Collection<UUID> participacoes,
            @Param("situacao") SituacaoVisita situacao, @Param("agora") LocalDateTime agora);

    /**
     * Histórico de comparecimento do participante (T116): visitas nas situações pedidas (REALIZADA, AUSENTE e
     * CANCELADA), da mais recente para a mais antiga, paginado. O desempate pelo id mantém a ordem estável entre as
     * páginas. Traz a visita prevista e o estudo na mesma consulta.
     */
    @Query(value = """
            select va from VisitaAgendada va
            join fetch va.visitaPlanejada
            join fetch va.participacao p
            join fetch p.estudo
            where p.id in :participacoes
              and va.situacao in :situacoes
            order by va.dataHoraAgendada desc, va.id desc
            """,
            countQuery = """
                    select count(va) from VisitaAgendada va
                    where va.participacao.id in :participacoes
                      and va.situacao in :situacoes
                    """)
    Page<VisitaAgendada> historicoDasParticipacoes(@Param("participacoes") Collection<UUID> participacoes,
            @Param("situacoes") Collection<SituacaoVisita> situacoes, Pageable pageable);

    /** Totais por situação das visitas das participações, para o resumo do histórico (T116): uma consulta só. */
    @Query("""
            select va.situacao as situacao, count(va.id) as total
            from VisitaAgendada va
            where va.participacao.id in :participacoes
              and va.situacao in :situacoes
            group by va.situacao
            """)
    List<ContagemPorSituacao> contarPorSituacao(@Param("participacoes") Collection<UUID> participacoes,
            @Param("situacoes") Collection<SituacaoVisita> situacoes);

    /**
     * Contagens de visitas de um estudo para o painel (T144); cada campo segue
     * {@code docs/sprint4/indicadores-do-painel.md}.
     */
    interface ContagemDoPainel {
        UUID getEstudoId();

        Long getRealizadas();

        Long getAusentes();

        Long getCanceladas();

        Long getPendentes();

        Long getAtrasadas();

        Long getConfirmadasProximos7Dias();

        /** Agendamentos (em qualquer situação) de participantes ativos: base das não agendadas. */
        Long getAgendamentosDeAtivos();
    }

    /**
     * Contagens de visitas do painel por estudo, numa consulta só, sem carregar entidades (T144, RQ-T144-01/02).
     *
     * <ul>
     * <li>realizadas, ausentes e canceladas contam todas as participações (histórico);</li>
     * <li>pendentes ({@code AGENDADA} com {@code dataHoraAgendada >= agora}) e atrasadas ({@code AGENDADA} com
     * {@code dataHoraAgendada < agora}) contam só participantes {@code ATIVO};</li>
     * <li>confirmadas: pendentes com presença confirmada e {@code dataHoraAgendada < fimDaJanela} (início do 8º dia);</li>
     * <li>agendamentos de ativos: base de {@code naoAgendadas = ativos × previstas − agendamentosDeAtivos}.</li>
     * </ul>
     *
     * <p>É a mesma consulta para o painel de um estudo e para a visão geral: as fórmulas ficam num lugar só. Estudo
     * sem visita agendada não aparece (quem lê completa com zero). A coleção não pode ser vazia.</p>
     */
    @Query("""
            select p.estudo.id as estudoId,
              coalesce(sum(case when va.situacao = UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoVisita.REALIZADA then 1L else 0L end), 0L) as realizadas,
              coalesce(sum(case when va.situacao = UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoVisita.AUSENTE then 1L else 0L end), 0L) as ausentes,
              coalesce(sum(case when va.situacao = UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoVisita.CANCELADA then 1L else 0L end), 0L) as canceladas,
              coalesce(sum(case when va.situacao = UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoVisita.AGENDADA
                                 and p.situacao = UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoParticipacao.ATIVO
                                 and va.dataHoraAgendada >= :agora then 1L else 0L end), 0L) as pendentes,
              coalesce(sum(case when va.situacao = UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoVisita.AGENDADA
                                 and p.situacao = UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoParticipacao.ATIVO
                                 and va.dataHoraAgendada < :agora then 1L else 0L end), 0L) as atrasadas,
              coalesce(sum(case when va.situacao = UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoVisita.AGENDADA
                                 and p.situacao = UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoParticipacao.ATIVO
                                 and va.dataHoraAgendada >= :agora
                                 and va.dataHoraAgendada < :fimDaJanela
                                 and va.presencaConfirmadaEm is not null then 1L else 0L end), 0L) as confirmadasProximos7Dias,
              coalesce(sum(case when p.situacao = UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoParticipacao.ATIVO then 1L else 0L end), 0L)
                as agendamentosDeAtivos
            from VisitaAgendada va
            join va.participacao p
            where p.estudo.id in :estudos
            group by p.estudo.id
            """)
    List<ContagemDoPainel> contarParaOPainel(@Param("estudos") Collection<UUID> estudos,
            @Param("agora") LocalDateTime agora, @Param("fimDaJanela") LocalDateTime fimDaJanela);

    /** Contagens de visitas de uma visita prevista para o relatório (T151); mesmas definições do painel. */
    interface ContagemPorVisitaPrevista {
        UUID getVisitaPlanejadaId();

        Long getRealizadas();

        Long getAusentes();

        Long getCanceladas();

        Long getPendentes();

        Long getAtrasadas();
    }

    /**
     * Contagens do relatório por visita prevista, numa consulta só (RQ-T151-06). As fórmulas são as de
     * {@link #contarParaOPainel}: histórico para realizadas, ausentes e canceladas; só participantes ativos para
     * pendentes e atrasadas. Com {@code comPeriodo}, só visitas agendadas em {@code [de, antesDe)}. Visita prevista sem
     * nenhum agendamento não aparece: quem lê completa com zero.
     */
    @Query("""
            select vp.id as visitaPlanejadaId,
              coalesce(sum(case when va.situacao = UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoVisita.REALIZADA then 1L else 0L end), 0L) as realizadas,
              coalesce(sum(case when va.situacao = UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoVisita.AUSENTE then 1L else 0L end), 0L) as ausentes,
              coalesce(sum(case when va.situacao = UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoVisita.CANCELADA then 1L else 0L end), 0L) as canceladas,
              coalesce(sum(case when va.situacao = UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoVisita.AGENDADA
                                 and p.situacao = UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoParticipacao.ATIVO
                                 and va.dataHoraAgendada >= :agora then 1L else 0L end), 0L) as pendentes,
              coalesce(sum(case when va.situacao = UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoVisita.AGENDADA
                                 and p.situacao = UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoParticipacao.ATIVO
                                 and va.dataHoraAgendada < :agora then 1L else 0L end), 0L) as atrasadas
            from VisitaAgendada va
            join va.participacao p
            join va.visitaPlanejada vp
            where p.estudo.id = :estudoId
              and (:comPeriodo = false or (va.dataHoraAgendada >= :de and va.dataHoraAgendada < :antesDe))
            group by vp.id
            """)
    List<ContagemPorVisitaPrevista> contarParaORelatorio(@Param("estudoId") UUID estudoId,
            @Param("agora") LocalDateTime agora, @Param("comPeriodo") boolean comPeriodo,
            @Param("de") LocalDateTime de, @Param("antesDe") LocalDateTime antesDe);

    /** Um par (participante ativo, visita prevista) sem agendamento em nenhuma situação. */
    interface VisitaNaoAgendada {
        UUID getVisitaPlanejadaId();

        int getDiaPrevisto();

        java.time.LocalDate getDataInclusao();
    }

    /**
     * Pares de participante ativo e visita prevista sem nenhum agendamento (as "não agendadas" do painel). O relatório
     * conta as linhas por visita prevista; com período, filtra pela data sugerida, {@code dataInclusao + diaPrevisto}
     * (RQ-T150-04). Uma consulta, qualquer que seja o número de participantes.
     */
    @Query("""
            select vp.id as visitaPlanejadaId, vp.diaPrevisto as diaPrevisto, p.dataInclusao as dataInclusao
            from Participacao p, VisitaPlanejada vp
            where p.estudo.id = :estudoId
              and vp.estudo.id = :estudoId
              and p.situacao = UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoParticipacao.ATIVO
              and not exists (select 1 from VisitaAgendada va
                              where va.participacao = p and va.visitaPlanejada = vp)
            """)
    List<VisitaNaoAgendada> listarNaoAgendadasDeAtivos(@Param("estudoId") UUID estudoId);
}
