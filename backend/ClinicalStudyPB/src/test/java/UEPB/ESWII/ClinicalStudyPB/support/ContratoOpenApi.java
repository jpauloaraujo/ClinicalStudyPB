package UEPB.ESWII.ClinicalStudyPB.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.springframework.test.web.servlet.MockMvc;
import org.yaml.snakeyaml.Yaml;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * T123: leitura de um contrato OpenAPI em YAML para os testes de contrato. Recebe o caminho do arquivo, então serve a
 * qualquer sprint. Resolve {@code $ref} local ({@code #/components/...}) e para outro arquivo
 * ({@code ./openapi-sprint3.yaml#/components/...}) e soma os campos de schemas compostos com {@code allOf}.
 */
public final class ContratoOpenApi {

    private static final Set<String> METODOS = Set.of("get", "post", "put", "delete", "patch");

    private final Path arquivo;
    private final Map<Path, Map<String, Object>> documentos = new HashMap<>();

    public ContratoOpenApi(Path arquivo) {
        this.arquivo = arquivo.toAbsolutePath().normalize();
    }

    /** Um nó do YAML junto do arquivo onde ele está escrito: é a base das referências que ele contém. */
    private record No(Path arquivo, Map<String, Object> valor) {
    }

    private Map<String, Object> documento(Path caminho) {
        return documentos.computeIfAbsent(caminho, c -> {
            try {
                return new Yaml().load(Files.readString(c, StandardCharsets.UTF_8));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> mapa(Object valor) {
        return (Map<String, Object>) valor;
    }

    /** A raiz do documento ({@code openapi}, {@code security}, {@code paths}, {@code components}). */
    public Map<String, Object> raiz() {
        return documento(arquivo);
    }

    private Map<String, Object> caminhos() {
        return mapa(documento(arquivo).get("paths"));
    }

    /** Operações no formato {@code "GET /api/..."}, o mesmo de {@link #operacoesDaApi(MockMvc)}. */
    public Set<String> operacoes() {
        Set<String> operacoes = new TreeSet<>();
        caminhos().forEach((caminho, metodos) -> mapa(metodos).keySet().stream().filter(METODOS::contains)
                .forEach(metodo -> operacoes.add(metodo.toUpperCase() + " " + caminho)));
        return operacoes;
    }

    public Map<String, Object> operacao(String assinatura) {
        int espaco = assinatura.indexOf(' ');
        Object caminho = caminhos().get(assinatura.substring(espaco + 1));
        Object operacao = caminho == null ? null : mapa(caminho).get(assinatura.substring(0, espaco).toLowerCase());
        if (operacao == null) {
            throw new AssertionError("o contrato " + arquivo.getFileName() + " não tem a operação " + assinatura);
        }
        return mapa(operacao);
    }

    /** Códigos HTTP declarados pela operação. */
    public Set<String> respostas(String assinatura) {
        Set<String> codigos = new TreeSet<>();
        // o YAML pode trazer o código como texto ('200') ou como número (200)
        ((Map<?, ?>) operacao(assinatura).get("responses")).keySet().forEach(c -> codigos.add(c.toString()));
        return codigos;
    }

    /** A resposta de um código HTTP, já sem o {@code $ref}. */
    public Map<String, Object> resposta(String assinatura, String codigo) {
        for (Map.Entry<?, ?> entrada : ((Map<?, ?>) operacao(assinatura).get("responses")).entrySet()) {
            if (entrada.getKey().toString().equals(codigo)) {
                return resolver(mapa(entrada.getValue()));
            }
        }
        throw new AssertionError(assinatura + " não declara a resposta " + codigo);
    }

    /** O nó, seguindo o {@code $ref} se houver. */
    public Map<String, Object> resolver(Map<String, Object> no) {
        return seguir(new No(arquivo, no)).valor();
    }

    private No seguir(No no) {
        Object referencia = no.valor().get("$ref");
        if (referencia == null) {
            return no;
        }
        String texto = referencia.toString();
        int cerquilha = texto.indexOf('#');
        String parteArquivo = cerquilha < 0 ? texto : texto.substring(0, cerquilha);
        Path destino = parteArquivo.isEmpty() ? no.arquivo() : no.arquivo().resolveSibling(parteArquivo).normalize();
        if (!Files.isRegularFile(destino)) {
            throw new AssertionError("$ref para arquivo inexistente: " + texto);
        }
        Object alvo = documento(destino);
        String ponteiro = cerquilha < 0 ? "" : texto.substring(cerquilha + 1);
        for (String parte : ponteiro.split("/")) {
            if (parte.isEmpty()) {
                continue;
            }
            alvo = alvo instanceof Map<?, ?> atual ? atual.get(parte.replace("~1", "/").replace("~0", "~")) : null;
        }
        if (!(alvo instanceof Map)) {
            throw new AssertionError("$ref que não resolve: " + texto);
        }
        return seguir(new No(destino, mapa(alvo)));
    }

    private No noDoSchema(String nome) {
        Object componentes = documento(arquivo).get("components");
        Object schema = mapa(mapa(componentes).get("schemas")).get(nome);
        if (schema == null) {
            throw new AssertionError("o contrato " + arquivo.getFileName() + " não tem o schema " + nome);
        }
        return new No(arquivo, mapa(schema));
    }

    /** O schema como está no arquivo, seguindo o {@code $ref} se ele for só uma referência. */
    public Map<String, Object> schema(String nome) {
        return seguir(noDoSchema(nome)).valor();
    }

    /** Todos os campos do schema, inclusive os herdados por {@code allOf}, na ordem do contrato. */
    public Map<String, Map<String, Object>> campos(String nome) {
        Map<String, Map<String, Object>> campos = new LinkedHashMap<>();
        for (No parte : partes(noDoSchema(nome))) {
            Object propriedades = parte.valor().get("properties");
            if (propriedades != null) {
                mapa(propriedades).forEach((campo, definicao) -> campos.put(campo, mapa(definicao)));
            }
        }
        return campos;
    }

    /** Todos os campos obrigatórios do schema, inclusive os herdados por {@code allOf}. */
    public Set<String> obrigatorios(String nome) {
        Set<String> obrigatorios = new LinkedHashSet<>();
        for (No parte : partes(noDoSchema(nome))) {
            if (parte.valor().get("required") instanceof List<?> lista) {
                lista.forEach(campo -> obrigatorios.add(campo.toString()));
            }
        }
        return obrigatorios;
    }

    private List<No> partes(No no) {
        No real = seguir(no);
        List<No> partes = new ArrayList<>();
        if (real.valor().get("allOf") instanceof List<?> composicao) {
            composicao.forEach(item -> partes.addAll(partes(new No(real.arquivo(), mapa(item)))));
        }
        partes.add(real);
        return partes;
    }

    /** Descrição de cada {@code $ref} do contrato (e dos arquivos que ele usa) que não resolve. */
    public List<String> referenciasQuebradas() {
        List<String> quebradas = new ArrayList<>();
        conferirReferencias(arquivo, documento(arquivo), new LinkedHashSet<>(), quebradas);
        return quebradas;
    }

    private void conferirReferencias(Path base, Object valor, Set<Object> visitados, List<String> quebradas) {
        if (valor instanceof List<?> lista) {
            lista.forEach(item -> conferirReferencias(base, item, visitados, quebradas));
            return;
        }
        if (!(valor instanceof Map<?, ?>)) {
            return;
        }
        Map<String, Object> no = mapa(valor);
        if (no.containsKey("$ref")) {
            // a chave inclui o arquivo: o mesmo texto de referência aponta para alvos diferentes em cada arquivo
            if (visitados.add(base + " " + no.get("$ref"))) {
                try {
                    No alvo = seguir(new No(base, no));
                    conferirReferencias(alvo.arquivo(), alvo.valor(), visitados, quebradas);
                } catch (AssertionError e) {
                    quebradas.add(e.getMessage());
                }
            }
            return;
        }
        no.values().forEach(filho -> conferirReferencias(base, filho, visitados, quebradas));
    }

    /** Operações publicadas pela aplicação em {@code /v3/api-docs}. */
    public static Set<String> operacoesDaApi(MockMvc mockMvc) throws Exception {
        String json = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode caminhos = new ObjectMapper().readTree(json).get("paths");
        Set<String> operacoes = new TreeSet<>();
        caminhos.fieldNames().forEachRemaining(caminho -> caminhos.get(caminho).fieldNames().forEachRemaining(metodo -> {
            if (METODOS.contains(metodo)) {
                operacoes.add(metodo.toUpperCase() + " " + caminho);
            }
        }));
        return operacoes;
    }
}
