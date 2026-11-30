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
