package UEPB.ESWII.ClinicalStudyPB.support;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.IntFunction;

import org.springframework.test.web.servlet.MvcResult;

/**
 * Dispara N chamadas ao mesmo tempo (largada por {@link CountDownLatch}) e devolve os resultados na ordem de
 * submissão. Os testes só afirmam resultados, nunca tempos (T127).
 */
public final class DisparoSimultaneo {

    private static final long LIMITE_S = 30;

    private DisparoSimultaneo() {
    }

    /** Resposta HTTP reduzida ao que os testes de concorrência comparam. */
    public record RespostaHttp(int status, String corpo) {
        public String codigo() {
            return corpo == null || corpo.isBlank() ? null
                    : com.jayway.jsonpath.JsonPath.<String>read(corpo, "$.codigo");
        }
    }

    /**
     * Roda {@code n} chamadas ao mesmo tempo. Uma exceção em uma chamada falha o teste (não é um resultado).
     *
     * @param chamada devolve a tarefa de índice {@code i}
     */
    public static <T> List<T> juntas(int n, IntFunction<Callable<T>> chamada) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(n);
        try {
            CountDownLatch prontas = new CountDownLatch(n);
            CountDownLatch largada = new CountDownLatch(1);
            List<Future<T>> futuros = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                Callable<T> tarefa = chamada.apply(i);
                futuros.add(pool.submit(() -> {
                    prontas.countDown();
                    largada.await();
                    return tarefa.call();
                }));
            }
            if (!prontas.await(LIMITE_S, TimeUnit.SECONDS)) {
                throw new IllegalStateException("As threads não ficaram prontas: o pool do teste é pequeno?");
            }
            largada.countDown();
            List<T> resultados = new ArrayList<>();
            for (Future<T> f : futuros) {
                resultados.add(f.get(LIMITE_S, TimeUnit.SECONDS));
            }
            return resultados;
        } finally {
            pool.shutdownNow();
        }
    }

    /** Converte o resultado do MockMvc sem lançar por causa do status. */
    public static RespostaHttp ler(org.springframework.test.web.servlet.ResultActions acoes) throws Exception {
        MvcResult r = acoes.andReturn();
        return new RespostaHttp(r.getResponse().getStatus(), r.getResponse().getContentAsString());
    }
}
