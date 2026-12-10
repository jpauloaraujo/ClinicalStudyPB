package UEPB.ESWII.ClinicalStudyPB;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import UEPB.ESWII.ClinicalStudyPB.support.BancoDemo;

/**
 * T128 (RF19): o script {@code R__demo_26_solicitacoes.sql} cria o estudo "Demo - Solicitações do participante" com três
 * participantes, a conta {@code demo.solicitante@clinicalstudy.test} e pedidos de reagendamento pendentes, sem
 * mexer nos estudos da Sprint 3. A T142 acrescenta {@code CAND-004} e {@code CAND-005} no mesmo estudo: por isso os
 * códigos dos participantes do script 26 são conferidos por inclusão ({@code containsAll}), não por contagem fixa.
 */
class DemoSolicitacoesTest {

    private static final String SCRIPT = "db/demo/R__demo_26_solicitacoes.sql";
    private static final String ESTUDO = BancoDemo.ESTUDO_SOLICITACOES;
    /** Participantes criados pelo script 26 (a T142 acrescenta outros ao mesmo estudo). */
    private static final List<String> CODIGOS_DO_SCRIPT_26 = List.of("CAND-001", "CAND-002", "CAND-003");

    private BancoDemo banco;

    @AfterEach
    void fechar() {
        if (banco != null) {
            banco.close();
        }
    }

    /** O banco migrado com o perfil demo já carrega o script 26 (script repetível em {@code db/demo}). */
    private JdbcTemplate demo() throws Exception {
        banco = BancoDemo.migrado();
        return banco.jdbc();
    }

    @Test
    @DisplayName("CT-01: estudo em execução, três participantes incluídos com avaliação aprovada e consentimento")
    void estudoEParticipantes() throws Exception {
        JdbcTemplate jdbc = demo();
        assertThat(jdbc.queryForObject("select titulo || '|' || status || '|' || limite_participantes from estudos "
                + "where id = cast(? as uuid)", String.class, ESTUDO))
                .isEqualTo("Demo - Solicitações do participante|EXECUCAO|8");
        assertThat(jdbc.queryForObject("select u.email from estudos e join usuarios u on u.id = e.responsavel_id "
                + "where e.id = cast(? as uuid)", String.class, ESTUDO)).isEqualTo("demo.pesquisador@clinicalstudy.test");
        assertThat(jdbc.queryForObject("select count(*) from criterios where estudo_id = cast(? as uuid) "
                + "and tipo = 'INCLUSAO'", Integer.class, ESTUDO)).isEqualTo(1);
        assertThat(jdbc.queryForList("select nome || ':' || dia_previsto || ':' || tolerancia from visitas_planejadas "
                + "where estudo_id = cast(? as uuid) order by ordem", String.class, ESTUDO))
                .containsExactly("Triagem:0:3", "Retorno A:10:7", "Retorno B:30:7");
        assertThat(jdbc.queryForObject("select count(*) from acoes a join visitas_planejadas v on v.id = a.visita_id "
                + "where v.estudo_id = cast(? as uuid) and v.nome = 'Retorno A'", Integer.class, ESTUDO)).isEqualTo(2);
        assertThat(jdbc.queryForList("select codigo || ':' || situacao from candidatos where estudo_id = cast(? as uuid) "
                + "order by codigo", String.class, ESTUDO))
                .containsAll(List.of("CAND-001:INCLUIDO", "CAND-002:INCLUIDO", "CAND-003:INCLUIDO"));
        assertThat(jdbc.queryForList("select c.codigo || ':' || datediff('DAY', p.data_inclusao, current_date) "
                + "from participacoes p join candidatos c on c.id = p.candidato_id where p.estudo_id = cast(? as uuid) "
                + "order by c.codigo", String.class, ESTUDO)).containsAll(List.of("CAND-001:5", "CAND-002:5", "CAND-003:5"));
        assertThat(jdbc.queryForObject("select count(*) from candidatos c where c.estudo_id = cast(? as uuid) "
                + "and c.codigo in ('CAND-001', 'CAND-002', 'CAND-003') "
                + "and exists (select 1 from avaliacoes_elegibilidade a where a.candidato_id = c.id and a.resultado = 'APROVADO' "
                + "and a.vigente = true) and exists (select 1 from consentimentos s where s.candidato_id = c.id) "
                + "and exists (select 1 from participacoes p where p.candidato_id = c.id)", Integer.class, ESTUDO))
                .isEqualTo(CODIGOS_DO_SCRIPT_26.size());
        assertThat(jdbc.queryForObject("select e.limite_participantes - (select count(*) from participacoes p "
                + "where p.estudo_id = e.id) from estudos e where e.id = cast(? as uuid)", Integer.class, ESTUDO))
                .isGreaterThanOrEqualTo(0);
    }

    @Test
    @DisplayName("CT-02: visitas agendadas nas datas e situações da seção 7 das convenções")
    void visitasAgendadas() throws Exception {
        JdbcTemplate jdbc = demo();

        assertThat(jdbc.queryForList("select c.codigo || ':' || vp.nome || ':' || va.situacao || ':D' "
                + "|| datediff('DAY', current_date, cast(va.data_hora_agendada as date)) || ':' || "
                + "extract(hour from va.data_hora_agendada) from visitas_agendadas va "
                + "join participacoes p on p.id = va.participacao_id join candidatos c on c.id = p.candidato_id "
                + "join visitas_planejadas vp on vp.id = va.visita_planejada_id where p.estudo_id = cast(? as uuid) "
                + "order by c.codigo, vp.ordem", String.class, ESTUDO))
                .containsExactly("CAND-001:Triagem:REALIZADA:D-5:9", "CAND-001:Retorno A:AGENDADA:D5:9",
                        "CAND-001:Retorno B:AGENDADA:D25:9", "CAND-002:Triagem:AGENDADA:D-5:14",
                        "CAND-002:Retorno A:AGENDADA:D6:10", "CAND-003:Retorno A:AGENDADA:D4:11",
                        // T142: CAND-004 (pedido de retirada pendente) e CAND-005 (retirado, visita cancelada)
                        "CAND-004:Retorno A:AGENDADA:D7:15", "CAND-005:Retorno A:CANCELADA:D8:9");
        assertThat(jdbc.queryForObject("select data_hora_realizada is not null from visitas_agendadas "
                + "where id = cast('d7300000-0000-4000-8000-000000002681' as uuid)", Boolean.class)).isTrue();
        // Retorno A de cada um dentro da janela: dia previsto 10 +- 7 contado da inclusão em D-5, isto é, de D-2 a D+12
        assertThat(jdbc.queryForObject("select count(*) from visitas_agendadas va join visitas_planejadas vp "
                + "on vp.id = va.visita_planejada_id where vp.estudo_id = cast(? as uuid) and vp.nome = 'Retorno A' "
                + "and datediff('DAY', current_date, cast(va.data_hora_agendada as date)) between -2 and 12",
                Integer.class, ESTUDO)).isEqualTo(5);
    }

    @Test
    @DisplayName("CT-03: conta demo.solicitante com perfil PARTICIPANTE, senha de teste e vínculo com CAND-001; as outras contas ficam")
    void contaDoSolicitante() throws Exception {
        JdbcTemplate jdbc = demo();

        Map<String, Object> conta = jdbc.queryForMap("select perfil, senha, ativo from usuarios where email = ?",
                BancoDemo.CONTA_SOLICITANTE);
        assertThat(conta.get("perfil")).isEqualTo("PARTICIPANTE");
        assertThat(conta.get("ativo")).isEqualTo(true);
        assertThat(new BCryptPasswordEncoder().matches("senha-de-teste", (String) conta.get("senha"))).isTrue();
        assertThat(jdbc.queryForObject("select c.codigo || ':' || c.estudo_id from candidatos c "
                + "join usuarios u on u.id = c.usuario_id where u.email = ?", String.class, BancoDemo.CONTA_SOLICITANTE))
                .isEqualTo("CAND-001:" + ESTUDO);
        // as contas da Sprint 3 continuam nos mesmos participantes
        assertThat(jdbc.queryForObject("select c.id from candidatos c join usuarios u on u.id = c.usuario_id "
                + "where u.email = 'participante@clinicalstudy.test'", String.class))
                .isEqualTo("d6300000-0000-4000-8000-000000001911");
        assertThat(jdbc.queryForObject("select c.id from candidatos c join usuarios u on u.id = c.usuario_id "
                + "where u.email = 'demo.participante@clinicalstudy.test'", String.class))
                .isEqualTo("d6300000-0000-4000-8000-000000002311");
        assertThat(jdbc.queryForObject("select count(usuario_id) from candidatos", Integer.class)).isEqualTo(3);
    }

    @Test
    @DisplayName("CT-04: pedidos de reagendamento pendentes do estudo, inclusive o pedido mobile T157")
    void pedidosPendentes() throws Exception {
        JdbcTemplate jdbc = demo();

        assertThat(jdbc.queryForObject("select count(*) from solicitacoes_participante where tipo = 'REAGENDAMENTO'",
                Integer.class)).isEqualTo(3);
        assertThat(jdbc.queryForList("select c.codigo || ':' || s.tipo || ':' || s.situacao || ':' || vp.nome "
                + "from solicitacoes_participante s join participacoes p on p.id = s.participacao_id "
                + "join candidatos c on c.id = p.candidato_id "
                + "join visitas_agendadas va on va.id = s.visita_agendada_id "
                + "join visitas_planejadas vp on vp.id = va.visita_planejada_id where s.tipo = 'REAGENDAMENTO' "
                + "order by c.codigo", String.class))
                .containsExactly("CAND-001:REAGENDAMENTO:PENDENTE:Retorno B",
                        "CAND-002:REAGENDAMENTO:PENDENTE:Retorno A",
                        "CAND-003:REAGENDAMENTO:PENDENTE:Retorno A");
        assertThat(jdbc.queryForObject("select count(*) from solicitacoes_participante where tipo = 'REAGENDAMENTO' "
                + "and length(motivo) >= 5 and respondido_em is null and resposta is null and respondido_por_id is null and versao = 0",
                Integer.class)).isEqualTo(3);
        // duas com data preferida (D+9 e D+28) e uma sem
        assertThat(jdbc.queryForList("select datediff('DAY', current_date, data_preferida) from solicitacoes_participante "
                + "where data_preferida is not null", Integer.class)).containsExactlyInAnyOrder(9, 28);
        assertThat(jdbc.queryForObject("select count(*) from solicitacoes_participante where tipo = 'REAGENDAMENTO' "
                + "and data_preferida is null", Integer.class)).isEqualTo(1);
        // O pedido T157 não altera a visita; a confirmação T157 fica na outra visita do participante.
        assertThat(jdbc.queryForObject("select count(*) from visitas_agendadas where presenca_confirmada_em is not null",
                Integer.class)).isEqualTo(1);
    }

    @Test
    @DisplayName("CT-05: duas execuções seguidas não duplicam nada e não desfazem alteração do usuário")
    void cargaEIdempotente() throws Exception {
        JdbcTemplate jdbc = demo();
        Map<String, Integer> antes = banco.contagens();
        int pedidosAntes = jdbc.queryForObject("select count(*) from solicitacoes_participante", Integer.class);
        jdbc.update("update visitas_agendadas set observacao = 'alterada na demonstracao' "
                + "where id = cast('d7300000-0000-4000-8000-000000002682' as uuid)");
        jdbc.update("update solicitacoes_participante set situacao = 'RECUSADA', resposta = 'Sem horário', "
                + "respondido_em = current_timestamp where id = cast('d7300000-0000-4000-8000-000000002691' as uuid)");

        banco.executar(SCRIPT, 2);

        assertThat(banco.contagens()).isEqualTo(antes);
        assertThat(jdbc.queryForObject("select count(*) from solicitacoes_participante", Integer.class))
                .isEqualTo(pedidosAntes);
        assertThat(jdbc.queryForObject("select observacao from visitas_agendadas "
                + "where id = cast('d7300000-0000-4000-8000-000000002682' as uuid)", String.class))
                .isEqualTo("alterada na demonstracao");
        assertThat(jdbc.queryForObject("select situacao from solicitacoes_participante "
                + "where id = cast('d7300000-0000-4000-8000-000000002691' as uuid)", String.class)).isEqualTo("RECUSADA");
    }

    @Test
    @DisplayName("CT-06: o escopo da Sprint 3 não muda com o estudo novo, nem ao repetir o script")
    void naoAlteraASprint3() throws Exception {
        JdbcTemplate jdbc = demo();
        Map<String, Integer> escopo = banco.contagens(BancoDemo.ESTUDOS_DA_SPRINT3);
        List<String> visitasDaSprint3 = visitasForaDoEstudoNovo(jdbc);

        banco.executar(SCRIPT, 2);

        assertThat(banco.contagens(BancoDemo.ESTUDOS_DA_SPRINT3)).isEqualTo(escopo);
        assertThat(visitasForaDoEstudoNovo(jdbc)).isEqualTo(visitasDaSprint3).hasSize(10);
        // o estudo de acompanhamento segue com 6 de 6 vagas ocupadas
        assertThat(jdbc.queryForObject("select count(*) from participacoes where estudo_id = cast(? as uuid)",
                Integer.class, BancoDemo.ESTUDO_ACOMPANHAMENTO)).isEqualTo(6);
        // o escopo separa os dois mundos: o banco inteiro tem o estudo e a conta a mais, o escopo não
        assertThat(banco.contagens().get("estudos")).isEqualTo(escopo.get("estudos") + 2);
        assertThat(banco.contagens().get("usuarios")).isEqualTo(escopo.get("usuarios") + 1);
        assertThat(banco.contagens().get("visitas_agendadas")).isEqualTo(escopo.get("visitas_agendadas") + 8);
    }

    private List<String> visitasForaDoEstudoNovo(JdbcTemplate jdbc) {
        return jdbc.queryForList("select cast(id as varchar) || situacao || cast(data_hora_agendada as varchar) "
                + "from visitas_agendadas where participacao_id in (select id from participacoes "
                + "where estudo_id <> cast(? as uuid)) order by id", String.class, ESTUDO);
    }

    @Test
    @DisplayName("CT-08 (T142, RQ-01): CAND-004 com pedido de retirada PENDENTE e CAND-005 retirado com pedido ATENDIDA, retirada registrada e visita cancelada")
    void pedidosDeRetirada() throws Exception {
        JdbcTemplate jdbc = demo();

        assertThat(jdbc.queryForList("select c.codigo || ':' || p.situacao || ':D' || datediff('DAY', p.data_inclusao, "
                + "current_date) || ':' || coalesce(cast(c.usuario_id as varchar), 'sem-conta') from participacoes p "
                + "join candidatos c on c.id = p.candidato_id where p.estudo_id = cast(? as uuid) "
                + "and c.codigo in ('CAND-004', 'CAND-005') order by c.codigo", String.class, ESTUDO))
                .containsExactly("CAND-004:ATIVO:D5:sem-conta", "CAND-005:RETIRADO:D5:sem-conta");
        assertThat(jdbc.queryForList("select c.codigo || ':' || s.tipo || ':' || s.situacao || ':' || "
                + "coalesce(cast(s.visita_agendada_id as varchar), 'sem-visita') || ':' || "
                + "coalesce(cast(datediff('DAY', cast(s.criado_em as date), current_date) as varchar), '?') "
                + "from solicitacoes_participante s join participacoes p on p.id = s.participacao_id "
                + "join candidatos c on c.id = p.candidato_id where s.tipo = 'RETIRADA' order by c.codigo", String.class))
                .containsExactly("CAND-004:RETIRADA:PENDENTE:sem-visita:1", "CAND-005:RETIRADA:ATENDIDA:sem-visita:3");
        // o pedido pendente não tem resposta; o atendido tem quem respondeu e quando
        assertThat(jdbc.queryForObject("select count(*) from solicitacoes_participante where id = "
                + "cast('d7300000-0000-4000-8000-000000002693' as uuid) and respondido_em is null and "
                + "respondido_por_id is null and resposta is null and length(motivo) >= 5", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from solicitacoes_participante where id = "
                + "cast('d7300000-0000-4000-8000-000000002694' as uuid) and respondido_em is not null and "
                + "respondido_por_id is not null", Integer.class)).isEqualTo(1);
        // retirada formal de CAND-005: solicitante PARTICIPANTE, em D-2, registrada pelo coordenador
        assertThat(jdbc.queryForList("select r.solicitante || ':' || datediff('DAY', r.data_retirada, current_date) "
                + "|| ':' || u.email from retiradas_participacao r join usuarios u on u.id = r.registrado_por_id "
                + "join participacoes p on p.id = r.participacao_id where p.estudo_id = cast(? as uuid)", String.class,
                ESTUDO)).containsExactly("PARTICIPANTE:2:demo.coordenador@clinicalstudy.test");
        // CAND-005: a visita foi cancelada pela retirada; CAND-004 segue com a visita agendada
        assertThat(jdbc.queryForObject("select va.situacao || ':' || va.motivo from visitas_agendadas va "
                + "where va.id = cast('d7300000-0000-4000-8000-000000002688' as uuid)", String.class))
                .isEqualTo("CANCELADA:retirada do estudo");
        // a vaga do retirado continua ocupada: 5 de 8
        assertThat(jdbc.queryForObject("select count(*) from participacoes where estudo_id = cast(? as uuid)",
                Integer.class, ESTUDO)).isEqualTo(5);
    }

    @Test
    @DisplayName("CT-09 (T142, RQ-02): com os scripts 26 e 28 há visita realizada, atrasada, pendente, cancelada e não agendada, e pedidos pendentes e atendido")
    void todasAsSituacoesDoPainel() throws Exception {
        JdbcTemplate jdbc = demo();

        assertThat(jdbc.queryForList("select distinct va.situacao from visitas_agendadas va join participacoes p "
                + "on p.id = va.participacao_id where p.estudo_id = cast(? as uuid) order by 1", String.class, ESTUDO))
                .containsExactly("AGENDADA", "CANCELADA", "REALIZADA");
        // atrasada: agendada com data anterior a hoje (CAND-002, Triagem)
        assertThat(jdbc.queryForObject("select count(*) from visitas_agendadas va join participacoes p "
                + "on p.id = va.participacao_id where p.estudo_id = cast(? as uuid) and va.situacao = 'AGENDADA' "
                + "and cast(va.data_hora_agendada as date) < current_date", Integer.class, ESTUDO)).isEqualTo(1);
        // não agendada: visita prevista sem visita agendada para uma participação ativa (Retorno B de CAND-002 a 004)
        assertThat(jdbc.queryForObject("select count(*) from participacoes p cross join visitas_planejadas vp "
                + "where p.estudo_id = cast(? as uuid) and vp.estudo_id = p.estudo_id and p.situacao = 'ATIVO' "
                + "and not exists (select 1 from visitas_agendadas va where va.participacao_id = p.id "
                + "and va.visita_planejada_id = vp.id)", Integer.class, ESTUDO)).isGreaterThan(0);
        assertThat(jdbc.queryForList("select distinct s.situacao from solicitacoes_participante s join participacoes p "
                + "on p.id = s.participacao_id where p.estudo_id = cast(? as uuid) order by 1", String.class, ESTUDO))
                .containsExactly("ATENDIDA", "PENDENTE");
        assertThat(jdbc.queryForObject("select count(*) from solicitacoes_participante where situacao = 'PENDENTE'",
                Integer.class)).isEqualTo(4);
    }

    @Test
    @DisplayName("CT-10 (T142, RQ-01): o script 28 é idempotente: repetir não duplica nada nem desfaz o que o usuário alterou")
    void scriptDeRetiradaEIdempotente() throws Exception {
        JdbcTemplate jdbc = demo();
        Map<String, Integer> antes = banco.contagens();
        int pedidosAntes = jdbc.queryForObject("select count(*) from solicitacoes_participante", Integer.class);
        jdbc.update("update solicitacoes_participante set situacao = 'ATENDIDA', respondido_em = current_timestamp "
                + "where id = cast('d7300000-0000-4000-8000-000000002693' as uuid)");

        banco.executar("db/demo/R__demo_28_pedidos_retirada.sql", 2);

        assertThat(banco.contagens()).isEqualTo(antes);
        assertThat(jdbc.queryForObject("select count(*) from solicitacoes_participante", Integer.class))
                .isEqualTo(pedidosAntes);
        assertThat(jdbc.queryForObject("select situacao from solicitacoes_participante "
                + "where id = cast('d7300000-0000-4000-8000-000000002693' as uuid)", String.class)).isEqualTo("ATENDIDA");
    }

    @Test
    @DisplayName("CT-11 (T142): o script 28 não altera os estudos da Sprint 3 e não faz nada sem o estudo do script 26")
    void scriptDeRetiradaNaoAlteraASprint3ESemEstudoNaoFazNada() throws Exception {
        JdbcTemplate jdbc = demo();
        Map<String, Integer> escopo = banco.contagens(BancoDemo.ESTUDOS_DA_SPRINT3);

        banco.executar("db/demo/R__demo_28_pedidos_retirada.sql", 2);

        assertThat(banco.contagens(BancoDemo.ESTUDOS_DA_SPRINT3)).isEqualTo(escopo);

        jdbc.update("delete from solicitacoes_participante");
        jdbc.update("delete from retiradas_participacao");
        jdbc.update("delete from visitas_agendadas where participacao_id in (select id from participacoes "
                + "where estudo_id = cast(? as uuid))", ESTUDO);
        jdbc.update("delete from consentimentos where candidato_id in (select id from candidatos where estudo_id = "
                + "cast(? as uuid))", ESTUDO);
        jdbc.update("delete from respostas_avaliacao where avaliacao_id in (select a.id from avaliacoes_elegibilidade a "
                + "join candidatos c on c.id = a.candidato_id where c.estudo_id = cast(? as uuid))", ESTUDO);
        jdbc.update("delete from avaliacoes_elegibilidade where candidato_id in (select id from candidatos "
                + "where estudo_id = cast(? as uuid))", ESTUDO);
        jdbc.update("delete from participacoes where estudo_id = cast(? as uuid)", ESTUDO);
        jdbc.update("update candidatos set usuario_id = null where estudo_id = cast(? as uuid)", ESTUDO);
        jdbc.update("delete from candidatos where estudo_id = cast(? as uuid)", ESTUDO);
        jdbc.update("delete from acoes where visita_id in (select id from visitas_planejadas where estudo_id = "
                + "cast(? as uuid))", ESTUDO);
        jdbc.update("delete from visitas_planejadas where estudo_id = cast(? as uuid)", ESTUDO);
        jdbc.update("delete from criterios where estudo_id = cast(? as uuid)", ESTUDO);
        jdbc.update("delete from historico_status_estudo where estudo_id = cast(? as uuid)", ESTUDO);
        jdbc.update("delete from estudos where id = cast(? as uuid)", ESTUDO);
        Map<String, Integer> semEstudo = banco.contagens();

        banco.executar("db/demo/R__demo_28_pedidos_retirada.sql", 1);

        assertThat(banco.contagens()).isEqualTo(semEstudo);
    }

    @Test
    @DisplayName("CT-07: sem os usuários demo (só migrations) o script não insere nada e não falha")
    void semUsuariosDemoNaoFazNada() throws Exception {
        JdbcTemplate jdbc = demo();
        jdbc.update("delete from solicitacoes_participante");
        jdbc.update("delete from retiradas_participacao");
        jdbc.update("delete from resultados_atividade");
        jdbc.update("delete from visitas_agendadas");
        jdbc.update("update candidatos set usuario_id = null");
        jdbc.update("delete from respostas_avaliacao");
        jdbc.update("delete from avaliacoes_elegibilidade");
        jdbc.update("delete from consentimentos");
        jdbc.update("delete from participacoes");
        jdbc.update("delete from candidatos");
        jdbc.update("delete from acoes");
        jdbc.update("delete from visitas_planejadas");
        jdbc.update("delete from criterios");
        jdbc.update("delete from historico_status_estudo");
        jdbc.update("delete from estudos");
        jdbc.update("delete from usuarios where email like 'demo.%'");
        Map<String, Integer> antes = banco.contagens();

        banco.executar(SCRIPT, 1);

        assertThat(banco.contagens()).isEqualTo(antes);
        assertThat(jdbc.queryForObject("select count(*) from solicitacoes_participante", Integer.class)).isZero();
    }
}
