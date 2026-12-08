package UEPB.ESWII.ClinicalStudyPB;

import static UEPB.ESWII.ClinicalStudyPB.support.CenarioRecrutamento.enviar;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import UEPB.ESWII.ClinicalStudyPB.controller.dto.PainelEstudoResponse.VisitasDoPainel;
import UEPB.ESWII.ClinicalStudyPB.service.PainelService;
import UEPB.ESWII.ClinicalStudyPB.support.TokenDeTeste;

/**
 * T146 (RQ-T146-07/08): filtro {@code atrasada} da agenda do estudo, com as mesmas definições do painel (RF21): só
 * visitas {@code AGENDADA} de participantes ativos, antes de agora ({@code true}) ou a partir de agora
 * ({@code false}). O total da lista bate com os cartões "Atrasadas" e "Pendentes" do painel.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AgendaAtrasadaEndpointTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private Clock clock;
    @Autowired
    private PainelService painelService;

    private String coordenador;
    private UUID coordenadorId;
    private UUID estudo;
    private String atrasadaDoAtivo;
    private String futuraDoAtivo;
    private String futuraConfirmada;
    private String realizadaDoAtivo;
    private String atrasadaDoRetirado;

    @BeforeEach
    void preparar() throws Exception {
        coordenador = TokenDeTeste.bearer(mvc, TokenDeTeste.COORDENADOR);
        coordenadorId = jdbc.queryForObject("SELECT id FROM usuarios WHERE email = ?", UUID.class,
                TokenDeTeste.COORDENADOR);
        estudo = UUID.randomUUID();
        jdbc.update("INSERT INTO estudos (id, titulo, objetivo, responsavel_id, data_inicio, data_fim, "
                + "limite_participantes, status) SELECT CAST(? AS UUID), ?, 'Testar a agenda.', id, DATE '2026-01-01', "
                + "DATE '2030-12-31', 10, 'EXECUCAO' FROM usuarios WHERE email = ?", estudo.toString(),
                "Agenda T146 " + estudo, TokenDeTeste.PESQUISADOR);
        LocalDateTime agora = LocalDateTime.now(clock);
        UUID ativo = participacao("ATIVO");
        UUID retirado = participacao("RETIRADO");
        atrasadaDoAtivo = agendada(ativo, prevista(0), agora.minusDays(2), "AGENDADA", false);
        futuraDoAtivo = agendada(ativo, prevista(10), agora.plusDays(2), "AGENDADA", false);
        futuraConfirmada = agendada(ativo, prevista(20), agora.plusDays(30), "AGENDADA", true);
        realizadaDoAtivo = agendada(ativo, prevista(30), agora.minusDays(5), "REALIZADA", false);
        atrasadaDoRetirado = agendada(retirado, prevista(0), agora.minusDays(1), "AGENDADA", false);
    }

    private UUID prevista(int dia) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO visitas_planejadas (id, estudo_id, nome, dia_previsto, tolerancia, ordem) "
                + "SELECT CAST(? AS UUID), CAST(? AS UUID), ?, ?, 3, ? WHERE NOT EXISTS (SELECT 1 FROM visitas_planejadas "
                + "WHERE estudo_id = CAST(? AS UUID) AND dia_previsto = ?)", id.toString(), estudo.toString(),
                "Visita dia " + dia, dia, dia + 1, estudo.toString(), dia);
        return jdbc.queryForObject("SELECT id FROM visitas_planejadas WHERE estudo_id = CAST(? AS UUID) "
                + "AND dia_previsto = ?", UUID.class, estudo.toString(), dia);
    }

    private UUID participacao(String situacao) {
        UUID candidato = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO candidatos (id, estudo_id, codigo, nome_ficticio, data_nascimento, situacao) "
                + "VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, ?, DATE '1990-01-01', 'INCLUIDO')", candidato.toString(),
                estudo.toString(), "CAND-" + situacao, "Pessoa " + situacao + " (Ficticia)");
        jdbc.update("INSERT INTO participacoes (id, candidato_id, estudo_id, data_inclusao, incluido_por_id, situacao) "
                + "VALUES (CAST(? AS UUID), CAST(? AS UUID), CAST(? AS UUID), ?, CAST(? AS UUID), ?)", id.toString(),
                candidato.toString(), estudo.toString(), Date.valueOf(LocalDate.now(clock).minusDays(20)),
                coordenadorId.toString(), situacao);
        return id;
    }

    private String agendada(UUID participacao, UUID prevista, LocalDateTime dataHora, String situacao,
            boolean confirmada) {
        UUID id = UUID.randomUUID();
        Timestamp criacao = Timestamp.valueOf(LocalDateTime.now(clock).minusDays(10));
        jdbc.update("INSERT INTO visitas_agendadas (id, participacao_id, visita_planejada_id, data_hora_agendada, "
                + "situacao, data_hora_realizada, presenca_confirmada_em, versao, criado_por_id, criado_em, "
                + "alterado_por_id, alterado_em) VALUES (CAST(? AS UUID), CAST(? AS UUID), CAST(? AS UUID), ?, ?, ?, ?, 0, "
                + "CAST(? AS UUID), ?, CAST(? AS UUID), ?)", id.toString(), participacao.toString(), prevista.toString(),
                Timestamp.valueOf(dataHora), situacao, "REALIZADA".equals(situacao) ? Timestamp.valueOf(dataHora) : null,
                confirmada ? criacao : null, coordenadorId.toString(), criacao, coordenadorId.toString(), criacao);
        return id.toString();
    }

    private String agenda(String filtros) {
        return "/api/estudos/" + estudo + "/agenda?" + filtros;
    }

    @Test
    @DisplayName("atrasada=true: só a visita agendada de participante ativo com horário já passado")
    void atrasadas() throws Exception {
        enviar(mvc, "GET", agenda("atrasada=true"), coordenador, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(1))
                .andExpect(jsonPath("$.conteudo[0].visitaAgendadaId").value(atrasadaDoAtivo));
    }

    @Test
    @DisplayName("atrasada=false: só as visitas agendadas de participante ativo a partir de agora")
    void pendentes() throws Exception {
        enviar(mvc, "GET", agenda("atrasada=false"), coordenador, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(2))
                .andExpect(jsonPath("$.conteudo[*].visitaAgendadaId", containsInAnyOrder(futuraDoAtivo, futuraConfirmada)));
    }

    @Test
    @DisplayName("sem atrasada, a agenda continua como antes: inclui retirados e todas as situações")
    void semOFiltro() throws Exception {
        enviar(mvc, "GET", agenda("situacao=AGENDADA"), coordenador, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(4))
                .andExpect(jsonPath("$.conteudo[*].visitaAgendadaId",
                        containsInAnyOrder(atrasadaDoRetirado, atrasadaDoAtivo, futuraDoAtivo, futuraConfirmada)));
        enviar(mvc, "GET", agenda("pagina=0"), coordenador, null)
                .andExpect(jsonPath("$.totalElementos").value(5))
                .andExpect(jsonPath("$.conteudo[*].visitaAgendadaId", org.hamcrest.Matchers.hasItem(realizadaDoAtivo)));
    }

    @Test
    @DisplayName("atrasada combina com situacao=AGENDADA, confirmada e o período")
    void combinaComOsOutrosFiltros() throws Exception {
        enviar(mvc, "GET", agenda("atrasada=true&situacao=AGENDADA"), coordenador, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(1));
        String ate = LocalDate.now(clock).plusDays(7).toString();
        enviar(mvc, "GET", agenda("confirmada=true&atrasada=false"), coordenador, null)
                .andExpect(jsonPath("$.totalElementos").value(1))
                .andExpect(jsonPath("$.conteudo[0].visitaAgendadaId").value(futuraConfirmada));
        enviar(mvc, "GET", agenda("confirmada=true&atrasada=false&ate=" + ate), coordenador, null)
                .andExpect(jsonPath("$.totalElementos").value(0));
        enviar(mvc, "GET", agenda("atrasada=false&ate=" + ate), coordenador, null)
                .andExpect(jsonPath("$.totalElementos").value(1))
                .andExpect(jsonPath("$.conteudo[0].visitaAgendadaId").value(futuraDoAtivo));
    }

    @Test
    @DisplayName("400 PARAMETRO_INVALIDO: atrasada com situação diferente de AGENDADA ou valor que não é booleano")
    void combinacoesInvalidas() throws Exception {
        for (String situacao : new String[] {"REALIZADA", "AUSENTE", "CANCELADA"}) {
            enviar(mvc, "GET", agenda("atrasada=true&situacao=" + situacao), coordenador, null)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.codigo").value("PARAMETRO_INVALIDO"));
        }
        enviar(mvc, "GET", agenda("atrasada=talvez"), coordenador, null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("PARAMETRO_INVALIDO"));
    }

    @Test
    @DisplayName("RQ-T146-07: o total de cada link é igual ao cartão do painel (atrasadas e pendentes)")
    void linksBatemComOsCartoesDoPainel() throws Exception {
        VisitasDoPainel visitas = painelService.doEstudo(estudo).visitas();

        assertThat(visitas.atrasadas()).isEqualTo(1);
        assertThat(visitas.pendentes()).isEqualTo(2);
        enviar(mvc, "GET", agenda("atrasada=true"), coordenador, null)
                .andExpect(jsonPath("$.totalElementos").value((int) visitas.atrasadas()));
        enviar(mvc, "GET", agenda("atrasada=false"), coordenador, null)
                .andExpect(jsonPath("$.totalElementos").value((int) visitas.pendentes()));
        enviar(mvc, "GET", agenda("situacao=REALIZADA"), coordenador, null)
                .andExpect(jsonPath("$.totalElementos").value((int) visitas.realizadas()));
    }
}
