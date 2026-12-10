package UEPB.ESWII.ClinicalStudyPB;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import UEPB.ESWII.ClinicalStudyPB.controller.dto.PainelEstudoResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.PainelEstudoResponse.CandidatosDoPainel;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.PainelEstudoResponse.ParticipantesDoPainel;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.PainelEstudoResponse.PedidosDoPainel;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.PainelEstudoResponse.VisitasDoPainel;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.ResumoDoEstudoResponse;
import UEPB.ESWII.ClinicalStudyPB.service.PainelService;
import UEPB.ESWII.ClinicalStudyPB.support.BancoDemo;
import UEPB.ESWII.ClinicalStudyPB.support.TokenDeTeste;

/**
 * T144 RQ-08: o painel calculado sobre os dados de demonstração (perfil {@code demo}, scripts {@code R__demo_26} e
 * {@code R__demo_28}) dá exatamente os números da seção 7 de {@code docs/sprint4/indicadores-do-painel.md}.
 *
 * <p>Usa um banco H2 próprio, migrado com {@code db/migration} e {@code db/demo}, para não misturar a carga de
 * demonstração com o banco dos outros testes (inclusive no job do PostgreSQL, que só troca o banco padrão). O "agora"
 * é o dia da carga ({@code CURRENT_DATE} do banco) às 08:00, porque os scripts datam as visitas relativas a ele.</p>
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:painel_demo;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.flyway.locations=classpath:db/migration,classpath:db/demo"})
@AutoConfigureMockMvc
class PainelDemoTest {

    private static final int REPETICOES = 10;

    private static final UUID ESTUDO = UUID.fromString(BancoDemo.ESTUDO_SOLICITACOES);

    @Autowired
    private PainelService service;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private MockMvc mvc;

    private LocalDateTime diaDaCargaAsOito() {
        LocalDate diaDaCarga = jdbc.queryForObject("SELECT CURRENT_DATE", LocalDate.class);
        return LocalDateTime.of(diaDaCarga, LocalTime.of(8, 0));
    }

    @Test
    @DisplayName("T144 RQ-08: painel do estudo \"Demo - Solicitações do participante\" igual ao documento de indicadores")
    void painelDoEstudoDeDemonstracao() {
        PainelEstudoResponse painel = service.doEstudo(ESTUDO, diaDaCargaAsOito());

        assertThat(painel.titulo()).isEqualTo("Demo - Solicitações do participante");
        assertThat(painel.candidatos()).isEqualTo(new CandidatosDoPainel(5, 0, 0, 0, 0, 0, 5));
        assertThat(painel.participantes()).isEqualTo(new ParticipantesDoPainel(4, 1, 8, 3));
        assertThat(painel.visitas()).isEqualTo(new VisitasDoPainel(1, 5, 1, 5, 0, 1, 1));
        assertThat(painel.pedidos()).isEqualTo(new PedidosDoPainel(3, 1));
    }

    @Test
    @DisplayName("T144 RQ-08: linha do estudo de demonstração na visão geral (incluídos 5, limite 8, 1 atrasada, 4 pedidos)")
    void visaoGeralComOsDadosDeDemonstracao() {
        assertThat(service.resumoDosEstudos(diaDaCargaAsOito()))
                .filteredOn(linha -> linha.estudoId().equals(ESTUDO))
                .singleElement()
                .extracting(ResumoDoEstudoResponse::incluidos, ResumoDoEstudoResponse::limite,
                        ResumoDoEstudoResponse::visitasAtrasadas, ResumoDoEstudoResponse::pedidosPendentes)
                .containsExactly(5L, 8, 1L, 4L);
    }

    /**
     * T145 RQ-05: tempo das duas operações sobre a carga do perfil {@code demo}, pela pilha HTTP inteira (segurança,
     * controller, serviço e banco), em {@value #REPETICOES} repetições depois de um aquecimento. A mediana e o máximo
     * saem no log com o prefixo {@code [T145 tempo]}; o limite de 2 s só pega uma regressão grosseira (N+1).
     */
    @Test
    @DisplayName("T145 RQ-05: painel e visão geral respondem rápido com os dados de demonstração (mediana e máximo no log)")
    void tempoDasOperacoesComOsDadosDeDemonstracao() throws Exception {
        String token = TokenDeTeste.bearer(mvc, TokenDeTeste.COORDENADOR);

        for (String url : List.of("/api/estudos/" + ESTUDO + "/painel", "/api/paineis/estudos")) {
            for (int i = 0; i < 3; i++) {
                mvc.perform(get(url).header("Authorization", token)).andExpect(status().isOk());
            }
            List<Double> tempos = new ArrayList<>();
            for (int i = 0; i < REPETICOES; i++) {
                long inicio = System.nanoTime();
                mvc.perform(get(url).header("Authorization", token)).andExpect(status().isOk());
                tempos.add((System.nanoTime() - inicio) / 1_000_000.0);
            }
            Collections.sort(tempos);
            double mediana = (tempos.get(REPETICOES / 2 - 1) + tempos.get(REPETICOES / 2)) / 2;
            double maximo = tempos.get(REPETICOES - 1);
            System.out.printf("[T145 tempo] GET %s: mediana %.1f ms, máximo %.1f ms (%d repetições)%n", url, mediana,
                    maximo, REPETICOES);

            assertThat(maximo).as("tempo máximo de " + url).isLessThan(2000);
        }
    }
}
