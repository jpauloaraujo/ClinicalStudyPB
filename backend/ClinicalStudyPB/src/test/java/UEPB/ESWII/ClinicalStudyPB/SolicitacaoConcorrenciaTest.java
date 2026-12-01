package UEPB.ESWII.ClinicalStudyPB;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.LocalDateTime;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import UEPB.ESWII.ClinicalStudyPB.service.ConflitoRegraException;
import UEPB.ESWII.ClinicalStudyPB.service.SolicitacaoParticipanteService;
import UEPB.ESWII.ClinicalStudyPB.service.ValidacaoRegraException;
import UEPB.ESWII.ClinicalStudyPB.support.CenarioSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.support.CenarioSolicitacao.Participacao;

/**
 * T124 (RQ-T124-05 a 07, D5): concorrência das ações do participante, com a disputa <b>determinística</b>.
 *
 * <p>Duas threads largando juntas podem passar sem nunca se cruzar, e o teste ficaria verde mesmo sem o bloqueio.
 * Por isso a maioria dos casos segue o roteiro:</p>
 * <ol>
 *   <li>a transação A (em uma thread própria) faz a ação, <b>segura o bloqueio</b> e espera um sinal antes do commit;</li>
 *   <li>a thread B chama o serviço e o teste confere que ela <b>não termina</b> em um intervalo curto (prova de que
 *       está esperando o bloqueio, e não de que passou direto);</li>
 *   <li>libera A e confere o resultado de B, que precisa ter lido o estado <b>novo</b>.</li>
 * </ol>
 * Sem {@code @Transactional} na classe: as transações são as reais e os dados saem no {@code @AfterEach}.
 */
@SpringBootTest
class SolicitacaoConcorrenciaTest {

    /** Quanto o teste espera para provar que B continua bloqueada; menor que o tempo limite de bloqueio do H2. */
    private static final long ESPERA_DE_B_MS = 300;
    private static final long LIMITE_S = 30;

    @Autowired
    private SolicitacaoParticipanteService servico;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private Clock clock;
    @Autowired
    private PlatformTransactionManager transacoes;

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

    private UUID usuario() {
        return participacao.conta().id();
    }

    /** Resultado de uma chamada: o valor devolvido ou o erro lançado. */
    private record Resultado(Object valor, Throwable erro) {
        String codigo() {
            Throwable t = erro;
            if (t instanceof ConflitoRegraException c) {
                return c.getCodigo();
            }
            if (t instanceof ValidacaoRegraException v) {
                return v.getCodigo();
            }
            return t == null ? null : t.getClass().getSimpleName() + ": " + t.getMessage();
        }
    }

    private Future<Resultado> emOutraThread(Callable<Object> acao) {
        return pool.submit(() -> {
            try {
                return new Resultado(acao.call(), null);
            } catch (Throwable t) {
                return new Resultado(null, t);
            }
        });
    }

    /**
     * Uma transação que faz {@code acao}, segura os bloqueios e só confirma quando {@link #liberar()} é chamado.
     * {@link #aguardarAteSegurar()} volta quando A já fez o trabalho e está segurando.
     */
    private final class TransacaoSegurando {
        private final CountDownLatch seguro = new CountDownLatch(1);
        private final CountDownLatch liberada = new CountDownLatch(1);
        private final Future<Resultado> futuro;

        TransacaoSegurando(Runnable acao) {
            TransactionTemplate modelo = new TransactionTemplate(transacoes);
            futuro = emOutraThread(() -> modelo.execute(status -> {
                acao.run();
                seguro.countDown();
                try {
                    liberada.await(LIMITE_S, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return null;
            }));
        }

        void aguardarAteSegurar() throws InterruptedException {
            assertThat(seguro.await(LIMITE_S, TimeUnit.SECONDS)).as("A fez o trabalho e está segurando").isTrue();
        }

        Resultado liberarEEsperar() throws Exception {
            liberada.countDown();
            return futuro.get(LIMITE_S, TimeUnit.SECONDS);
        }
    }

    /** Confere que B ainda não terminou: está esperando o bloqueio de A. */
    private static void bContinuaEsperando(Future<Resultado> b) throws InterruptedException, ExecutionException {
        try {
            b.get(ESPERA_DE_B_MS, TimeUnit.MILLISECONDS);
            throw new AssertionError("B terminou sem esperar o bloqueio de A: o bloqueio não está funcionando");
        } catch (TimeoutException esperado) {
            // é o esperado: B está bloqueada
        }
    }

    // ---------------------------------------------------------------------------------------------------------
    // CT-31: duas confirmações
    // ---------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T124 RQ-06 (CT-31): com A segurando o bloqueio, a segunda confirmação espera e recebe PRESENCA_JA_CONFIRMADA")
    void duasConfirmacoes() throws Exception {
        TransacaoSegurando a = new TransacaoSegurando(() -> servico.confirmarPresenca(usuario(), visita));
        a.aguardarAteSegurar();

        Future<Resultado> b = emOutraThread(() -> servico.confirmarPresenca(usuario(), visita));
        bContinuaEsperando(b);
        Resultado resultadoA = a.liberarEEsperar();
        Resultado resultadoB = b.get(LIMITE_S, TimeUnit.SECONDS);

        assertThat(resultadoA.erro()).as("A").isNull();
        // E não VISITA_ALTERADA_CONCORRENTEMENTE nem exceção de versão: B leu depois do bloqueio, com o estado novo
        assertThat(resultadoB.codigo()).as("B").isEqualTo("PRESENCA_JA_CONFIRMADA");
        assertThat(cenario.linhaDaVisita(visita).get("presenca_confirmada_em")).isNotNull();
    }

    @Test
    @DisplayName("T124 RQ-06 (CT-31): a confirmação que vence é a primeira; a hora gravada não é sobrescrita pela perdedora")
    void aHoraDaPrimeiraConfirmacaoPrevalece() throws Exception {
        TransacaoSegurando a = new TransacaoSegurando(() -> servico.confirmarPresenca(usuario(), visita));
        a.aguardarAteSegurar();
        Future<Resultado> b = emOutraThread(() -> servico.confirmarPresenca(usuario(), visita));
        bContinuaEsperando(b);
        a.liberarEEsperar();
        b.get(LIMITE_S, TimeUnit.SECONDS);
        Object hora = cenario.linhaDaVisita(visita).get("presenca_confirmada_em");
        Object versao = cenario.linhaDaVisita(visita).get("versao");

        assertThat(((Number) versao).longValue()).as("só uma escrita na visita").isEqualTo(1L);
        assertThat(hora).isNotNull();
    }

    // ---------------------------------------------------------------------------------------------------------
    // CT-32: dois pedidos
    // ---------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T124 RQ-07 (CT-32): com A segurando o bloqueio, o segundo pedido espera e recebe PEDIDO_REAGENDAMENTO_PENDENTE; uma linha só")
    void doisPedidos() throws Exception {
        TransacaoSegurando a = new TransacaoSegurando(
                () -> servico.pedirReagendamento(usuario(), visita, "Primeiro motivo", null));
        a.aguardarAteSegurar();

        Future<Resultado> b = emOutraThread(() -> servico.pedirReagendamento(usuario(), visita, "Segundo motivo", null));
        bContinuaEsperando(b);
        Resultado resultadoA = a.liberarEEsperar();
        Resultado resultadoB = b.get(LIMITE_S, TimeUnit.SECONDS);

        assertThat(resultadoA.erro()).as("A").isNull();
        assertThat(resultadoB.codigo()).as("B").isEqualTo("PEDIDO_REAGENDAMENTO_PENDENTE");
        assertThat(cenario.contarSolicitacoesDaVisita(visita)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT motivo FROM solicitacoes_participante WHERE visita_agendada_id = "
                + "CAST(? AS UUID)", String.class, visita.toString())).isEqualTo("Primeiro motivo");
    }

    // ---------------------------------------------------------------------------------------------------------
    // CT-33: desfecho (bloqueia só a visita)
    // ---------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T124 RQ-05 (CT-33): se A registra o desfecho (segura só a visita), a confirmação de B lê o estado novo: VISITA_NAO_ESTA_AGENDADA")
    void confirmacaoDepoisDeDesfecho() throws Exception {
        TransacaoSegurando a = new TransacaoSegurando(() -> jdbc.update(
                "UPDATE visitas_agendadas SET situacao = 'REALIZADA', data_hora_realizada = ?, versao = versao + 1 "
                        + "WHERE id = CAST(? AS UUID)", Timestamp.valueOf(LocalDateTime.now(clock).minusMinutes(1)),
                visita.toString()));
        a.aguardarAteSegurar();

        Future<Resultado> b = emOutraThread(() -> servico.confirmarPresenca(usuario(), visita));
        bContinuaEsperando(b);
        a.liberarEEsperar();
        Resultado resultadoB = b.get(LIMITE_S, TimeUnit.SECONDS);

        assertThat(resultadoB.codigo()).isEqualTo("VISITA_NAO_ESTA_AGENDADA");
        assertThat(cenario.linhaDaVisita(visita).get("presenca_confirmada_em")).isNull();
    }

    @Test
    @DisplayName("T124 RQ-05 (CT-33): o mesmo vale para o pedido de reagendamento depois do desfecho")
    void pedidoDepoisDeDesfecho() throws Exception {
        TransacaoSegurando a = new TransacaoSegurando(() -> jdbc.update(
                "UPDATE visitas_agendadas SET situacao = 'CANCELADA', motivo = 'Cancelada no teste', "
                        + "versao = versao + 1 WHERE id = CAST(? AS UUID)", visita.toString()));
        a.aguardarAteSegurar();

        Future<Resultado> b = emOutraThread(() -> servico.pedirReagendamento(usuario(), visita, "Motivo válido", null));
        bContinuaEsperando(b);
        a.liberarEEsperar();

        assertThat(b.get(LIMITE_S, TimeUnit.SECONDS).codigo()).isEqualTo("VISITA_NAO_ESTA_AGENDADA");
        assertThat(cenario.contarSolicitacoesDaVisita(visita)).isZero();
    }

    // ---------------------------------------------------------------------------------------------------------
    // CT-35: retirada (bloqueia a participação)
    // ---------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T124 RQ-05 (CT-35): se A retira o participante (segura a participação), B espera e recebe PARTICIPANTE_RETIRADO")
    void acaoDepoisDaRetirada() throws Exception {
        TransacaoSegurando a = new TransacaoSegurando(() -> {
            jdbc.queryForObject("SELECT id FROM participacoes WHERE id = CAST(? AS UUID) FOR UPDATE", UUID.class,
                    participacao.id().toString());
            jdbc.update("UPDATE participacoes SET situacao = 'RETIRADO' WHERE id = CAST(? AS UUID)",
                    participacao.id().toString());
        });
        a.aguardarAteSegurar();

        Future<Resultado> confirmar = emOutraThread(() -> servico.confirmarPresenca(usuario(), visita));
        Future<Resultado> pedir = emOutraThread(() -> servico.pedirReagendamento(usuario(), visita, "Motivo válido", null));
        bContinuaEsperando(confirmar);
        bContinuaEsperando(pedir);
        a.liberarEEsperar();

        assertThat(confirmar.get(LIMITE_S, TimeUnit.SECONDS).codigo()).isEqualTo("PARTICIPANTE_RETIRADO");
        assertThat(pedir.get(LIMITE_S, TimeUnit.SECONDS).codigo()).isEqualTo("PARTICIPANTE_RETIRADO");
        assertThat(cenario.linhaDaVisita(visita).get("presenca_confirmada_em")).isNull();
        assertThat(cenario.contarSolicitacoesDaParticipacao(participacao.id())).isZero();
    }

    // ---------------------------------------------------------------------------------------------------------
    // CT-36: o bloqueio é por participação
    // ---------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T124 RQ-05 (CT-36): o bloqueio é por participação; outro participante do mesmo estudo não espera")
    void outroParticipanteNaoEsperaOBloqueio() throws Exception {
        Participacao outra = cenario.novaParticipacao(
                jdbc.queryForObject("SELECT estudo_id FROM participacoes WHERE id = CAST(? AS UUID)", UUID.class,
                        participacao.id().toString()));
        UUID visitaDaOutra = cenario.novaVisita(outra, 4);
        TransacaoSegurando a = new TransacaoSegurando(() -> servico.confirmarPresenca(usuario(), visita));
        a.aguardarAteSegurar();

        Future<Resultado> b = emOutraThread(() -> servico.confirmarPresenca(outra.conta().id(), visitaDaOutra));
        Resultado resultadoB = b.get(5, TimeUnit.SECONDS); // termina enquanto A ainda segura o bloqueio dela

        assertThat(resultadoB.erro()).isNull();
        a.liberarEEsperar();
    }

    // ---------------------------------------------------------------------------------------------------------
    // CT-34: largada conjunta
    // ---------------------------------------------------------------------------------------------------------

    private List<Resultado> dispararJuntas(List<Callable<Object>> tarefas) throws Exception {
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Resultado>> futuros = new ArrayList<>();
        for (Callable<Object> tarefa : tarefas) {
            futuros.add(emOutraThread(() -> {
                largada.await();
                return tarefa.call();
            }));
        }
        largada.countDown();
        List<Resultado> resultados = new ArrayList<>();
        for (Future<Resultado> futuro : futuros) {
            resultados.add(futuro.get(LIMITE_S, TimeUnit.SECONDS));
        }
        return resultados;
    }

    @Test
    @DisplayName("T124 RQ-06 (CT-34): quatro confirmações simultâneas resultam em um sucesso e três PRESENCA_JA_CONFIRMADA")
    void confirmacoesSimultaneas() throws Exception {
        List<Resultado> resultados = dispararJuntas(List.of(
                () -> servico.confirmarPresenca(usuario(), visita), () -> servico.confirmarPresenca(usuario(), visita),
                () -> servico.confirmarPresenca(usuario(), visita), () -> servico.confirmarPresenca(usuario(), visita)));

        assertThat(resultados.stream().filter(r -> r.erro() == null)).hasSize(1);
        assertThat(resultados.stream().filter(r -> r.erro() != null).map(Resultado::codigo))
                .containsOnly("PRESENCA_JA_CONFIRMADA").hasSize(3);
        assertThat(((Number) cenario.linhaDaVisita(visita).get("versao")).longValue()).isEqualTo(1L);
    }

    @Test
    @DisplayName("T124 RQ-07 (CT-34): quatro pedidos simultâneos resultam em um sucesso, três PEDIDO_REAGENDAMENTO_PENDENTE e uma linha")
    void pedidosSimultaneos() throws Exception {
        List<Resultado> resultados = dispararJuntas(List.of(
                () -> servico.pedirReagendamento(usuario(), visita, "Motivo número um", null),
                () -> servico.pedirReagendamento(usuario(), visita, "Motivo número dois", null),
                () -> servico.pedirReagendamento(usuario(), visita, "Motivo número três", null),
                () -> servico.pedirReagendamento(usuario(), visita, "Motivo número quatro", null)));

        assertThat(resultados.stream().filter(r -> r.erro() == null)).hasSize(1);
        assertThat(resultados.stream().filter(r -> r.erro() != null).map(Resultado::codigo))
                .containsOnly("PEDIDO_REAGENDAMENTO_PENDENTE").hasSize(3);
        assertThat(cenario.contarSolicitacoesDaVisita(visita)).isEqualTo(1);
    }

    @Test
    @DisplayName("T124 RQ-06/07 (CT-34): confirmar e pedir ao mesmo tempo ambos funcionam (uma ação não impede a outra)")
    void confirmarEPedirSimultaneos() throws Exception {
        List<Resultado> resultados = dispararJuntas(List.of(
                () -> servico.confirmarPresenca(usuario(), visita),
                () -> servico.pedirReagendamento(usuario(), visita, "Motivo válido", null)));

        assertThat(resultados).allSatisfy(r -> assertThat(r.erro()).as(r.codigo()).isNull());
        assertThat(cenario.linhaDaVisita(visita).get("presenca_confirmada_em")).isNotNull();
        assertThat(cenario.contarSolicitacoesDaVisita(visita)).isEqualTo(1);
    }
}
