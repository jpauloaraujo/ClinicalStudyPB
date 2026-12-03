package UEPB.ESWII.ClinicalStudyPB;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import UEPB.ESWII.ClinicalStudyPB.domain.enums.TipoDesfecho;
import UEPB.ESWII.ClinicalStudyPB.service.FechamentoDeSolicitacoes;
import UEPB.ESWII.ClinicalStudyPB.support.CenarioSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.support.CenarioSolicitacao.Participacao;
import UEPB.ESWII.ClinicalStudyPB.support.FormatoDeErro;
import UEPB.ESWII.ClinicalStudyPB.support.TokenDeTeste;
import jakarta.persistence.EntityManager;

/**
 * T131 (RF19): testes de fumaça e matriz de permissões dos endpoints de listagem, contagem, atendimento e recusa de
 * solicitações ({@code SolicitacaoController}), incluindo 400 (enum/paginação/corpo), 401, 403, 404 e 409 no formato
 * único de erro. A bateria completa de transação real e concorrência é da T134.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SolicitacaoEndpointTest {

    private static final String ISO_COM_FUSO = "\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}(:\\d{2}(\\.\\d+)?)?[+-]\\d{2}:\\d{2}";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private Clock clock;
    @Autowired
    private EntityManager entityManager;

    private CenarioSolicitacao cenario;
    private UUID estudoId;
    private Participacao part1;
    private Participacao part2;
    private UUID visitaId;
    private UUID pedidoReagendamentoId;
    private UUID pedidoRetiradaId;

    private String coordenador;
    private String pesquisador;
    private String admin;
    private String participante;

    @BeforeEach
    void preparar() throws Exception {
        cenario = new CenarioSolicitacao(jdbc, clock);
        estudoId = cenario.novoEstudo("EXECUCAO");
        part1 = cenario.novaParticipacao(estudoId);
        part2 = cenario.novaParticipacao(estudoId);

        LocalDate hoje = LocalDate.now(clock);
        // data_inclusao do CenarioSolicitacao = hoje - 10; diaPrevisto = 15 => janela de hoje + 2 a hoje + 8
        visitaId = inserirVisitaComJanela(part1, "Retorno 15 dias", 15, 3,
                LocalDateTime.of(hoje.plusDays(4), LocalTime.of(9, 0)));
        pedidoReagendamentoId = cenario.novaSolicitacao(part1, "REAGENDAMENTO", visitaId, "PENDENTE");
        pedidoRetiradaId = cenario.novaSolicitacao(part2, "RETIRADA", null, "PENDENTE");

        coordenador = TokenDeTeste.bearer(mvc, TokenDeTeste.COORDENADOR);
        pesquisador = TokenDeTeste.bearer(mvc, TokenDeTeste.PESQUISADOR);
        admin = TokenDeTeste.bearer(mvc, TokenDeTeste.ADMIN);
        participante = TokenDeTeste.bearer(mvc, TokenDeTeste.PARTICIPANTE);
    }

    private UUID inserirVisitaComJanela(Participacao part, String nomeVisita, int diaPrevisto, int tolerancia,
            LocalDateTime dataHora) {
        UUID planejadaId = UUID.randomUUID();
        jdbc.update("INSERT INTO visitas_planejadas (id, estudo_id, nome, dia_previsto, tolerancia, ordem) "
                + "VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, ?, ?, 1)", planejadaId.toString(),
                part.estudoId().toString(), nomeVisita, diaPrevisto, tolerancia);
        UUID id = UUID.randomUUID();
        Timestamp agora = Timestamp.valueOf(cenario.agora());
        jdbc.update("INSERT INTO visitas_agendadas (id, participacao_id, visita_planejada_id, data_hora_agendada, "
                + "situacao, versao, criado_por_id, criado_em, alterado_por_id, alterado_em) "
                + "VALUES (CAST(? AS UUID), CAST(? AS UUID), CAST(? AS UUID), ?, 'AGENDADA', 0, "
                + "CAST(? AS UUID), ?, CAST(? AS UUID), ?)", id.toString(), part.id().toString(),
                planejadaId.toString(), Timestamp.valueOf(dataHora), cenario.coordenadorId().toString(), agora,
                cenario.coordenadorId().toString(), agora);
        return id;
    }

    private String tokenDe(String perfil) {
        return switch (perfil) {
            case "COORDENADOR" -> coordenador;
            case "PESQUISADOR" -> pesquisador;
            case "ADMINISTRADOR" -> admin;
            case "PARTICIPANTE" -> participante;
            default -> throw new IllegalArgumentException(perfil);
        };
    }

    private ResultActions postJson(String url, String token, String json) throws Exception {
        var req = post(url).contentType(MediaType.APPLICATION_JSON).content(json);
        if (token != null) {
            req.header("Authorization", token);
        }
        return mvc.perform(req);
    }

    // ---- fumaça: listagem e contagem ----

    @ParameterizedTest(name = "T131 RQ-01: {0} consulta listagem e contagem de pendentes (200)")
    @CsvSource({"COORDENADOR", "PESQUISADOR"})
    @DisplayName("T131 RQ-01: coordenador e pesquisador consultam listagem filtrada e contagem de pendentes")
    void leituraParaCoordenadorEPesquisador(String perfil) throws Exception {
        String token = tokenDe(perfil);

        mvc.perform(get("/api/estudos/{estudoId}/solicitacoes", estudoId)
                        .header("Authorization", token)
                        .param("tipo", "REAGENDAMENTO")
                        .param("situacao", "PENDENTE")
                        .param("pagina", "0")
                        .param("tamanho", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conteudo", hasSize(1)))
                .andExpect(jsonPath("$.conteudo[0].id").value(pedidoReagendamentoId.toString()))
                .andExpect(jsonPath("$.conteudo[0].tipo").value("REAGENDAMENTO"))
                .andExpect(jsonPath("$.conteudo[0].visitaNome").value("Retorno 15 dias"))
                .andExpect(jsonPath("$.conteudo[0].dataHoraAtual").value(matchesPattern(ISO_COM_FUSO)))
                .andExpect(jsonPath("$.conteudo[0].janelaInicio").isNotEmpty())
                .andExpect(jsonPath("$.conteudo[0].janelaFim").isNotEmpty())
                .andExpect(jsonPath("$.conteudo[0].respondidoPor").value(nullValue()))
                .andExpect(jsonPath("$.totalElementos").value(1));

        mvc.perform(get("/api/estudos/{estudoId}/solicitacoes/pendentes", estudoId)
                        .header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.reagendamento").value(1))
                .andExpect(jsonPath("$.retirada").value(1));
    }

    // ---- fumaça: atendimento e recusa ----

    @Test
    @DisplayName("T131 RQ-02: coordenador atende pedido de reagendamento (200), reagenda a visita e grava autor")
    void coordenadorAtendeReagendamento() throws Exception {
        String novaData = LocalDate.now(clock).plusDays(6) + "T14:30";

        postJson("/api/solicitacoes/" + pedidoReagendamentoId + "/atendimento", coordenador,
                "{\"dataHora\":\"" + novaData + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(pedidoReagendamentoId.toString()))
                .andExpect(jsonPath("$.situacao").value("ATENDIDA"))
                .andExpect(jsonPath("$.respondidoPor").isNotEmpty())
                .andExpect(jsonPath("$.respondidoEm").value(matchesPattern(ISO_COM_FUSO)))
                .andExpect(jsonPath("$.resposta").value(nullValue()));

        mvc.perform(get("/api/estudos/{estudoId}/solicitacoes/pendentes", estudoId)
                        .header("Authorization", coordenador))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.reagendamento").value(0))
                .andExpect(jsonPath("$.retirada").value(1));
    }

    @Test
    @DisplayName("T131 RQ-02: coordenador recusa pedido de reagendamento (200) com resposta aparada")
    void coordenadorRecusaReagendamento() throws Exception {
        postJson("/api/solicitacoes/" + pedidoReagendamentoId + "/recusa", coordenador,
                "{\"resposta\":\"  Sem horário nessa semana  \"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(pedidoReagendamentoId.toString()))
                .andExpect(jsonPath("$.situacao").value("RECUSADA"))
                .andExpect(jsonPath("$.resposta").value("Sem horário nessa semana"))
                .andExpect(jsonPath("$.respondidoPor").isNotEmpty())
                .andExpect(jsonPath("$.respondidoEm").value(matchesPattern(ISO_COM_FUSO)));
    }

    // ---- matriz de permissões (401 e 403) ----

    @Test
    @DisplayName("T131 RQ-05: sem token as quatro operações devolvem 401")
    void semTokenDevolve401() throws Exception {
        mvc.perform(get("/api/estudos/{estudoId}/solicitacoes", estudoId)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/estudos/{estudoId}/solicitacoes/pendentes", estudoId))
                .andExpect(status().isUnauthorized());
        postJson("/api/solicitacoes/" + pedidoReagendamentoId + "/atendimento", null,
                "{\"dataHora\":\"2026-12-10T10:00\"}").andExpect(status().isUnauthorized());
        postJson("/api/solicitacoes/" + pedidoReagendamentoId + "/recusa", null,
                "{\"resposta\":\"Sem horário\"}").andExpect(status().isUnauthorized());
    }

    @ParameterizedTest(name = "T131 RQ-05: {0} recebe 403 ACESSO_NEGADO na leitura e na escrita")
    @CsvSource({"ADMINISTRADOR", "PARTICIPANTE"})
    @DisplayName("T131 RQ-05: administrador e participante recebem 403 em todas as quatro operações")
    void administradorEParticipanteRecebem403(String perfil) throws Exception {
        String token = tokenDe(perfil);
        String novaData = LocalDate.now(clock).plusDays(6) + "T10:00";

        FormatoDeErro.conferir(
                mvc.perform(get("/api/estudos/{estudoId}/solicitacoes", estudoId).header("Authorization", token)),
                403, "ACESSO_NEGADO");
        FormatoDeErro.conferir(
                mvc.perform(get("/api/estudos/{estudoId}/solicitacoes/pendentes", estudoId)
                        .header("Authorization", token)),
                403, "ACESSO_NEGADO");
        FormatoDeErro.conferir(
                postJson("/api/solicitacoes/" + pedidoReagendamentoId + "/atendimento", token,
                        "{\"dataHora\":\"" + novaData + "\"}"),
                403, "ACESSO_NEGADO");
        FormatoDeErro.conferir(
                postJson("/api/solicitacoes/" + pedidoReagendamentoId + "/recusa", token,
                        "{\"resposta\":\"Sem horário\"}"),
                403, "ACESSO_NEGADO");
    }

    @Test
    @DisplayName("T131 RQ-02/05: pesquisador recebe 403 ACESSO_NEGADO no atendimento e na recusa")
    void pesquisadorRecebe403NaEscrita() throws Exception {
        String novaData = LocalDate.now(clock).plusDays(6) + "T10:00";

        FormatoDeErro.conferir(
                postJson("/api/solicitacoes/" + pedidoReagendamentoId + "/atendimento", pesquisador,
                        "{\"dataHora\":\"" + novaData + "\"}"),
                403, "ACESSO_NEGADO");
        FormatoDeErro.conferir(
                postJson("/api/solicitacoes/" + pedidoReagendamentoId + "/recusa", pesquisador,
                        "{\"resposta\":\"Sem horário\"}"),
                403, "ACESSO_NEGADO");
    }

    // ---- validações 400, 404 e 409 no formato único ----

    @Test
    @DisplayName("T131 RQ-04: enum inválido em tipo ou situacao e paginação inválida devolvem 400 PARAMETRO_INVALIDO")
    void parametrosInvalidosNaListagemDevolvem400() throws Exception {
        FormatoDeErro.conferir(
                mvc.perform(get("/api/estudos/{estudoId}/solicitacoes", estudoId)
                        .header("Authorization", coordenador)
                        .param("tipo", "INVALIDO")),
                400, "PARAMETRO_INVALIDO");
        FormatoDeErro.conferir(
                mvc.perform(get("/api/estudos/{estudoId}/solicitacoes", estudoId)
                        .header("Authorization", coordenador)
                        .param("situacao", "DESCONHECIDA")),
                400, "PARAMETRO_INVALIDO");
        FormatoDeErro.conferir(
                mvc.perform(get("/api/estudos/{estudoId}/solicitacoes", estudoId)
                        .header("Authorization", coordenador)
                        .param("pagina", "-1")),
                400, "PARAMETRO_INVALIDO");
        FormatoDeErro.conferir(
                mvc.perform(get("/api/estudos/{estudoId}/solicitacoes", estudoId)
                        .header("Authorization", coordenador)
                        .param("tamanho", "101")),
                400, "PARAMETRO_INVALIDO");
    }

    @Test
    @DisplayName("T131 RQ-03/05: @Valid recusa dataHora ausente e resposta acima de 500; resposta curta dá RESPOSTA_OBRIGATORIA")
    void validacaoDeCorpoERegras400() throws Exception {
        FormatoDeErro.conferir(
                postJson("/api/solicitacoes/" + pedidoReagendamentoId + "/atendimento", coordenador, "{}"),
                400, "VALIDACAO_CAMPOS");
        FormatoDeErro.conferir(
                postJson("/api/solicitacoes/" + pedidoReagendamentoId + "/atendimento", coordenador,
                        "{\"dataHora\":\"data-invalida\"}"),
                400, "CORPO_INVALIDO");
        FormatoDeErro.conferir(
                postJson("/api/solicitacoes/" + pedidoReagendamentoId + "/recusa", coordenador,
                        "{\"resposta\":\"" + "a".repeat(501) + "\"}"),
                400, "VALIDACAO_CAMPOS");
        FormatoDeErro.conferir(
                postJson("/api/solicitacoes/" + pedidoReagendamentoId + "/recusa", coordenador,
                        "{\"resposta\":\"abc\"}"),
                400, "RESPOSTA_OBRIGATORIA");
    }

    @Test
    @DisplayName("T131 RQ-05: 404 RECURSO_NAO_ENCONTRADO e 409 com código estável no formato único")
    void erros404E409NoFormatoUnico() throws Exception {
        UUID inexistente = UUID.randomUUID();
        String foraDaJanela = LocalDate.now(clock).plusDays(25) + "T10:00";

        FormatoDeErro.conferir(
                mvc.perform(get("/api/estudos/{estudoId}/solicitacoes", inexistente)
                        .header("Authorization", coordenador)),
                404, "RECURSO_NAO_ENCONTRADO");
        FormatoDeErro.conferir(
                mvc.perform(get("/api/estudos/{estudoId}/solicitacoes/pendentes", inexistente)
                        .header("Authorization", coordenador)),
                404, "RECURSO_NAO_ENCONTRADO");
        FormatoDeErro.conferir(
                postJson("/api/solicitacoes/" + inexistente + "/atendimento", coordenador,
                        "{\"dataHora\":\"" + foraDaJanela + "\"}"),
                404, "RECURSO_NAO_ENCONTRADO");
        FormatoDeErro.conferir(
                postJson("/api/solicitacoes/" + inexistente + "/recusa", coordenador,
                        "{\"resposta\":\"Sem horário\"}"),
                404, "RECURSO_NAO_ENCONTRADO");

        FormatoDeErro.conferir(
                postJson("/api/solicitacoes/" + pedidoReagendamentoId + "/atendimento", coordenador,
                        "{\"dataHora\":\"" + foraDaJanela + "\"}"),
                409, "DATA_FORA_DA_JANELA");
        FormatoDeErro.conferir(
                postJson("/api/solicitacoes/" + pedidoRetiradaId + "/atendimento", coordenador,
                        "{\"dataHora\":\"" + foraDaJanela + "\"}"),
                409, "TIPO_DE_SOLICITACAO_INCOMPATIVEL");
        FormatoDeErro.conferir(
                postJson("/api/solicitacoes/" + pedidoRetiradaId + "/recusa", coordenador,
                        "{\"resposta\":\"Tentativa inválida\"}"),
                409, "RETIRADA_NAO_PODE_SER_RECUSADA");
    }

    // ---- T134 (RQ-T134-01, 02 e 03): matriz completa de regras e recusa automática por desfecho ----

    @Test
    @DisplayName("T134 RQ-01/03: data no passado (400), estudo encerrado, participante retirado e pedido já respondido (409)")
    void matrizDeRegras400E409NosEndpoints() throws Exception {
        LocalDate hoje = LocalDate.now(clock);
        String passado = hoje.minusDays(1) + "T10:00";
        String valida = hoje.plusDays(6) + "T14:00";

        // 400 DATA_NO_PASSADO
        FormatoDeErro.conferir(
                postJson("/api/solicitacoes/" + pedidoReagendamentoId + "/atendimento", coordenador,
                        "{\"dataHora\":\"" + passado + "\"}"),
                400, "DATA_NO_PASSADO");

        // 409 ESTUDO_FORA_DE_RECRUTAMENTO_OU_EXECUCAO (estudo encerrado)
        UUID estudoEncerrado = cenario.novoEstudo("ENCERRADO");
        Participacao partEncerrado = cenario.novaParticipacao(estudoEncerrado);
        UUID visitaEncerrado = inserirVisitaComJanela(partEncerrado, "Retorno", 15, 5,
                LocalDateTime.of(hoje.plusDays(4), LocalTime.of(9, 0)));
        UUID pedidoEncerrado = cenario.novaSolicitacao(partEncerrado, "REAGENDAMENTO", visitaEncerrado, "PENDENTE");
        FormatoDeErro.conferir(
                postJson("/api/solicitacoes/" + pedidoEncerrado + "/atendimento", coordenador,
                        "{\"dataHora\":\"" + valida + "\"}"),
                409, "ESTUDO_FORA_DE_RECRUTAMENTO_OU_EXECUCAO");

        // 409 PARTICIPANTE_RETIRADO
        Participacao partRetirado = cenario.novaParticipacao(estudoId, cenario.novaConta(), "RETIRADO");
        UUID visitaRetirado = inserirVisitaComJanela(partRetirado, "Retorno retirado", 16, 5,
                LocalDateTime.of(hoje.plusDays(4), LocalTime.of(9, 0)));
        UUID pedidoRetirado = cenario.novaSolicitacao(partRetirado, "REAGENDAMENTO", visitaRetirado, "PENDENTE");
        FormatoDeErro.conferir(
                postJson("/api/solicitacoes/" + pedidoRetirado + "/atendimento", coordenador,
                        "{\"dataHora\":\"" + valida + "\"}"),
                409, "PARTICIPANTE_RETIRADO");

        // 409 SOLICITACAO_JA_RESPONDIDA ao atender ou recusar pedido já atendido
        postJson("/api/solicitacoes/" + pedidoReagendamentoId + "/atendimento", coordenador,
                "{\"dataHora\":\"" + valida + "\"}").andExpect(status().isOk());
        FormatoDeErro.conferir(
                postJson("/api/solicitacoes/" + pedidoReagendamentoId + "/atendimento", coordenador,
                        "{\"dataHora\":\"" + valida + "\"}"),
                409, "SOLICITACAO_JA_RESPONDIDA");
        FormatoDeErro.conferir(
                postJson("/api/solicitacoes/" + pedidoReagendamentoId + "/recusa", coordenador,
                        "{\"resposta\":\"Tentativa após atendimento\"}"),
                409, "SOLICITACAO_JA_RESPONDIDA");
    }

    @Test
    @DisplayName("T134 RQ-03: atender limpa a confirmação de presença da visita e recusar preserva a visita inalterada")
    void atenderLimpaConfirmacaoERecusarPreservaVisita() throws Exception {
        LocalDate hoje = LocalDate.now(clock);
        Timestamp confirmadaEm = Timestamp.valueOf(LocalDateTime.of(hoje.minusDays(1), LocalTime.of(15, 0)));
        jdbc.update("UPDATE visitas_agendadas SET presenca_confirmada_em = ? WHERE id = CAST(? AS UUID)",
                confirmadaEm, visitaId.toString());

        // Segundo pedido para testar recusa sem tocar a visita
        UUID visitaRecusa = inserirVisitaComJanela(part2, "Retorno recusa", 16, 3,
                LocalDateTime.of(hoje.plusDays(5), LocalTime.of(11, 0)));
        jdbc.update("UPDATE visitas_agendadas SET presenca_confirmada_em = ? WHERE id = CAST(? AS UUID)",
                confirmadaEm, visitaRecusa.toString());
        UUID pedidoRecusa = cenario.novaSolicitacao(part2, "REAGENDAMENTO", visitaRecusa, "PENDENTE");

        // Atender limpa presenca_confirmada_em
        postJson("/api/solicitacoes/" + pedidoReagendamentoId + "/atendimento", coordenador,
                "{\"dataHora\":\"" + hoje.plusDays(6) + "T14:30\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("ATENDIDA"));
        entityManager.flush();
        entityManager.clear();

        mvc.perform(get("/api/visitas-agendadas/{id}", visitaId).header("Authorization", coordenador))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.presencaConfirmadaEm").value(nullValue()));

        // Recusar mantém data e confirmação de presença intactas
        postJson("/api/solicitacoes/" + pedidoRecusa + "/recusa", coordenador,
                "{\"resposta\":\"Sem horários livres nessa semana\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("RECUSADA"));
        entityManager.flush();
        entityManager.clear();

        mvc.perform(get("/api/visitas-agendadas/{id}", visitaRecusa).header("Authorization", coordenador))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.presencaConfirmadaEm").isNotEmpty());
    }

    @ParameterizedTest(name = "T134 RQ-02: desfecho {0} via endpoint recusa automaticamente o pedido pendente")
    @EnumSource(TipoDesfecho.class)
    @DisplayName("T134 RQ-02: registrar desfecho (REALIZADA, AUSENTE, CANCELADA) recusa o reagendamento pendente com resposta padrão e autor")
    void desfechoViaEndpointRecusaPedidoPendente(TipoDesfecho tipo) throws Exception {
        LocalDate hoje = LocalDate.now(clock);
        // Visita agendada para hoje permite REALIZADA, AUSENTE e CANCELADA
        UUID visitaDeHoje = inserirVisitaComJanela(part2, "Visita hoje " + tipo, 10, 5,
                LocalDateTime.of(hoje, LocalTime.of(8, 0)));
        UUID pedidoPendente = cenario.novaSolicitacao(part2, "REAGENDAMENTO", visitaDeHoje, "PENDENTE");

        String corpoDesfecho = switch (tipo) {
            case REALIZADA -> "{\"tipo\":\"REALIZADA\",\"observacao\":\"Compareceu\"}";
            case AUSENTE -> "{\"tipo\":\"AUSENTE\",\"observacao\":\"Não compareceu\"}";
            case CANCELADA -> "{\"tipo\":\"CANCELADA\",\"motivo\":\"Cancelamento operacional\"}";
        };

        postJson("/api/visitas-agendadas/" + visitaDeHoje + "/desfecho", coordenador, corpoDesfecho)
                .andExpect(status().isOk());
        entityManager.flush();
        entityManager.clear();

        String nomeCoordenador = jdbc.queryForObject(
                "SELECT nome FROM usuarios WHERE id = CAST(? AS UUID)", String.class,
                cenario.coordenadorId().toString());

        mvc.perform(get("/api/estudos/{estudoId}/solicitacoes", estudoId)
                        .header("Authorization", pesquisador)
                        .param("situacao", "RECUSADA"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conteudo", hasSize(1)))
                .andExpect(jsonPath("$.conteudo[0].id").value(pedidoPendente.toString()))
                .andExpect(jsonPath("$.conteudo[0].situacao").value("RECUSADA"))
                .andExpect(jsonPath("$.conteudo[0].resposta").value(FechamentoDeSolicitacoes.RESPOSTA_DESFECHO))
                .andExpect(jsonPath("$.conteudo[0].respondidoPor").value(nomeCoordenador))
                .andExpect(jsonPath("$.conteudo[0].respondidoEm").value(matchesPattern(ISO_COM_FUSO)));
    }
}
