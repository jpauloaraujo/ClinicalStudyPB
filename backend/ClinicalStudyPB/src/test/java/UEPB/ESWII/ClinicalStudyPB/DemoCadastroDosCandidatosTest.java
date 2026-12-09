package UEPB.ESWII.ClinicalStudyPB;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import UEPB.ESWII.ClinicalStudyPB.support.BancoDemo;

/**
 * T151 RQ-03 (RF22): os candidatos de demonstração são carregados depois das migrations e ficariam sem data de cadastro;
 * o fim de {@code R__demo_28_pedidos_retirada.sql} preenche a data, um dia antes da avaliação de cada um, sem tocar nos
 * outros candidatos e sem mudar nada quando a carga roda de novo.
 */
class DemoCadastroDosCandidatosTest {

    private static final String SCRIPT = "db/demo/R__demo_28_pedidos_retirada.sql";
    private static final String DO_DEMO = "(cast(id as varchar(36)) like 'd6300000-%' "
            + "or cast(id as varchar(36)) like 'd7300000-%')";

    private BancoDemo banco;

    @AfterEach
    void fechar() {
        if (banco != null) {
            banco.close();
        }
    }

    private JdbcTemplate demo() throws Exception {
        banco = BancoDemo.migrado();
        return banco.jdbc();
    }

    @Test
    @DisplayName("T151 RQ-03: todo candidato de demonstração tem data de cadastro, anterior à avaliação dele")
    void todosTemDataAnteriorAAvaliacao() throws Exception {
        JdbcTemplate jdbc = demo();

        assertThat(jdbc.queryForObject("select count(*) from candidatos where " + DO_DEMO, Integer.class))
                .isGreaterThanOrEqualTo(10);
        assertThat(jdbc.queryForObject("select count(*) from candidatos where criado_em is null and " + DO_DEMO,
                Integer.class)).isZero();
        assertThat(jdbc.queryForObject("""
                select count(*) from candidatos c
                where c.criado_em >= (select min(a.data_avaliacao) from avaliacoes_elegibilidade a
                                      where a.candidato_id = c.id)
                """, Integer.class)).isZero();
    }

    @Test
    @DisplayName("T151 RQ-03: o estudo de solicitações tem os cinco candidatos datados, em dias diferentes de hoje")
    void candidatosDoEstudoDeSolicitacoes() throws Exception {
        JdbcTemplate jdbc = demo();

        List<Integer> dias = jdbc.queryForList("select datediff('DAY', cast(criado_em as date), current_date) "
                + "from candidatos where estudo_id = cast(? as uuid) order by codigo", Integer.class,
                BancoDemo.ESTUDO_SOLICITACOES);

        assertThat(dias).hasSize(5).allSatisfy(d -> assertThat(d).isGreaterThan(0));
    }

    @Test
    @DisplayName("T151 RQ-03: rodar a carga de novo não muda nenhuma data de cadastro")
    void repetirACargaNaoMudaNada() throws Exception {
        JdbcTemplate jdbc = demo();
        List<String> antes = jdbc.queryForList("select cast(id as varchar(36)) || '|' || cast(criado_em as varchar(40)) "
                + "from candidatos order by id", String.class);

        banco.executar(SCRIPT, 2);

        assertThat(jdbc.queryForList("select cast(id as varchar(36)) || '|' || cast(criado_em as varchar(40)) "
                + "from candidatos order by id", String.class)).isEqualTo(antes);
    }
}
