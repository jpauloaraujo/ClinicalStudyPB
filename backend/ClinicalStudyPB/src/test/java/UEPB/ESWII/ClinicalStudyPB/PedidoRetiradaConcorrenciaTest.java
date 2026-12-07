package UEPB.ESWII.ClinicalStudyPB;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import UEPB.ESWII.ClinicalStudyPB.domain.enums.SolicitanteRetirada;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.TipoDesfecho;
import UEPB.ESWII.ClinicalStudyPB.service.AtendimentoSolicitacaoService;
import UEPB.ESWII.ClinicalStudyPB.service.ConflitoRegraException;
import UEPB.ESWII.ClinicalStudyPB.service.DesfechoVisitaService;
import UEPB.ESWII.ClinicalStudyPB.service.DesfechoVisitaService.ComandoDesfecho;
import UEPB.ESWII.ClinicalStudyPB.service.RetiradaService;
import UEPB.ESWII.ClinicalStudyPB.service.RetiradaService.ComandoRetirada;
import UEPB.ESWII.ClinicalStudyPB.service.SolicitacaoParticipanteService;
import UEPB.ESWII.ClinicalStudyPB.service.ValidacaoRegraException;
import UEPB.ESWII.ClinicalStudyPB.support.CenarioSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.support.CenarioSolicitacao.Participacao;

/**
 * T141 (RQ-T141-05): corridas do RF20 com as transações reais (sem {@code @Transactional} na classe, para o bloqueio e o
 * desfazimento valerem de verdade; os dados saem no {@code @AfterEach}).
 *
 * <p>Cada corrida solta as duas ações ao mesmo tempo, por uma trava de largada, e confere o que precisa valer em
 * <b>qualquer</b> ordem de chegada: um só vencedor, o perdedor com 409 e código da regra (nunca 500, nem impasse, nem
 * exceção de versão) e o estado final sem meio-termo. Repetida várias vezes para exercitar as duas ordens.</p>
 */
@SpringBootTest
class PedidoRetiradaConcorrenciaTest {

    private static final long LIMITE_S = 30;
    private static final int REPETICOES = 5;

    @Autowired
    private SolicitacaoParticipanteService pedidos;
    @Autowired
    private AtendimentoSolicitacaoService atendimento;
    @Autowired
    private RetiradaService retiradas;
    @Autowired
    private DesfechoVisitaService desfechos;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private Clock clock;

    private CenarioSolicitacao cenario;
    private Participacao participacao;
    private UUID visita;
    private ExecutorService pool;

    @BeforeEach
    void preparar() {
        cenario = new CenarioSolicitacao(jdbc, clock);
        participacao = cenario.novaParticipacao(cenario.novoEstudo("EXECUCAO"));
        visita = cenario.novaVisita(participacao, 3);
        pool = Executors.newCachedThreadPool();
    }

    @AfterEach
    void limpar() {
        pool.shutdownNow();
        cenario.limpar();
    }

    private record Resultado(Object valor, Throwable erro) {
        boolean deuCerto() {
            return erro == null;
        }

        String codigo() {
            if (erro instanceof ConflitoRegraException c) {
                return c.getCodigo();
            }
            if (erro instanceof ValidacaoRegraException v) {
                return v.getCodigo();
            }
            return erro == null ? null : erro.getClass().getSimpleName() + ": " + erro.getMessage();
        }
    }

    /** Solta as duas ações juntas e devolve os dois resultados na ordem recebida. */
    @SafeVarargs
    private List<Resultado> corrida(Callable<Object>... acoes) throws Exception {
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Resultado>> futuros = new java.util.ArrayList<>();
        for (Callable<Object> acao : acoes) {
            futuros.add(pool.submit(() -> {
                largada.await();
                try {
                    return new Resultado(acao.call(), null);
                } catch (Throwable t) {
                    return new Resultado(null, t);
                }
            }));
        }
        largada.countDown();
        List<Resultado> resultados = new java.util.ArrayList<>();
        for (Future<Resultado> futuro : futuros) {
            resultados.add(futuro.get(LIMITE_S, TimeUnit.SECONDS));
        }
        return resultados;
    }

    private Object pedir() {
        return pedidos.pedirRetirada(participacao.conta().id(), participacao.estudoId(), true, "Mudança de cidade");
    }

    private Object efetivar(UUID solicitacaoId) {
        return atendimento.efetivarRetirada(solicitacaoId, "Mudança de cidade", LocalDate.now(clock),
                cenario.coordenadorId());
    }

    private Object retirarDireto() {
        return retiradas.registrar(participacao.id(),
                new ComandoRetirada("Retirada direta", SolicitanteRetirada.COORDENACAO, LocalDate.now(clock)),
                cenario.coordenadorId());
    }

    private Object cancelarVisita() {
        return desfechos.registrar(visita,
                new ComandoDesfecho(TipoDesfecho.CANCELADA, null, "Cancelada na corrida", null),
                cenario.coordenadorId());
    }

    private String situacaoDaParticipacao() {
        return jdbc.queryForObject("SELECT situacao FROM participacoes WHERE id = CAST(? AS UUID)", String.class,
                participacao.id().toString());
    }

    private String situacaoDaSolicitacao(UUID id) {
        return jdbc.queryForObject("SELECT situacao FROM solicitacoes_participante WHERE id = CAST(? AS UUID)",
                String.class, id.toString());
    }

    private int contarRetiradas() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM retiradas_participacao WHERE participacao_id = "
                + "CAST(? AS UUID)", Integer.class, participacao.id().toString());
    }

    private int contarPedidosDeRetirada() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM solicitacoes_participante WHERE participacao_id = "
                + "CAST(? AS UUID) AND tipo = 'RETIRADA'", Integer.class, participacao.id().toString());
    }

    private void umSoVenceu(List<Resultado> resultados, String codigoDoPerdedor) {
        assertThat(resultados.stream().filter(Resultado::deuCerto).count()).as("vencedores").isEqualTo(1);
        Resultado perdedor = resultados.stream().filter(r -> !r.deuCerto()).findFirst().orElseThrow();
        assertThat(perdedor.codigo()).as("o perdedor recebe 409 com o código da regra").isEqualTo(codigoDoPerdedor);
    }

    @RepeatedTest(REPETICOES)
    @DisplayName("T141 RQ-05: dois pedidos simultâneos: um é criado e o outro recebe PEDIDO_RETIRADA_PENDENTE")
    void doisPedidosSimultaneos() throws Exception {
        List<Resultado> resultados = corrida(this::pedir, this::pedir);

        umSoVenceu(resultados, "PEDIDO_RETIRADA_PENDENTE");
        assertThat(contarPedidosDeRetirada()).isEqualTo(1);
        assertThat(situacaoDaParticipacao()).isEqualTo("ATIVO");
    }

    @RepeatedTest(REPETICOES)
    @DisplayName("T141 RQ-05: efetivar o mesmo pedido duas vezes: uma retirada e SOLICITACAO_JA_RESPONDIDA na outra")
    void efetivarDuasVezes() throws Exception {
        UUID pedido = cenario.novaSolicitacao(participacao, "RETIRADA", null, "PENDENTE");

        List<Resultado> resultados = corrida(() -> efetivar(pedido), () -> efetivar(pedido));

        umSoVenceu(resultados, "SOLICITACAO_JA_RESPONDIDA");
        assertThat(contarRetiradas()).isEqualTo(1);
        assertThat(situacaoDaParticipacao()).isEqualTo("RETIRADO");
        assertThat(situacaoDaSolicitacao(pedido)).isEqualTo("ATENDIDA");
    }

    @RepeatedTest(REPETICOES)
    @DisplayName("T141 RQ-05: efetivar contra a retirada direta: uma só retirada, o perdedor recebe 409 da regra")
    void efetivarContraRetiradaDireta() throws Exception {
        UUID pedido = cenario.novaSolicitacao(participacao, "RETIRADA", null, "PENDENTE");
        UUID reagendamento = cenario.novaSolicitacao(participacao, "REAGENDAMENTO", visita, "PENDENTE");

        List<Resultado> resultados = corrida(() -> efetivar(pedido), this::retirarDireto);

        assertThat(resultados.stream().filter(Resultado::deuCerto).count()).as("vencedores").isEqualTo(1);
        Resultado perdedor = resultados.stream().filter(r -> !r.deuCerto()).findFirst().orElseThrow();
        // quem chega depois encontra a participação retirada ou o pedido já atendido pela retirada direta
        assertThat(perdedor.codigo()).isIn("PARTICIPANTE_JA_RETIRADO", "SOLICITACAO_JA_RESPONDIDA");
        assertThat(contarRetiradas()).isEqualTo(1);
        assertThat(situacaoDaParticipacao()).isEqualTo("RETIRADO");
        assertThat(situacaoDaSolicitacao(pedido)).isEqualTo("ATENDIDA");
        assertThat(situacaoDaSolicitacao(reagendamento)).isEqualTo("RECUSADA");
    }

    @RepeatedTest(REPETICOES)
    @DisplayName("T141 RQ-05: efetivar contra o desfecho de visita com reagendamento pendente: sem 500, sem impasse e sem estado misto")
    void efetivarContraDesfechoComReagendamentoPendente() throws Exception {
        UUID pedido = cenario.novaSolicitacao(participacao, "RETIRADA", null, "PENDENTE");
        UUID reagendamento = cenario.novaSolicitacao(participacao, "REAGENDAMENTO", visita, "PENDENTE");

        List<Resultado> resultados = corrida(() -> efetivar(pedido), this::cancelarVisita);

        // a efetivação sempre vence; o desfecho pode ter vencido antes (visita CANCELADA) ou ser recusado depois
        assertThat(resultados.get(0).erro()).as("efetivação").isNull();
        if (!resultados.get(1).deuCerto()) {
            assertThat(resultados.get(1).erro()).as("desfecho perdedor").isInstanceOfAny(ConflitoRegraException.class,
                    ValidacaoRegraException.class);
        }
        assertThat(situacaoDaParticipacao()).isEqualTo("RETIRADO");
        assertThat(contarRetiradas()).isEqualTo(1);
        assertThat(situacaoDaSolicitacao(pedido)).isEqualTo("ATENDIDA");
        assertThat(situacaoDaSolicitacao(reagendamento)).as("nenhum reagendamento fica pendente").isEqualTo("RECUSADA");
        assertThat(cenario.linhaDaVisita(visita).get("situacao")).isEqualTo("CANCELADA");
    }
}
