package UEPB.ESWII.ClinicalStudyPB;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;

import org.flywaydb.core.Flyway;

import UEPB.ESWII.ClinicalStudyPB.support.BancoDemo;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/** T63: migrations reais em bancos isolados, sem alterar o PostgreSQL local. */
class DemoDataIntegrationTest {

    private final List<SingleConnectionDataSource> bancos = new ArrayList<>();

    @AfterEach
    void fecharBancos() {
        bancos.forEach(SingleConnectionDataSource::destroy);
    }

    private static final String ESTUDO_PLANEJAMENTO = "d6300000-0000-4000-8000-000000000101";
    private static final String ESTUDO_RECRUTAMENTO = "d6300000-0000-4000-8000-000000000102";
    private static final String ESTUDO_ACOMPANHAMENTO = "d6300000-0000-4000-8000-000000001901";
    private static final String CANDIDATO_PRONTO = "d6300000-0000-4000-8000-000000000504";
    private static final List<String> SCRIPTS_DEMO = List.of(
            "R__dados_demonstracao.sql",
            "R__demo_19_visitas_agendadas.sql",
            "R__demo_20_desfechos.sql",
            "R__demo_21_resultados.sql",
            "R__demo_22_historico.sql",
            "R__demo_23_retiradas.sql",
            "R__demo_24_conta_participante.sql",
            "R__demo_26_solicitacoes.sql",
            "R__demo_28_pedidos_retirada.sql",
            "R__demo_29_release2_consolidada.sql");

    @Test
    @DisplayName("T63: o perfil normal nao executa a carga adicional de demonstracao")
    void perfilNormalNaoCarregaDemo() throws Exception {
        SingleConnectionDataSource banco = novoBanco();
        Properties padrao = PropertiesLoaderUtils.loadProperties(new ClassPathResource("application.properties"));
        Flyway flyway = Flyway.configure().dataSource(banco)
                .locations(padrao.getProperty("spring.flyway.locations").split(",")).load();
        flyway.migrate();

        assertThat(new JdbcTemplate(banco).queryForObject(
                "select count(*) from usuarios where email like 'demo.%'", Integer.class)).isZero();
        assertThat(flyway.info().applied()).noneMatch(info -> "dados demonstracao".equals(info.getDescription()));
    }

    @Test
    @DisplayName("T63: perfil demo cria perfis, planejamento e recrutamento com uma ultima vaga")
    void demoCarregaCenarioConsistente() throws Exception {
        SingleConnectionDataSource banco = novoBanco();
        Flyway flyway = migrarDemo(banco);
        JdbcTemplate jdbc = new JdbcTemplate(banco);

        assertThat(flyway.info().applied()).anyMatch(info -> info.getVersion() == null);
        assertThat(jdbc.queryForList("select perfil from usuarios where email like 'demo.%' and email <> '" + BancoDemo.CONTA_SOLICITANTE + "' order by perfil", String.class))
                .containsExactly("ADMINISTRADOR", "COORDENADOR", "PARTICIPANTE", "PESQUISADOR");
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        assertThat(jdbc.queryForList("select senha from usuarios where email like 'demo.%'", String.class))
                .allSatisfy(hash -> assertThat(encoder.matches("senha-de-teste", hash)).isTrue());
        assertThat(jdbc.queryForObject("select status from estudos where id = cast(? as uuid)", String.class,
                ESTUDO_PLANEJAMENTO)).isEqualTo("PLANEJAMENTO");
        assertThat(jdbc.queryForObject("select status from estudos where id = cast(? as uuid)", String.class,
                ESTUDO_RECRUTAMENTO)).isEqualTo("RECRUTAMENTO");
        assertThat(jdbc.queryForObject("select count(*) from criterios where estudo_id = cast(? as uuid)",
                Integer.class, ESTUDO_PLANEJAMENTO)).isEqualTo(2);
        assertThat(jdbc.queryForObject("select count(*) from visitas_planejadas where estudo_id = cast(? as uuid)",
                Integer.class, ESTUDO_PLANEJAMENTO)).isEqualTo(2);
        assertThat(jdbc.queryForList("select situacao from candidatos where estudo_id = cast(? as uuid) order by codigo",
                String.class, ESTUDO_RECRUTAMENTO))
                .containsExactly("CADASTRADO", "NAO_ELEGIVEL", "ELEGIVEL", "CONSENTIDO", "INCLUIDO", "CONSENTIDO");
        assertThat(jdbc.queryForObject("""
                select e.limite_participantes - (select count(*) from participacoes p where p.estudo_id = e.id)
                from estudos e where e.id = cast(? as uuid)
                """, Integer.class, ESTUDO_RECRUTAMENTO)).isEqualTo(1);
        // Duas pessoas prontas disputam a ultima vaga no roteiro de demonstracao.
        assertThat(jdbc.queryForObject("""
                select count(*) from candidatos c
                join avaliacoes_elegibilidade a on a.candidato_id = c.id and a.vigente = true
                join consentimentos co on co.candidato_id = c.id
                where c.estudo_id = cast(? as uuid) and c.situacao = 'CONSENTIDO' and a.resultado = 'APROVADO'
                """, Integer.class, ESTUDO_RECRUTAMENTO)).isEqualTo(2);
        assertThat(jdbc.queryForObject("""
                select count(*) from avaliacoes_elegibilidade a where a.candidato_id in
                (select id from candidatos where estudo_id = cast(? as uuid)) and
                (select count(*) from respostas_avaliacao r where r.avaliacao_id = a.id) <> 2
                """, Integer.class, ESTUDO_RECRUTAMENTO)).isZero();
    }

    @Test
    @DisplayName("T63: executar novamente nao duplica dados nem desfaz alteracoes do usuario")
    void cargaPodeSerRepetidaSemSobrescreverDados() throws Exception {
        SingleConnectionDataSource banco = novoBanco();
        Flyway flyway = migrarDemo(banco);
        JdbcTemplate jdbc = new JdbcTemplate(banco);
        Map<String, Integer> antes = contagens(jdbc);

        jdbc.update("update estudos set titulo = 'Titulo alterado na demonstracao' where id = cast(? as uuid)",
                ESTUDO_PLANEJAMENTO);
        jdbc.update("update candidatos set contato = 'contato ficticio alterado' where id = cast(? as uuid)",
                CANDIDATO_PRONTO);
        // O Flyway normalmente nao repete um R__ sem mudanca de checksum. A execucao
        // direta duas vezes tambem prova idempotencia se o arquivo for atualizado.
        try (Connection conexao = banco.getConnection()) {
            ClassPathResource script = new ClassPathResource("db/demo/R__dados_demonstracao.sql");
            ScriptUtils.executeSqlScript(conexao, script);
            ScriptUtils.executeSqlScript(conexao, script);
        }
        flyway.migrate();

        assertThat(contagens(jdbc)).isEqualTo(antes);
        assertThat(jdbc.queryForObject("select titulo from estudos where id = cast(? as uuid)", String.class,
                ESTUDO_PLANEJAMENTO)).isEqualTo("Titulo alterado na demonstracao");
        assertThat(jdbc.queryForObject("select contato from candidatos where id = cast(? as uuid)", String.class,
                CANDIDATO_PRONTO)).isEqualTo("contato ficticio alterado");
    }

    @Test
    @DisplayName("T74: o estudo de acompanhamento tem 3 participantes e visitas agendadas em situacoes diferentes, sem mexer no estudo da T63")
    void demoCarregaEstudoDeAcompanhamento() throws Exception {
        SingleConnectionDataSource banco = novoBanco();
        migrarDemo(banco);
        JdbcTemplate jdbc = new JdbcTemplate(banco);

        assertThat(jdbc.queryForObject("select status from estudos where id = cast(? as uuid)", String.class,
                ESTUDO_ACOMPANHAMENTO)).isEqualTo("EXECUCAO");
        assertThat(jdbc.queryForObject("select limite_participantes from estudos where id = cast(? as uuid)",
                Integer.class, ESTUDO_ACOMPANHAMENTO)).isEqualTo(6);
        assertThat(jdbc.queryForObject("select count(*) from criterios where estudo_id = cast(? as uuid) and tipo = 'INCLUSAO'",
                Integer.class, ESTUDO_ACOMPANHAMENTO)).isEqualTo(1);
        assertThat(jdbc.queryForList("select nome || ':' || dia_previsto || ':' || tolerancia from visitas_planejadas "
                + "where estudo_id = cast(? as uuid) order by ordem", String.class, ESTUDO_ACOMPANHAMENTO))
                .containsExactly("Triagem:0:3", "Retorno 30 dias:30:5", "Retorno 60 dias:60:7");
        assertThat(jdbc.queryForObject("select count(*) from acoes a join visitas_planejadas v on v.id = a.visita_id "
                + "where v.estudo_id = cast(? as uuid)", Integer.class, ESTUDO_ACOMPANHAMENTO)).isEqualTo(6);
        assertThat(jdbc.queryForObject("select count(*) from acoes a join visitas_planejadas v on v.id = a.visita_id "
                + "where v.estudo_id = cast(? as uuid) and a.categoria = 'AVALIACAO_CLINICA'", Integer.class,
                ESTUDO_ACOMPANHAMENTO)).isEqualTo(3);
        assertThat(jdbc.queryForList("select estado_novo from historico_status_estudo where estudo_id = cast(? as uuid) "
                + "order by data_hora", String.class, ESTUDO_ACOMPANHAMENTO)).containsExactly("EXECUCAO");

        // Tres participantes incluidos, cada um com avaliacao aprovada e consentimento, na data de inclusao esperada (D-20, D-3, D-1)
        assertThat(jdbc.queryForList("select c.codigo || ':' || datediff('DAY', p.data_inclusao, current_date) "
                + "from participacoes p join candidatos c on c.id = p.candidato_id where p.estudo_id = cast(? as uuid) "
                + "and c.codigo <= 'CAND-003' order by c.codigo", String.class, ESTUDO_ACOMPANHAMENTO))
                .containsExactly("CAND-001:20", "CAND-002:3", "CAND-003:1");
        assertThat(jdbc.queryForObject("select count(*) from candidatos c "
                + "join avaliacoes_elegibilidade a on a.candidato_id = c.id and a.vigente = true and a.resultado = 'APROVADO' "
                + "join consentimentos co on co.candidato_id = c.id "
                + "where c.estudo_id = cast(? as uuid) and c.situacao = 'INCLUIDO' and c.codigo <= 'CAND-003'", Integer.class,
                ESTUDO_ACOMPANHAMENTO)).isEqualTo(3);

        // Visitas agendadas: P1 Triagem REALIZADA e Retorno 30 AGENDADA em D+10 09:30; P2 Triagem AGENDADA em D 15:00; P3 nenhuma
        assertThat(jdbc.queryForList("select c.codigo || ':' || vp.nome || ':' || va.situacao from visitas_agendadas va "
                + "join participacoes p on p.id = va.participacao_id join candidatos c on c.id = p.candidato_id "
                + "join visitas_planejadas vp on vp.id = va.visita_planejada_id where c.codigo <= 'CAND-003' and c.estudo_id = cast('" + ESTUDO_ACOMPANHAMENTO + "' as uuid) "
                + "order by c.codigo, vp.ordem", String.class))
                .containsExactly("CAND-001:Triagem:REALIZADA", "CAND-001:Retorno 30 dias:AGENDADA", "CAND-002:Triagem:AGENDADA");
        assertThat(jdbc.queryForObject("select count(*) from visitas_agendadas va join participacoes p on p.id = va.participacao_id "
                + "join candidatos c on c.id = p.candidato_id where c.codigo = 'CAND-003' and p.estudo_id = cast(? as uuid)",
                Integer.class, ESTUDO_ACOMPANHAMENTO)).isZero();
        assertThat(jdbc.queryForObject("select data_hora_realizada is not null from visitas_agendadas "
                + "where id = cast('d6300000-0000-4000-8000-000000001981' as uuid)", Boolean.class)).isTrue();
        assertThat(jdbc.queryForObject("select datediff('DAY', current_date, cast(data_hora_agendada as date)) "
                + "from visitas_agendadas where id = cast('d6300000-0000-4000-8000-000000001982' as uuid)", Integer.class))
                .isEqualTo(10);

        // O estudo de recrutamento da T63 segue intacto
        assertThat(jdbc.queryForObject("select status from estudos where id = cast(? as uuid)", String.class,
                ESTUDO_RECRUTAMENTO)).isEqualTo("RECRUTAMENTO");
        assertThat(jdbc.queryForObject("select count(*) from participacoes where estudo_id = cast(? as uuid)",
                Integer.class, ESTUDO_RECRUTAMENTO)).isEqualTo(1);
    }

    @Test
    @DisplayName("T74: duas cargas do script de acompanhamento nao duplicam nada nem desfazem alteracoes do usuario")
    void cargaDoAcompanhamentoEIdempotente() throws Exception {
        SingleConnectionDataSource banco = novoBanco();
        migrarDemo(banco);
        JdbcTemplate jdbc = new JdbcTemplate(banco);
        Map<String, Integer> antes = contagens(jdbc);
        jdbc.update("update visitas_agendadas set observacao = 'alterada na demonstracao' "
                + "where id = cast('d6300000-0000-4000-8000-000000001983' as uuid)");

        try (Connection conexao = banco.getConnection()) {
            ClassPathResource script = new ClassPathResource("db/demo/R__demo_19_visitas_agendadas.sql");
            ScriptUtils.executeSqlScript(conexao, script);
            ScriptUtils.executeSqlScript(conexao, script);
        }

        assertThat(contagens(jdbc)).isEqualTo(antes);
        // 3 visitas do script da T74 (P1 e P2), 5 da T84 (P4 e P5) e 2 da T105 (P6)
        assertThat(antes.get("visitas_agendadas")).isEqualTo(10);
        assertThat(jdbc.queryForObject("select observacao from visitas_agendadas "
                + "where id = cast('d6300000-0000-4000-8000-000000001983' as uuid)", String.class))
                .isEqualTo("alterada na demonstracao");
    }

    @Test
    @DisplayName("T84: P4 e P5 completam o estudo com visitas em todas as situacoes (e com P6 fecha 6 de 6 vagas)")
    void demoCarregaDesfechos() throws Exception {
        SingleConnectionDataSource banco = novoBanco();
        migrarDemo(banco);
        JdbcTemplate jdbc = new JdbcTemplate(banco);

        // Seis participantes no estudo (limite 6, com P6 da T105); P4 em D-35 e P5 em D-10, ambos com avaliacao aprovada e consentimento
        assertThat(jdbc.queryForObject("select count(*) from participacoes where estudo_id = cast(? as uuid)",
                Integer.class, ESTUDO_ACOMPANHAMENTO)).isEqualTo(6);
        assertThat(jdbc.queryForList("select c.codigo || ':' || datediff('DAY', p.data_inclusao, current_date) "
                + "from participacoes p join candidatos c on c.id = p.candidato_id where p.estudo_id = cast(? as uuid) "
                + "and c.codigo in ('CAND-004', 'CAND-005') order by c.codigo", String.class, ESTUDO_ACOMPANHAMENTO))
                .containsExactly("CAND-004:35", "CAND-005:10");
        assertThat(jdbc.queryForObject("select count(*) from candidatos c "
                + "join avaliacoes_elegibilidade a on a.candidato_id = c.id and a.vigente = true and a.resultado = 'APROVADO' "
                + "join consentimentos co on co.candidato_id = c.id "
                + "where c.estudo_id = cast(? as uuid) and c.situacao = 'INCLUIDO' and c.codigo in ('CAND-004', 'CAND-005')",
                Integer.class, ESTUDO_ACOMPANHAMENTO)).isEqualTo(2);

        // Visitas de P4 e P5: situacao, dia agendado relativo a hoje (D) e motivo
        assertThat(jdbc.queryForList("select c.codigo || ':' || vp.nome || ':' || va.situacao || ':D' "
                + "|| datediff('DAY', current_date, cast(va.data_hora_agendada as date)) || ':' || coalesce(va.motivo, '-') "
                + "from visitas_agendadas va join participacoes p on p.id = va.participacao_id "
                + "join candidatos c on c.id = p.candidato_id join visitas_planejadas vp on vp.id = va.visita_planejada_id "
                + "where c.codigo in ('CAND-004', 'CAND-005') and c.estudo_id = cast(? as uuid) "
                + "order by c.codigo, vp.ordem", String.class, ESTUDO_ACOMPANHAMENTO))
                .containsExactly("CAND-004:Triagem:REALIZADA:D-35:-", "CAND-004:Retorno 30 dias:AUSENTE:D-4:-",
                        "CAND-004:Retorno 60 dias:CANCELADA:D25:Participante em viagem",
                        "CAND-005:Triagem:CANCELADA:D-8:Consulta remarcada pelo centro",
                        "CAND-005:Retorno 30 dias:AGENDADA:D20:-");
        // Visitas do P5 sem agendamento: o Retorno 60
        assertThat(jdbc.queryForObject("select count(*) from visitas_agendadas va join participacoes p on p.id = va.participacao_id "
                + "join candidatos c on c.id = p.candidato_id join visitas_planejadas vp on vp.id = va.visita_planejada_id "
                + "where c.estudo_id = cast('d6300000-0000-4000-8000-000000001901' as uuid) and c.codigo = 'CAND-005' and vp.nome = 'Retorno 60 dias'", Integer.class)).isZero();

        // Todas as situacoes presentes no estudo, respeitando as constraints da T73 (inclui P6 da T105)
        assertThat(jdbc.queryForList("select va.situacao || ':' || count(*) from visitas_agendadas va "
                + "join participacoes p on p.id = va.participacao_id where p.estudo_id in (cast('" + ESTUDO_ACOMPANHAMENTO
                + "' as uuid)) group by va.situacao order by va.situacao", String.class))
                .containsExactly("AGENDADA:3", "AUSENTE:1", "CANCELADA:3", "REALIZADA:3");
        assertThat(jdbc.queryForObject("select count(*) from visitas_agendadas where situacao = 'REALIZADA' "
                + "and data_hora_realizada is null", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from visitas_agendadas where situacao = 'CANCELADA' "
                + "and motivo is null", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from visitas_agendadas va join usuarios u on u.id = va.criado_por_id "
                + "join usuarios a on a.id = va.alterado_por_id where u.email = 'demo.coordenador@clinicalstudy.test' "
                + "and a.email = 'demo.coordenador@clinicalstudy.test' and va.participacao_id in "
                + "(select id from participacoes where estudo_id = cast('" + ESTUDO_ACOMPANHAMENTO + "' as uuid))",
                Integer.class)).isEqualTo(10);

        // Ids no padrao 0000000020NN e o P4 sem visitas duplicadas pelo script da T95 (demo 22)
        assertThat(jdbc.queryForObject("select count(*) from visitas_agendadas where id in ("
                + "cast('d6300000-0000-4000-8000-000000002081' as uuid), cast('d6300000-0000-4000-8000-000000002082' as uuid), "
                + "cast('d6300000-0000-4000-8000-000000002083' as uuid), cast('d6300000-0000-4000-8000-000000002084' as uuid), "
                + "cast('d6300000-0000-4000-8000-000000002085' as uuid))", Integer.class)).isEqualTo(5);
        assertThat(jdbc.queryForObject("select count(*) from visitas_agendadas va join participacoes p on p.id = va.participacao_id "
                + "join candidatos c on c.id = p.candidato_id where c.estudo_id = cast('d6300000-0000-4000-8000-000000001901' as uuid) and c.codigo = 'CAND-004'", Integer.class)).isEqualTo(3);

        // O estudo de recrutamento da T63 e o estudo de acompanhamento (limite) seguem intactos
        assertThat(jdbc.queryForObject("select count(*) from participacoes where estudo_id = cast(? as uuid)",
                Integer.class, ESTUDO_RECRUTAMENTO)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select limite_participantes from estudos where id = cast(? as uuid)",
                Integer.class, ESTUDO_ACOMPANHAMENTO)).isEqualTo(6);
    }

    @Test
    @DisplayName("T84: duas cargas do script de desfechos nao duplicam nada nem desfazem alteracoes do usuario")
    void cargaDosDesfechosEIdempotente() throws Exception {
        SingleConnectionDataSource banco = novoBanco();
        Flyway flyway = migrarDemo(banco);
        JdbcTemplate jdbc = new JdbcTemplate(banco);
        Map<String, Integer> antes = contagens(jdbc);
        jdbc.update("update visitas_agendadas set observacao = 'alterada na demonstracao' "
                + "where id = cast('d6300000-0000-4000-8000-000000002085' as uuid)");

        try (Connection conexao = banco.getConnection()) {
            ClassPathResource script = new ClassPathResource("db/demo/R__demo_20_desfechos.sql");
            ScriptUtils.executeSqlScript(conexao, script);
            ScriptUtils.executeSqlScript(conexao, script);
        }
        flyway.migrate();

        assertThat(contagens(jdbc)).isEqualTo(antes);
        assertThat(antes.get("participacoes")).isEqualTo(7);
        assertThat(antes.get("visitas_agendadas")).isEqualTo(10);
        assertThat(jdbc.queryForObject("select observacao from visitas_agendadas "
                + "where id = cast('d6300000-0000-4000-8000-000000002085' as uuid)", String.class))
                .isEqualTo("alterada na demonstracao");
    }

    @Test
    @DisplayName("T90: o demo traz o resultado da pressao arterial na Triagem realizada do P1, pelo pesquisador demo, e deixa as demais avaliacoes pendentes")
    void demoCarregaResultadosDasAvaliacoes() throws Exception {
        SingleConnectionDataSource banco = novoBanco();
        migrarDemo(banco);
        JdbcTemplate jdbc = new JdbcTemplate(banco);

        // P4 (CAND-004) e a Triagem dele entram pelo script do PBI-20; ate la, so o resultado do P1 existe.
        boolean temP4 = jdbc.queryForObject("select count(*) from candidatos where codigo = 'CAND-004' "
                + "and estudo_id = cast(? as uuid)", Integer.class, ESTUDO_ACOMPANHAMENTO) > 0;
        List<String> esperados = new ArrayList<>(List.of("CAND-001:Triagem:Aferir pressão arterial:120/80:mmHg"));
        if (temP4) {
            esperados.add("CAND-004:Triagem:Aferir pressão arterial:130/85:mmHg");
        }
        assertThat(jdbc.queryForList("select c.codigo || ':' || vp.nome || ':' || a.nome || ':' || r.valor || ':' || r.unidade "
                + "from resultados_atividade r join visitas_agendadas va on va.id = r.visita_agendada_id "
                + "join participacoes p on p.id = va.participacao_id join candidatos c on c.id = p.candidato_id "
                + "join visitas_planejadas vp on vp.id = va.visita_planejada_id join acoes a on a.id = r.acao_id "
                + "order by c.codigo", String.class)).containsExactlyElementsOf(esperados);

        // Resultado so em visita REALIZADA, so em AVALIACAO_CLINICA, registrado pelo pesquisador demo 1 hora depois da visita
        assertThat(jdbc.queryForObject("select count(*) from resultados_atividade r "
                + "join visitas_agendadas va on va.id = r.visita_agendada_id join acoes a on a.id = r.acao_id "
                + "where va.situacao <> 'REALIZADA' or a.categoria <> 'AVALIACAO_CLINICA'", Integer.class)).isZero();
        assertThat(jdbc.queryForList("select u.email from resultados_atividade r "
                + "join usuarios u on u.id = r.registrado_por_id and u.id = r.alterado_por_id", String.class))
                .containsOnly("demo.pesquisador@clinicalstudy.test");
        assertThat(jdbc.queryForObject("select datediff('MINUTE', va.data_hora_realizada, r.registrado_em) "
                + "from resultados_atividade r join visitas_agendadas va on va.id = r.visita_agendada_id "
                + "where r.id = cast('d6300000-0000-4000-8000-000000002101' as uuid)", Integer.class)).isEqualTo(60);
    }

    @Test
    @DisplayName("T90: duas cargas do script de resultados nao duplicam nada nem desfazem a edicao do usuario")
    void cargaDosResultadosEIdempotente() throws Exception {
        SingleConnectionDataSource banco = novoBanco();
        migrarDemo(banco);
        JdbcTemplate jdbc = new JdbcTemplate(banco);
        Map<String, Integer> antes = contagens(jdbc);
        jdbc.update("update resultados_atividade set valor = '118/76' "
                + "where id = cast('d6300000-0000-4000-8000-000000002101' as uuid)");

        try (Connection conexao = banco.getConnection()) {
            ClassPathResource script = new ClassPathResource("db/demo/R__demo_21_resultados.sql");
            ScriptUtils.executeSqlScript(conexao, script);
            ScriptUtils.executeSqlScript(conexao, script);
        }

        assertThat(contagens(jdbc)).isEqualTo(antes);
        assertThat(antes.get("resultados_atividade")).isPositive();
        assertThat(jdbc.queryForObject("select valor from resultados_atividade "
                + "where id = cast('d6300000-0000-4000-8000-000000002101' as uuid)", String.class)).isEqualTo("118/76");
    }

    @Test
    @DisplayName("T105: P6 entra RETIRADO com Triagem realizada, Retorno 30 cancelado por 'retirada do estudo' e fecha 6 de 6 vagas")
    void demoCarregaParticipanteRetiradoP6() throws Exception {
        SingleConnectionDataSource banco = novoBanco();
        migrarDemo(banco);
        JdbcTemplate jdbc = new JdbcTemplate(banco);

        // 6 participantes no estudo de acompanhamento (limite 6 -> 0 vagas restantes; a retirada nao libera vaga)
        assertThat(jdbc.queryForObject("select count(*) from participacoes where estudo_id = cast(? as uuid)",
                Integer.class, ESTUDO_ACOMPANHAMENTO)).isEqualTo(6);
        assertThat(jdbc.queryForObject("""
                select e.limite_participantes - (select count(*) from participacoes p where p.estudo_id = e.id)
                from estudos e where e.id = cast(? as uuid)
                """, Integer.class, ESTUDO_ACOMPANHAMENTO)).isZero();

        // P6 (CAND-006 "Pessoa Ni (Ficticia)") com avaliacao aprovada, consentimento, inclusao D-15 e situacao RETIRADO
        assertThat(jdbc.queryForObject("""
                select c.codigo || ':' || c.nome_ficticio || ':' || c.situacao || ':' || p.situacao || ':D-'
                       || datediff('DAY', p.data_inclusao, current_date)
                from participacoes p join candidatos c on c.id = p.candidato_id
                where p.id = cast('d6300000-0000-4000-8000-000000002321' as uuid)
                """, String.class)).isEqualTo("CAND-006:Pessoa Ni (Ficticia):INCLUIDO:RETIRADO:D-15");
        assertThat(jdbc.queryForObject("""
                select count(*) from candidatos c
                join avaliacoes_elegibilidade a on a.candidato_id = c.id and a.vigente = true and a.resultado = 'APROVADO'
                join consentimentos co on co.candidato_id = c.id
                where c.id = cast('d6300000-0000-4000-8000-000000002311' as uuid)
                """, Integer.class)).isEqualTo(1);

        // Registro formal da retirada em D-2 pelo coordenador demo
        // T142: o estudo de solicitações também tem uma retirada (CAND-005), por isso a contagem é do estudo de acompanhamento
        assertThat(jdbc.queryForObject("select count(*) from retiradas_participacao r join participacoes p "
                + "on p.id = r.participacao_id where p.estudo_id = cast(? as uuid)", Integer.class,
                ESTUDO_ACOMPANHAMENTO)).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                select r.motivo || ':' || r.solicitante || ':D-' || datediff('DAY', r.data_retirada, current_date)
                       || ':' || u.email
                from retiradas_participacao r join usuarios u on u.id = r.registrado_por_id
                where r.id = cast('d6300000-0000-4000-8000-000000002391' as uuid)
                  and r.participacao_id = cast('d6300000-0000-4000-8000-000000002321' as uuid)
                """, String.class)).isEqualTo("Mudança de cidade:PARTICIPANTE:D-2:demo.coordenador@clinicalstudy.test");

        // Visitas de P6: Triagem REALIZADA (D-15) e Retorno 30 CANCELADA (D+15, "retirada do estudo"); Retorno 60 sem agendamento
        assertThat(jdbc.queryForList("""
                select vp.nome || ':' || va.situacao || ':D'
                       || datediff('DAY', current_date, cast(va.data_hora_agendada as date))
                       || ':' || coalesce(va.motivo, '-')
                from visitas_agendadas va join visitas_planejadas vp on vp.id = va.visita_planejada_id
                where va.participacao_id = cast('d6300000-0000-4000-8000-000000002321' as uuid)
                order by vp.ordem
                """, String.class))
                .containsExactly("Triagem:REALIZADA:D-15:-", "Retorno 30 dias:CANCELADA:D15:retirada do estudo");
        assertThat(jdbc.queryForObject("""
                select count(*) from visitas_agendadas va join visitas_planejadas vp on vp.id = va.visita_planejada_id
                where va.participacao_id = cast('d6300000-0000-4000-8000-000000002321' as uuid)
                  and vp.nome = 'Retorno 60 dias'
                """, Integer.class)).isZero();

        // P1 a P5 continuam ATIVO e o estudo de recrutamento da T63 segue intacto
        assertThat(jdbc.queryForObject("""
                select count(*) from participacoes p join candidatos c on c.id = p.candidato_id
                where p.estudo_id = cast(? as uuid) and c.codigo <= 'CAND-005' and p.situacao = 'ATIVO'
                """, Integer.class, ESTUDO_ACOMPANHAMENTO)).isEqualTo(5);
        assertThat(jdbc.queryForObject("select count(*) from participacoes where estudo_id = cast(? as uuid)",
                Integer.class, ESTUDO_RECRUTAMENTO)).isEqualTo(1);
    }

    @Test
    @DisplayName("T105: duas cargas do script de retiradas nao duplicam dados nem desfazem alteracoes do usuario")
    void cargaDasRetiradasEIdempotente() throws Exception {
        SingleConnectionDataSource banco = novoBanco();
        Flyway flyway = migrarDemo(banco);
        JdbcTemplate jdbc = new JdbcTemplate(banco);
        Map<String, Integer> antes = contagens(jdbc);
        jdbc.update("update visitas_agendadas set observacao = 'observacao alterada na demo' "
                + "where id = cast('d6300000-0000-4000-8000-000000002382' as uuid)");

        try (Connection conexao = banco.getConnection()) {
            ClassPathResource script = new ClassPathResource("db/demo/R__demo_23_retiradas.sql");
            ScriptUtils.executeSqlScript(conexao, script);
            ScriptUtils.executeSqlScript(conexao, script);
        }
        flyway.migrate();

        assertThat(contagens(jdbc)).isEqualTo(antes);
        assertThat(antes.get("participacoes")).isEqualTo(7);
        assertThat(antes.get("retiradas_participacao")).isEqualTo(1);
        assertThat(antes.get("visitas_agendadas")).isEqualTo(10);
        assertThat(jdbc.queryForObject("select observacao from visitas_agendadas "
                + "where id = cast('d6300000-0000-4000-8000-000000002382' as uuid)", String.class))
                .isEqualTo("observacao alterada na demo");
    }

    @Test
    @DisplayName("T111/T105: a carga demo liga participante@ ao P1 e demo.participante@ ao P6 (retirado), um para um, e repetir a carga nao muda nada")
    void demoVinculaAsContasDoParticipanteEEhIdempotente() throws Exception {
        SingleConnectionDataSource banco = novoBanco();
        migrarDemo(banco);
        JdbcTemplate jdbc = new JdbcTemplate(banco);

        assertThat(jdbc.queryForObject("select c.codigo from candidatos c join usuarios u on u.id = c.usuario_id "
                + "where u.email = 'participante@clinicalstudy.test'", String.class)).isEqualTo("CAND-001");
        assertThat(jdbc.queryForObject("select c.codigo from candidatos c join usuarios u on u.id = c.usuario_id "
                + "where u.email = 'demo.participante@clinicalstudy.test'", String.class)).isEqualTo("CAND-006");
        // T128: o estudo da Sprint 4 tem uma conta propria; o total nao entra na contagem da Sprint 3
        assertThat(jdbc.queryForObject("select count(usuario_id) from candidatos", Integer.class))
                .as("um vinculo por conta (o indice uk_candidatos_usuario vale na carga do perfil demo)")
                .isEqualTo(jdbc.queryForObject("select count(distinct usuario_id) from candidatos", Integer.class));
        assertThat(vinculosDaSprint3(jdbc)).isEqualTo(2);

        Map<String, Integer> antes = contagens(jdbc);
        try (Connection conexao = banco.getConnection()) {
            ClassPathResource script = new ClassPathResource("db/demo/R__demo_24_conta_participante.sql");
            ScriptUtils.executeSqlScript(conexao, script);
            ScriptUtils.executeSqlScript(conexao, script);
        }

        assertThat(contagens(jdbc)).isEqualTo(antes);
        assertThat(vinculosDaSprint3(jdbc)).isEqualTo(2);
    }

    @Test
    @DisplayName("T157: as cargas da Release 2 formam um cenário coerente e podem ser reaplicadas sem duplicar dados")
    void demoRelease2ConsolidadaEhIdempotente() throws Exception {
        SingleConnectionDataSource banco = novoBanco();
        migrarDemo(banco);
        JdbcTemplate jdbc = new JdbcTemplate(banco);

        assertThat(jdbc.queryForList("select distinct status from estudos", String.class))
                .contains("PLANEJAMENTO", "RECRUTAMENTO", "EXECUCAO", "ENCERRADO");
        assertThat(jdbc.queryForList("select distinct va.situacao from visitas_agendadas va "
                + "join participacoes p on p.id = va.participacao_id "
                + "where p.estudo_id in (cast('" + ESTUDO_ACOMPANHAMENTO + "' as uuid), "
                + "cast('" + BancoDemo.ESTUDO_SOLICITACOES + "' as uuid))", String.class))
                .contains("AGENDADA", "REALIZADA", "AUSENTE", "CANCELADA");
        assertThat(jdbc.queryForObject("select count(*) from visitas_agendadas va "
                + "join resultados_atividade r on r.visita_agendada_id = va.id "
                + "where va.situacao = 'REALIZADA'", Integer.class)).isPositive();
        assertThat(jdbc.queryForObject("select count(*) from visitas_agendadas "
                + "where id = cast('d7300000-0000-4000-8000-000000002682' as uuid) "
                + "and presenca_confirmada_em is not null", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForList("select s.tipo || ':' || s.situacao from solicitacoes_participante s "
                + "join participacoes p on p.id = s.participacao_id join candidatos c on c.id = p.candidato_id "
                + "join usuarios u on u.id = c.usuario_id "
                + "where u.email = 'demo.solicitante@clinicalstudy.test'", String.class))
                .containsExactly("REAGENDAMENTO:PENDENTE");
        assertThat(jdbc.queryForList("select distinct tipo || ':' || situacao from solicitacoes_participante",
                String.class)).contains("REAGENDAMENTO:PENDENTE", "RETIRADA:PENDENTE", "RETIRADA:ATENDIDA");
        assertThat(jdbc.queryForObject("select count(*) from visitas_agendadas va "
                + "join participacoes p on p.id = va.participacao_id "
                + "where p.situacao = 'RETIRADO' and va.situacao = 'AGENDADA' "
                + "and va.data_hora_agendada > current_timestamp", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from candidatos where estudo_id in "
                + "(cast('" + ESTUDO_ACOMPANHAMENTO + "' as uuid), "
                + "cast('" + BancoDemo.ESTUDO_SOLICITACOES + "' as uuid))", Integer.class)).isPositive();

        Map<String, Integer> antes = BancoDemo.contagens(jdbc, null);
        try (Connection conexao = banco.getConnection()) {
            executarCargasDemo(conexao);
            assertThat(BancoDemo.contagens(jdbc, null)).isEqualTo(antes);
            executarCargasDemo(conexao);
        }
        assertThat(BancoDemo.contagens(jdbc, null)).isEqualTo(antes);
    }

    private static void executarCargasDemo(Connection conexao) throws Exception {
        for (String script : SCRIPTS_DEMO) {
            ScriptUtils.executeSqlScript(conexao, new ClassPathResource("db/demo/" + script));
        }
    }

    private static Integer vinculosDaSprint3(JdbcTemplate jdbc) {
        return jdbc.queryForObject("select count(usuario_id) from candidatos where estudo_id in (cast(? as uuid), "
                + "cast(? as uuid), cast(? as uuid), cast(? as uuid), cast(? as uuid))", Integer.class, BancoDemo.ESTUDOS_DA_SPRINT3.toArray());
    }

    private static Flyway migrarDemo(SingleConnectionDataSource banco) throws Exception {
        Properties perfil = PropertiesLoaderUtils.loadProperties(new ClassPathResource("application-demo.properties"));
        Flyway flyway = Flyway.configure().dataSource(banco)
                .locations(perfil.getProperty("spring.flyway.locations").split(",")).load();
        flyway.migrate();
        return flyway;
    }

    private SingleConnectionDataSource novoBanco() {
        // Conserva a sessao fisica usada para criar/avaliar os CHECKs do H2;
        // os closes logicos do Flyway e do JdbcTemplate nao a encerram antes do fim do teste.
        SingleConnectionDataSource banco = new SingleConnectionDataSource("jdbc:h2:mem:demo_" + UUID.randomUUID()
                + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE", "sa", "", true);
        bancos.add(banco);
        return banco;
    }

    private static Map<String, Integer> contagens(JdbcTemplate jdbc) {
        // T128: escopo dos estudos da Sprint 3; o estudo de solicitacoes (Sprint 4) nao entra nestes numeros
        return BancoDemo.contagens(jdbc, BancoDemo.ESTUDOS_DA_SPRINT3);
    }
}
