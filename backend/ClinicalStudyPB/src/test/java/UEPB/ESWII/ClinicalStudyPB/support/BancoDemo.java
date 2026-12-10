package UEPB.ESWII.ClinicalStudyPB.support;

import java.sql.Connection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.stream.Collectors;

import org.flywaydb.core.Flyway;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

/**
 * T128: banco H2 em memória com as migrations reais e a carga do perfil {@code demo}, para os testes dos scripts
 * {@code db/demo}. Reúne o que {@code DemoDataIntegrationTest} repete (criar o banco, migrar, executar um script,
 * contar) e o <b>escopo por estudo</b> das contagens: os números da Sprint 3 não mudam quando a Sprint 4 acrescenta
 * estudos. Um estudo novo da Sprint 4 não entra em {@link #ESTUDOS_DA_SPRINT3}; só uma nova constante de escopo.
 */
public final class BancoDemo implements AutoCloseable {

    public static final String ESTUDO_PLANEJAMENTO = "d6300000-0000-4000-8000-000000000101";
    public static final String ESTUDO_RECRUTAMENTO = "d6300000-0000-4000-8000-000000000102";
    public static final String ESTUDO_ACOMPANHAMENTO = "d6300000-0000-4000-8000-000000001901";
    /** Estudos do seed da migration V2 (Sprint 1), presentes em qualquer banco. */
    public static final List<String> ESTUDOS_DO_SEED = List.of("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa",
            "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
    /** Tudo o que existia antes da Sprint 4: os estudos do seed e os três da carga demo das Sprints 1 a 3. */
    public static final List<String> ESTUDOS_DA_SPRINT3 = List.of(ESTUDOS_DO_SEED.get(0), ESTUDOS_DO_SEED.get(1),
            ESTUDO_PLANEJAMENTO, ESTUDO_RECRUTAMENTO, ESTUDO_ACOMPANHAMENTO);

    /** Estudo "Demo - Solicitações do participante" (T128; a T142 acrescenta participantes nele). */
    public static final String ESTUDO_SOLICITACOES = "d7300000-0000-4000-8000-000000002601";
    public static final String CONTA_SOLICITANTE = "demo.solicitante@clinicalstudy.test";

    public static final String[] TABELAS = {"usuarios", "estudos", "criterios", "visitas_planejadas", "acoes",
            "candidatos", "avaliacoes_elegibilidade", "respostas_avaliacao", "consentimentos", "participacoes",
            "retiradas_participacao", "historico_status_estudo", "visitas_agendadas", "resultados_atividade",
            "solicitacoes_participante"};

    private final SingleConnectionDataSource dataSource;
    private final JdbcTemplate jdbc;

    private BancoDemo(SingleConnectionDataSource dataSource) {
        this.dataSource = dataSource;
        this.jdbc = new JdbcTemplate(dataSource);
    }

    /** Banco novo, já migrado com o perfil demo. */
    public static BancoDemo migrado() throws Exception {
        // Conserva a sessão física: os closes lógicos do Flyway e do JdbcTemplate não a encerram.
        SingleConnectionDataSource banco = new SingleConnectionDataSource("jdbc:h2:mem:demo_" + UUID.randomUUID()
                + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE", "sa", "", true);
        Properties perfil = PropertiesLoaderUtils.loadProperties(new ClassPathResource("application-demo.properties"));
        Flyway.configure().dataSource(banco)
                .locations(perfil.getProperty("spring.flyway.locations").split(",")).load().migrate();
        return new BancoDemo(banco);
    }

    public JdbcTemplate jdbc() {
        return jdbc;
    }

    /** Executa o script do classpath (por exemplo {@code db/demo/R__demo_26_solicitacoes.sql}) {@code vezes} vezes. */
    public void executar(String script, int vezes) throws Exception {
        try (Connection conexao = dataSource.getConnection()) {
            ClassPathResource recurso = new ClassPathResource(script);
            for (int i = 0; i < vezes; i++) {
                ScriptUtils.executeSqlScript(conexao, recurso);
            }
        }
    }

    /** Contagem das tabelas inteiras. */
    public Map<String, Integer> contagens() {
        return contagens(null);
    }

    /** Contagem restrita aos estudos informados ({@code null} = banco inteiro). Contas de outras sprints ficam de fora. */
    public Map<String, Integer> contagens(List<String> estudos) {
        return contagens(jdbc, estudos);
    }

    /** Mesma contagem sobre um {@code JdbcTemplate} qualquer (testes que ainda montam o próprio banco). */
    public static Map<String, Integer> contagens(JdbcTemplate jdbc, List<String> estudos) {
        Map<String, Integer> contagens = new LinkedHashMap<>();
        for (String tabela : TABELAS) {
            contagens.put(tabela, jdbc.queryForObject(
                    "select count(*) from " + tabela + escopo(tabela, estudos), Integer.class));
        }
        return contagens;
    }

    private static String escopo(String tabela, List<String> estudos) {
        if (estudos == null) {
            return "";
        }
        String lista = estudos.stream().map(id -> "cast('" + id + "' as uuid)").collect(Collectors.joining(", "));
        String candidatos = "(select id from candidatos where estudo_id in (" + lista + "))";
        String participacoes = "(select id from participacoes where estudo_id in (" + lista + "))";
        return " where " + switch (tabela) {
            // as contas da Sprint 4 (e só elas) ficam de fora do escopo da Sprint 3
            case "usuarios" -> "email <> '" + CONTA_SOLICITANTE + "'";
            case "estudos" -> "id in (" + lista + ")";
            case "acoes" -> "visita_id in (select id from visitas_planejadas where estudo_id in (" + lista + "))";
            case "avaliacoes_elegibilidade", "consentimentos" -> "candidato_id in " + candidatos;
            case "respostas_avaliacao" -> "avaliacao_id in (select id from avaliacoes_elegibilidade "
                    + "where candidato_id in " + candidatos + ")";
            case "retiradas_participacao", "solicitacoes_participante" -> "participacao_id in " + participacoes;
            case "visitas_agendadas" -> "participacao_id in " + participacoes;
            case "resultados_atividade" -> "visita_agendada_id in (select id from visitas_agendadas "
                    + "where participacao_id in " + participacoes + ")";
            default -> "estudo_id in (" + lista + ")";
        };
    }

    @Override
    public void close() {
        dataSource.destroy();
    }
}
