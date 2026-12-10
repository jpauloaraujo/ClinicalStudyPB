package UEPB.ESWII.ClinicalStudyPB;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import UEPB.ESWII.ClinicalStudyPB.support.CenarioVisitaAgendada;

/**
 * T38: a migração é segura em um banco já populado. Aplica só as migrations da Sprint 1 (V1 a V3, que
 * incluem o seed de usuários e estudos) e então as da Sprint 2, conferindo que nada foi perdido.
 */
class MigracaoSeguraTest {

    private static final String URL = "jdbc:h2:mem:migracao_segura;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;"
            + "DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1";

    private static Flyway flyway(String alvo) {
        return Flyway.configure().dataSource(URL, "sa", "").locations("classpath:db/migration")
                .target(alvo).load();
    }

    private static long contar(Connection conexao, String tabela) throws SQLException {
        try (Statement st = conexao.createStatement(); ResultSet rs = st.executeQuery("select count(*) from " + tabela)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private static boolean tabelaExiste(Connection conexao, String tabela) throws SQLException {
        try (ResultSet rs = conexao.getMetaData().getTables(null, null, tabela, null)) {
            return rs.next();
        }
    }

    @Test
    @DisplayName("As migrations da Sprint 2 (V4 e V5) preservam os dados da Sprint 1 e criam as tabelas novas")
    void migracaoSobreBancoPopulado() throws Exception {
        // A conexão é aberta antes do Flyway para o banco em memória não ser descartado entre as etapas
        try (Connection conexao = DriverManager.getConnection(URL, "sa", "")) {
            flyway("3").migrate();
            assertThat(tabelaExiste(conexao, "candidatos")).isFalse();
            long usuariosAntes = contar(conexao, "usuarios");
            long estudosAntes = contar(conexao, "estudos");
            assertThat(usuariosAntes).isGreaterThanOrEqualTo(4);
            assertThat(estudosAntes).isGreaterThanOrEqualTo(2);

            var resultado = flyway("latest").migrate();

            assertThat(resultado.success).isTrue();
            assertThat(contar(conexao, "usuarios")).isEqualTo(usuariosAntes);
            assertThat(contar(conexao, "estudos")).isEqualTo(estudosAntes);
            List<String> novas = List.of("criterios", "visitas_planejadas", "acoes", "candidatos",
                    "avaliacoes_elegibilidade", "respostas_avaliacao", "consentimentos", "participacoes",
                    "historico_status_estudo");
            for (String tabela : novas) {
                assertThat(tabelaExiste(conexao, tabela)).as("tabela %s", tabela).isTrue();
            }
            assertThat(contar(conexao, "candidatos")).isZero();
        }
    }

    @Test
    @DisplayName("Em um banco vazio todas as migrations são aplicadas em sequência")
    void migracaoEmBancoVazio() throws Exception {
        String urlVazia = URL.replace("migracao_segura", "migracao_vazia");
        // A conexão é aberta antes do Flyway para o banco em memória não ser descartado antes da conferência
        try (Connection conexao = DriverManager.getConnection(urlVazia, "sa", "")) {
            var resultado = Flyway.configure().dataSource(urlVazia, "sa", "").locations("classpath:db/migration")
                    .load().migrate();

            assertThat(resultado.success).isTrue();
            assertThat(resultado.migrationsExecuted).isGreaterThanOrEqualTo(5);
            assertThat(tabelaExiste(conexao, "solicitacoes_participante")).isTrue();
        }
    }

    @Test
    @DisplayName("T122 RQ-01/02/07 (CT-15): sobre o banco da Sprint 3, a V7_26_1 preserva os dados e cria o que falta")
    void migracaoT122PreservaBancoDaSprint3() throws Exception {
        String urlPopulada = URL.replace("migracao_segura", "migracao_t122_populada");
        SingleConnectionDataSource dataSource = new SingleConnectionDataSource(urlPopulada, "sa", "", true);
        try {
            Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
                    .target("6.24.1").load().migrate();

            JdbcTemplate jdbc = new JdbcTemplate(dataSource);
            var ids = CenarioVisitaAgendada.criar(jdbc);
            UUID visitaAgendada = CenarioVisitaAgendada.inserirVisitaAgendada(jdbc, ids, ids.visita(),
                    "AGENDADA", null, null);
            List<String> tabelas = List.of("usuarios", "estudos", "candidatos", "participacoes",
                    "visitas_planejadas", "visitas_agendadas", "retiradas_participacao");
            Map<String, Long> antes = new LinkedHashMap<>();
            try (Connection conexao = dataSource.getConnection()) {
                assertThat(tabelaExiste(conexao, "solicitacoes_participante")).isFalse();
                for (String tabela : tabelas) {
                    antes.put(tabela, contar(conexao, tabela));
                }
            }
            assertThat(antes.get("visitas_agendadas")).isEqualTo(1);

            var resultado = Flyway.configure().dataSource(dataSource)
                    .locations("classpath:db/migration").target("latest").load().migrate();

            assertThat(resultado.success).isTrue();
            try (Connection conexao = dataSource.getConnection()) {
                for (String tabela : tabelas) {
                    assertThat(contar(conexao, tabela)).as("contagem de %s", tabela).isEqualTo(antes.get(tabela));
                }
                assertThat(contar(conexao, "solicitacoes_participante")).isZero();
                // DatabaseMetaData é portável; information_schema.indexes só existe no H2 (D-T111-06)
                List<String> indices = new ArrayList<>();
                try (ResultSet rs = conexao.getMetaData()
                        .getIndexInfo(null, null, "solicitacoes_participante", false, false)) {
                    while (rs.next()) {
                        indices.add(rs.getString("INDEX_NAME"));
                    }
                }
                assertThat(indices).contains("idx_solicitacoes_participacao", "idx_solicitacoes_visita",
                        "idx_solicitacoes_situacao_tipo");
            }
            Map<String, Object> visita = jdbc.queryForMap(
                    "SELECT situacao, presenca_confirmada_em FROM visitas_agendadas WHERE id = CAST(? AS UUID)",
                    visitaAgendada.toString());
            assertThat(visita.get("situacao")).isEqualTo("AGENDADA");
            assertThat(visita.get("presenca_confirmada_em")).isNull();
        } finally {
            dataSource.destroy();
        }
    }

    @Test
    @DisplayName("T151 RQ-01 (CT-M1): sobre o banco da T122, a V7_30_1 preenche criado_em com a menor data conhecida")
    void migracaoT151PreencheADataDeCadastro() throws Exception {
        String urlPopulada = URL.replace("migracao_segura", "migracao_t151_populada");
        SingleConnectionDataSource dataSource = new SingleConnectionDataSource(urlPopulada, "sa", "", true);
        try {
            Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
                    .target("7.26.1").load().migrate();
            JdbcTemplate jdbc = new JdbcTemplate(dataSource);
            var ids = CenarioVisitaAgendada.criar(jdbc);
            String estudo = jdbc.queryForObject("SELECT estudo_id FROM participacoes WHERE id = CAST(? AS UUID)",
                    String.class, ids.participacao().toString());
            String usuario = ids.usuario().toString();

            // A: avaliação D-9 10:00, consentimento D-5 e inclusão hoje -> a avaliação é a menor
            String a = candidato(jdbc, estudo, "T151-A");
            avaliar(jdbc, a, usuario, "CAST(CURRENT_DATE AS TIMESTAMP) - INTERVAL '9' DAY + INTERVAL '10' HOUR");
            consentir(jdbc, a, usuario, "CURRENT_DATE - INTERVAL '5' DAY");
            incluir(jdbc, a, estudo, usuario, "CURRENT_DATE");
            // B: nenhuma data conhecida -> continua nulo
            String b = candidato(jdbc, estudo, "T151-B");
            // C: só consentimento (D-3)
            String c = candidato(jdbc, estudo, "T151-C");
            consentir(jdbc, c, usuario, "CURRENT_DATE - INTERVAL '3' DAY");
            // D: só inclusão (hoje, vira meia-noite)
            String d = candidato(jdbc, estudo, "T151-D");
            incluir(jdbc, d, estudo, usuario, "CURRENT_DATE");
            // E: consentimento D-4 anterior à avaliação D-2 -> o consentimento é a menor
            String e = candidato(jdbc, estudo, "T151-E");
            avaliar(jdbc, e, usuario, "CURRENT_DATE - INTERVAL '2' DAY");
            consentir(jdbc, e, usuario, "CURRENT_DATE - INTERVAL '4' DAY");
            long antes = contar(dataSource.getConnection(), "candidatos");

            var resultado = Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
                    .target("latest").load().migrate();

            assertThat(resultado.success).isTrue();
            assertThat(contar(dataSource.getConnection(), "candidatos")).isEqualTo(antes);
            assertThat(diasAteHoje(jdbc, a)).isEqualTo(-9);
            assertThat(jdbc.queryForObject("SELECT criado_em FROM candidatos WHERE id = CAST(? AS UUID)",
                    java.sql.Timestamp.class, a).toLocalDateTime().getHour()).isEqualTo(10);
            assertThat(jdbc.queryForObject("SELECT criado_em FROM candidatos WHERE id = CAST(? AS UUID)",
                    java.sql.Timestamp.class, b)).isNull();
            assertThat(diasAteHoje(jdbc, c)).isEqualTo(-3);
            assertThat(diasAteHoje(jdbc, d)).isZero();
            assertThat(diasAteHoje(jdbc, e)).isEqualTo(-4);
            // o candidato do cenário (só inclusão hoje) também ganhou a data; nada foi apagado
            assertThat(jdbc.queryForObject("SELECT count(*) FROM candidatos WHERE criado_em IS NULL", Long.class))
                    .isGreaterThanOrEqualTo(1);
        } finally {
            dataSource.destroy();
        }
    }

    private static String candidato(JdbcTemplate jdbc, String estudo, String codigo) {
        String id = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO candidatos (id, estudo_id, codigo, nome_ficticio, data_nascimento, situacao) "
                + "VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, ?, DATE '1990-01-01', 'CADASTRADO')", id, estudo,
                codigo + "-" + id.substring(0, 6), "Candidato " + codigo + " (Ficticio)");
        return id;
    }

    private static void avaliar(JdbcTemplate jdbc, String candidato, String usuario, String quando) {
        jdbc.update("INSERT INTO avaliacoes_elegibilidade (id, candidato_id, data_avaliacao, avaliador_id, resultado, "
                + "pontuacao, vigente) VALUES (CAST(? AS UUID), CAST(? AS UUID), CAST(" + quando + " AS TIMESTAMP), "
                + "CAST(? AS UUID), 'APROVADO', 1, TRUE)", UUID.randomUUID().toString(), candidato, usuario);
    }

    private static void consentir(JdbcTemplate jdbc, String candidato, String usuario, String quando) {
        jdbc.update("INSERT INTO consentimentos (id, candidato_id, data_hora, responsavel_id, versao_termo) "
                + "VALUES (CAST(? AS UUID), CAST(? AS UUID), CAST(" + quando + " AS TIMESTAMP), CAST(? AS UUID), 'v1')",
                UUID.randomUUID().toString(), candidato, usuario);
    }

    private static void incluir(JdbcTemplate jdbc, String candidato, String estudo, String usuario, String data) {
        jdbc.update("INSERT INTO participacoes (id, candidato_id, estudo_id, data_inclusao, incluido_por_id) "
                + "VALUES (CAST(? AS UUID), CAST(? AS UUID), CAST(? AS UUID), " + data + ", CAST(? AS UUID))",
                UUID.randomUUID().toString(), candidato, estudo, usuario);
    }

    /** Dias entre hoje e a data de cadastro (negativo = no passado). */
    private static long diasAteHoje(JdbcTemplate jdbc, String candidato) {
        java.time.LocalDate data = jdbc.queryForObject("SELECT criado_em FROM candidatos WHERE id = CAST(? AS UUID)",
                java.sql.Timestamp.class, candidato).toLocalDateTime().toLocalDate();
        return java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.now(), data);
    }

    @Test
    @DisplayName("T101 - Em banco já populado pela Sprint 2, participantes existentes recebem situacao = ATIVO")
    void migracaoT101DeixaParticipantesExistentesAtivos() throws Exception {
        String urlPopulada = URL.replace("migracao_segura", "migracao_t101_populada");
        // SingleConnectionDataSource conserva a sessão física usada para criar/avaliar os CHECKs do H2
        SingleConnectionDataSource dataSource = new SingleConnectionDataSource(urlPopulada, "sa", "", true);
        try {
            Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
                    .target("5").load().migrate();

            // Insere um participante como na Sprint 2 (antes de existir a coluna situacao)
            try (Connection conexao = dataSource.getConnection(); Statement st = conexao.createStatement()) {
                st.execute("""
                        INSERT INTO candidatos (id, estudo_id, codigo, nome_ficticio, data_nascimento, situacao)
                        VALUES (CAST('bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbb01' AS UUID),
                                CAST('aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa' AS UUID),
                                'CAND-S2', 'Participante Sprint 2 (Ficticio)', DATE '1990-01-01', 'INCLUIDO')
                        """);
                st.execute("""
                        INSERT INTO participacoes (id, candidato_id, estudo_id, data_inclusao, incluido_por_id)
                        VALUES (CAST('bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbb02' AS UUID),
                                CAST('bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbb01' AS UUID),
                                CAST('aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa' AS UUID),
                                CURRENT_DATE,
                                CAST('22222222-2222-4222-8222-222222222222' AS UUID))
                        """);
            }

            var resultado = Flyway.configure().dataSource(dataSource)
                    .locations("classpath:db/migration").target("latest").load().migrate();

            assertThat(resultado.success).isTrue();
            try (Connection conexao = dataSource.getConnection()) {
                assertThat(tabelaExiste(conexao, "retiradas_participacao")).isTrue();
                assertThat(contar(conexao, "participacoes")).isEqualTo(1);
                try (Statement st = conexao.createStatement();
                     ResultSet rs = st.executeQuery(
                             "SELECT situacao FROM participacoes WHERE id = CAST('bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbb02' AS UUID)")) {
                    assertThat(rs.next()).isTrue();
                    assertThat(rs.getString(1)).isEqualTo("ATIVO");
                }
            }
        } finally {
            dataSource.destroy();
        }
    }
}
