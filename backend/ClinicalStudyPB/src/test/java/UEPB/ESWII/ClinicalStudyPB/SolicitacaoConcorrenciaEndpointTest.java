package UEPB.ESWII.ClinicalStudyPB;

import static UEPB.ESWII.ClinicalStudyPB.support.DisparoSimultaneo.juntas;
import static UEPB.ESWII.ClinicalStudyPB.support.DisparoSimultaneo.ler;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import UEPB.ESWII.ClinicalStudyPB.support.AcaoDoParticipante;
import UEPB.ESWII.ClinicalStudyPB.support.CenarioSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.support.CenarioSolicitacao.Conta;
import UEPB.ESWII.ClinicalStudyPB.support.CenarioSolicitacao.Participacao;
import UEPB.ESWII.ClinicalStudyPB.support.DisparoSimultaneo.RespostaHttp;
import UEPB.ESWII.ClinicalStudyPB.support.TokenDeTeste;

/**
 * T127 (RQ-T127-04): concorrência <b>pela camada HTTP</b> (tratador de erros, transações e pool de conexões), como
 * complemento do {@code SolicitacaoConcorrenciaTest} da T124, que prova a ordem dos bloqueios no serviço.
 *
 * <p>Sem {@code @Transactional}: as transações são as reais e o cenário remove o que criou no
 * {@code @AfterEach}. Os tokens são obtidos antes da largada. Só se afirmam resultados, nunca tempos.</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
class SolicitacaoConcorrenciaEndpointTest {

    private static final String SENHA = "senha-de-teste";
    private static final int RODADAS = 3;

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private Clock clock;
    @Autowired
    private PasswordEncoder codificador;

    private CenarioSolicitacao cenario;
    private UUID estudo;
    private Participacao participacao;
    private String token;

    @BeforeEach
    void preparar() throws Exception {
        cenario = new CenarioSolicitacao(jdbc, clock);
        estudo = cenario.novoEstudo("EXECUCAO");
        Conta conta = cenario.novaConta(codificador.encode(SENHA));
        participacao = cenario.novaParticipacao(estudo, conta, "ATIVO");
        token = TokenDeTeste.bearer(mvc, conta.email(), SENHA);
    }

    @AfterEach
    void limpar() {
        cenario.limpar();
    }

    private RespostaHttp chamar(AcaoDoParticipante acao, String bearer, UUID visita, String motivo) throws Exception {
        return ler(acao.enviar(mvc, bearer, visita, motivo));
    }

    private static List<Integer> statusOrdenados(List<RespostaHttp> respostas) {
        return respostas.stream().map(RespostaHttp::status).sorted().toList();
    }

    private static void semErroDeServidor(List<RespostaHttp> respostas) {
        assertThat(respostas).as("nenhuma resposta 5xx: %s", respostas)
                .allSatisfy(r -> assertThat(r.status()).isLessThan(500));
    }

    private static void umSucessoEOsDemais409(List<RespostaHttp> respostas, AcaoDoParticipante acao) {
        semErroDeServidor(respostas);
        assertThat(respostas.stream().filter(r -> r.status() == acao.statusDeSucesso())).hasSize(1);
        assertThat(respostas.stream().filter(r -> r.status() == 409).map(RespostaHttp::codigo))
                .as("os perdedores recebem o código da repetição").containsOnly(acao.codigoDeRepeticao()).hasSize(3);
    }

    // ---- CT-01 e CT-02 (com a repetição do CT-05) ----

    @Test
    @DisplayName("T127 RQ-04 (CT-01, CT-05): quatro confirmações simultâneas por HTTP dão um 200 e três 409, sem 5xx, em três rodadas")
    void quatroConfirmacoes() throws Exception {
        for (int rodada = 0; rodada < RODADAS; rodada++) {
            UUID visita = cenario.novaVisita(participacao, 3 + rodada);

            List<RespostaHttp> respostas = juntas(4,
                    i -> () -> chamar(AcaoDoParticipante.CONFIRMAR_PRESENCA, token, visita, null));

            assertThat(statusOrdenados(respostas)).as("rodada %d", rodada).containsExactly(200, 409, 409, 409);
            umSucessoEOsDemais409(respostas, AcaoDoParticipante.CONFIRMAR_PRESENCA);
            var linha = cenario.linhaDaVisita(visita);
            assertThat(linha.get("presenca_confirmada_em")).as("hora gravada").isNotNull();
            assertThat(((Number) linha.get("versao")).longValue()).as("só a vencedora gravou").isEqualTo(1L);
            assertThat(cenario.contarSolicitacoesDaVisita(visita)).isZero();
        }
    }

    @Test
    @DisplayName("T127 RQ-04 (CT-02, CT-05): quatro pedidos simultâneos por HTTP dão um 201 e três 409, com uma só linha, em três rodadas")
    void quatroPedidos() throws Exception {
        for (int rodada = 0; rodada < RODADAS; rodada++) {
            UUID visita = cenario.novaVisita(participacao, 3 + rodada);

            List<RespostaHttp> respostas = juntas(4,
                    i -> () -> chamar(AcaoDoParticipante.PEDIR_REAGENDAMENTO, token, visita, "Motivo número " + i));

            assertThat(statusOrdenados(respostas)).as("rodada %d", rodada).containsExactly(201, 409, 409, 409);
            umSucessoEOsDemais409(respostas, AcaoDoParticipante.PEDIR_REAGENDAMENTO);
            assertThat(cenario.contarSolicitacoesDaVisita(visita)).as("uma só linha").isEqualTo(1);

            String motivoGravado = jdbc.queryForObject("SELECT motivo FROM solicitacoes_participante "
                    + "WHERE visita_agendada_id = CAST(? AS UUID)", String.class, visita.toString());
            RespostaHttp vencedora = respostas.stream().filter(r -> r.status() == 201).findFirst().orElseThrow();
            assertThat(vencedora.corpo()).as("o 201 devolve o pedido que ficou gravado").contains(motivoGravado);
            assertThat(cenario.linhaDaVisita(visita).get("presenca_confirmada_em"))
                    .as("o pedido não confirma a presença").isNull();
        }
    }

    // ---- CT-03: as duas ações juntas ----

    @Test
    @DisplayName("T127 RQ-04 (CT-03): quatro confirmações e quatro pedidos ao mesmo tempo: cada ação tem um sucesso e três 409")
    void confirmacoesEPedidosJuntos() throws Exception {
        UUID visita = cenario.novaVisita(participacao, 3);
        AcaoDoParticipante[] acoes = AcaoDoParticipante.values();

        List<RespostaHttp> respostas = juntas(8,
                i -> () -> chamar(acoes[i % 2], token, visita, "Motivo número " + i));

        List<RespostaHttp> confirmacoes = new ArrayList<>();
        List<RespostaHttp> pedidos = new ArrayList<>();
        for (int i = 0; i < respostas.size(); i++) {
            (i % 2 == 0 ? confirmacoes : pedidos).add(respostas.get(i));
        }
        assertThat(confirmacoes).hasSize(4);
        assertThat(pedidos).hasSize(4);
        umSucessoEOsDemais409(confirmacoes, AcaoDoParticipante.CONFIRMAR_PRESENCA);
        umSucessoEOsDemais409(pedidos, AcaoDoParticipante.PEDIR_REAGENDAMENTO);
        assertThat(cenario.contarSolicitacoesDaVisita(visita)).isEqualTo(1);
        assertThat(cenario.linhaDaVisita(visita).get("presenca_confirmada_em")).isNotNull();
    }

    // ---- CT-04: outro participante sob carga ----

    @Test
    @DisplayName("T127 RQ-03/04 (CT-04): participante B disparando junto com A na visita de A sempre recebe 404; só A é atendido")
    void outroParticipanteSobCarga() throws Exception {
        Conta contaB = cenario.novaConta(codificador.encode(SENHA));
        cenario.novaParticipacao(estudo, contaB, "ATIVO");
        String tokenB = TokenDeTeste.bearer(mvc, contaB.email(), SENHA);
        UUID visitaDeA = cenario.novaVisita(participacao, 3);

        List<RespostaHttp> respostas = juntas(4,
                i -> () -> chamar(AcaoDoParticipante.CONFIRMAR_PRESENCA, i % 2 == 0 ? token : tokenB, visitaDeA,
                        null));

        semErroDeServidor(respostas);
        assertThat(List.of(respostas.get(0).status(), respostas.get(2).status())).containsExactlyInAnyOrder(200, 409);
        assertThat(List.of(respostas.get(1).status(), respostas.get(3).status())).containsOnly(404);
        assertThat(respostas.get(1).codigo()).isEqualTo("RECURSO_NAO_ENCONTRADO");
        assertThat(cenario.linhaDaVisita(visitaDeA).get("presenca_confirmada_em")).isNotNull();
        assertThat(((Number) cenario.linhaDaVisita(visitaDeA).get("versao")).longValue()).isEqualTo(1L);
    }
}
