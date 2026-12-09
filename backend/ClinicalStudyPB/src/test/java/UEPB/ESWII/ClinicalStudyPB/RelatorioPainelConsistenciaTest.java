package UEPB.ESWII.ClinicalStudyPB;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import UEPB.ESWII.ClinicalStudyPB.support.TokenDeTeste;

/**
 * T155 RQ-03 (RF22 e RF21): para o mesmo estudo, cada total do relatório sem período é igual ao do painel, lido pelos
 * dois endpoints HTTP. O cenário tem as situações em que as duas contas poderiam divergir: participante retirado com
 * visita agendada no passado, visita atrasada, visita não agendada de ativo e de retirado, e candidatos fora da
 * inclusão. Os valores absolutos também são conferidos, para que a igualdade não valha só por duas contas erradas
 * do mesmo jeito.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RelatorioPainelConsistenciaTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;
    private final ObjectMapper json = new ObjectMapper();

    private String token;
    private UUID coordenadorId;
    private UUID estudoId;

    @BeforeEach
    void montarCenario() throws Exception {
        token = TokenDeTeste.bearer(mvc, TokenDeTeste.COORDENADOR);
        coordenadorId = jdbc.queryForObject("SELECT id FROM usuarios WHERE email = ?", UUID.class,
                TokenDeTeste.COORDENADOR);
        UUID pesquisadorId = jdbc.queryForObject("SELECT id FROM usuarios WHERE email = ?", UUID.class,
                TokenDeTeste.PESQUISADOR);
        LocalDate hoje = LocalDate.now();
        estudoId = UUID.randomUUID();
        jdbc.update("INSERT INTO estudos (id, titulo, objetivo, responsavel_id, data_inicio, data_fim, "
                + "limite_participantes, status) VALUES (CAST(? AS UUID), ?, 'Consistencia T155', CAST(? AS UUID), ?, ?, "
                + "8, 'EXECUCAO')", estudoId.toString(), "Consistencia T155 " + estudoId, pesquisadorId.toString(),
                Date.valueOf(hoje.minusDays(60)), Date.valueOf(hoje.plusDays(180)));
        UUID triagem = prevista("Triagem", 0, 1);
        UUID retornoA = prevista("Retorno A", 10, 2);
        UUID retornoB = prevista("Retorno B", 30, 3);

        // candidatos fora da inclusão
        candidato("CADASTRADO", hoje.minusDays(40));
        candidato("NAO_ELEGIVEL", hoje.minusDays(30));
        candidato("ELEGIVEL", hoje.minusDays(25));
        candidato("CONSENTIDO", hoje.minusDays(22));

        UUID p1 = participacao("ATIVO", hoje.minusDays(20));
        agendada(p1, triagem, hoje.minusDays(10), "REALIZADA");
        UUID p1RetornoA = agendada(p1, retornoA, hoje.plusDays(3), "AGENDADA");
        agendada(p1, retornoB, hoje.plusDays(20), "CANCELADA");

        UUID p2 = participacao("ATIVO", hoje.minusDays(20));
        UUID p2Triagem = agendada(p2, triagem, hoje.minusDays(2), "AGENDADA"); // atrasada; Retorno A e B não agendadas

        UUID p3 = participacao("ATIVO", hoje.minusDays(10));
        agendada(p3, triagem, hoje.minusDays(5), "AUSENTE"); // Retorno A e B não agendadas

        UUID p4 = participacao("RETIRADO", hoje.minusDays(20));
        agendada(p4, triagem, hoje.minusDays(15), "REALIZADA");
        agendada(p4, retornoA, hoje.minusDays(1), "AGENDADA"); // de retirado: não é atrasada nem pendente
        retirada(p4, hoje.minusDays(3));

        UUID p5 = participacao("RETIRADO", hoje.minusDays(20)); // retirado sem visitas: não gera "não agendada"
        retirada(p5, hoje.minusDays(12));

        solicitacao(p2, "REAGENDAMENTO", p2Triagem, "PENDENTE");
        solicitacao(p1, "REAGENDAMENTO", p1RetornoA, "RECUSADA");
        solicitacao(p3, "RETIRADA", null, "PENDENTE");
        solicitacao(p4, "RETIRADA", null, "ATENDIDA");
    }

    private UUID prevista(String nome, int dia, int ordem) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO visitas_planejadas (id, estudo_id, nome, dia_previsto, tolerancia, ordem) "
                + "VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, ?, 3, ?)", id.toString(), estudoId.toString(), nome,
                dia, ordem);
        return id;
    }

    private UUID candidato(String situacao, LocalDate cadastro) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO candidatos (id, estudo_id, codigo, nome_ficticio, data_nascimento, situacao, criado_em) "
                + "VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, ?, DATE '1990-01-01', ?, ?)", id.toString(),
                estudoId.toString(), "T155-" + id.toString().substring(0, 8), "Pessoa T155 " + id + " (Ficticia)", situacao,
                Timestamp.valueOf(cadastro.atTime(12, 0)));
        return id;
    }

    private UUID participacao(String situacao, LocalDate inclusao) {
        UUID candidatoId = candidato("INCLUIDO", inclusao.minusDays(1));
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO participacoes (id, candidato_id, estudo_id, data_inclusao, incluido_por_id, situacao) "
                + "VALUES (CAST(? AS UUID), CAST(? AS UUID), CAST(? AS UUID), ?, CAST(? AS UUID), ?)", id.toString(),
                candidatoId.toString(), estudoId.toString(), Date.valueOf(inclusao), coordenadorId.toString(), situacao);
        return id;
    }

    private UUID agendada(UUID participacaoId, UUID previstaId, LocalDate dia, String situacao) {
        LocalDateTime dataHora = dia.atTime(12, 0);
        Timestamp criacao = Timestamp.valueOf(LocalDateTime.now().minusDays(30));
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO visitas_agendadas (id, participacao_id, visita_planejada_id, data_hora_agendada, "
                + "situacao, data_hora_realizada, motivo, presenca_confirmada_em, versao, criado_por_id, criado_em, "
                + "alterado_por_id, alterado_em) VALUES (CAST(? AS UUID), CAST(? AS UUID), CAST(? AS UUID), ?, ?, ?, ?, "
                + "NULL, 0, CAST(? AS UUID), ?, CAST(? AS UUID), ?)", id.toString(),
                participacaoId.toString(), previstaId.toString(), Timestamp.valueOf(dataHora), situacao,
                "REALIZADA".equals(situacao) ? Timestamp.valueOf(dataHora) : null,
                "CANCELADA".equals(situacao) ? "Cancelada no cenario T155" : null, coordenadorId.toString(), criacao,
                coordenadorId.toString(), criacao);
        return id;
    }

    private void retirada(UUID participacaoId, LocalDate data) {
        jdbc.update("INSERT INTO retiradas_participacao (id, participacao_id, data_retirada, motivo, solicitante, "
                + "registrado_por_id, registrado_em) VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, 'Motivo T155', "
                + "'PARTICIPANTE', CAST(? AS UUID), ?)", UUID.randomUUID().toString(), participacaoId.toString(),
                Date.valueOf(data), coordenadorId.toString(), Timestamp.valueOf(LocalDateTime.now().minusDays(1)));
    }

    private void solicitacao(UUID participacaoId, String tipo, UUID visitaId, String situacao) {
        boolean pendente = "PENDENTE".equals(situacao);
        Timestamp criacao = Timestamp.valueOf(LocalDateTime.now().minusDays(1));
        jdbc.update("INSERT INTO solicitacoes_participante (id, participacao_id, tipo, visita_agendada_id, motivo, "
                + "situacao, resposta, respondido_em, criado_em, versao) VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, "
                + "CAST(? AS UUID), 'Motivo T155', ?, ?, ?, ?, 0)", UUID.randomUUID().toString(),
                participacaoId.toString(), tipo, visitaId == null ? null : visitaId.toString(), situacao, "RECUSADA".equals(situacao) ? "Sem horario" : null, pendente ? null : criacao, criacao);
    }

    private JsonNode ler(String caminho) throws Exception {
        String corpo = mvc.perform(get("/api/estudos/" + estudoId + caminho).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(corpo);
    }

    @Test
    @DisplayName("T155 RQ-03: candidatos e participantes do relatório são os do painel")
    void candidatosEParticipantes() throws Exception {
        JsonNode painel = ler("/painel");
        JsonNode relatorio = ler("/relatorio");

        assertThat(relatorio.at("/recrutamento/cadastrados").asLong()).isEqualTo(painel.at("/candidatos/total").asLong())
                .isEqualTo(9);
        assertThat(relatorio.at("/recrutamento/incluidos").asLong()).isEqualTo(painel.at("/candidatos/incluido").asLong())
                .isEqualTo(5);
        long participantes = painel.at("/participantes/ativos").asLong() + painel.at("/participantes/retirados").asLong();
        assertThat(participantes).isEqualTo(relatorio.at("/recrutamento/incluidos").asLong());
        assertThat(relatorio.at("/acompanhamento/retiradas").size())
                .isEqualTo(painel.at("/participantes/retirados").asInt()).isEqualTo(2);
    }

    @Test
    @DisplayName("T155 RQ-03: totais de visitas do relatório são os do painel, com retirado, atrasada e não agendada")
    void visitas() throws Exception {
        JsonNode painel = ler("/painel");
        JsonNode totais = ler("/relatorio").at("/acompanhamento/totais");
        JsonNode visitas = painel.at("/visitas");

        for (String campo : new String[] {"realizadas", "ausentes", "canceladas", "pendentes", "atrasadas",
                "naoAgendadas"}) {
            assertThat(totais.get(campo).asLong()).as(campo).isEqualTo(visitas.get(campo).asLong());
        }
        // valores conhecidos: o retirado (P4) não entra em pendentes, atrasadas nem não agendadas
        assertThat(totais.get("realizadas").asLong()).isEqualTo(2);
        assertThat(totais.get("ausentes").asLong()).isEqualTo(1);
        assertThat(totais.get("canceladas").asLong()).isEqualTo(1);
        assertThat(totais.get("pendentes").asLong()).isEqualTo(1);
        assertThat(totais.get("atrasadas").asLong()).isEqualTo(1);
        assertThat(totais.get("naoAgendadas").asLong()).isEqualTo(4);
    }

    @Test
    @DisplayName("T155 RQ-03: pedidos pendentes do relatório são os do painel")
    void pedidosPendentes() throws Exception {
        JsonNode painel = ler("/painel");
        JsonNode pedidos = ler("/relatorio").at("/acompanhamento/pedidos");

        assertThat(pedidos.at("/reagendamento/pendentes").asLong())
                .isEqualTo(painel.at("/pedidos/reagendamentoPendentes").asLong()).isEqualTo(1);
        assertThat(pedidos.at("/retirada/pendentes").asLong())
                .isEqualTo(painel.at("/pedidos/retiradaPendentes").asLong()).isEqualTo(1);
        // os pedidos já respondidos aparecem só no relatório
        assertThat(pedidos.at("/reagendamento/recusados").asLong()).isEqualTo(1);
        assertThat(pedidos.at("/retirada/atendidos").asLong()).isEqualTo(1);
    }

    @Test
    @DisplayName("T155 RQ-03: o relatório sem período e com período que cobre tudo trazem os mesmos totais")
    void periodoAmploIgualASemPeriodo() throws Exception {
        JsonNode semPeriodo = ler("/relatorio").at("/acompanhamento/totais");
        JsonNode amplo = ler("/relatorio?de=" + LocalDate.now().minusDays(400) + "&ate=" + LocalDate.now().plusDays(400))
                .at("/acompanhamento/totais");

        // "não agendadas" depende da data sugerida (inclusão + dia previsto) e entra no período amplo da mesma forma
        assertThat(amplo).isEqualTo(semPeriodo);
    }
}
