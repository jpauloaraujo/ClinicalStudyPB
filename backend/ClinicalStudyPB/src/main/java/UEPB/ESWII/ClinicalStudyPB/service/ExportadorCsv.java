package UEPB.ESWII.ClinicalStudyPB.service;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;

import UEPB.ESWII.ClinicalStudyPB.controller.dto.RelatorioEstudoResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RelatorioEstudoResponse.Cabecalho;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RelatorioEstudoResponse.SituacoesDePedido;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RelatorioEstudoResponse.TotaisDeVisitas;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.SolicitanteRetirada;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.TipoCriterio;

/**
 * Escreve os dois CSV do relatório (RF22, T152), no formato que o Excel em português abre sem ajustes. As colunas e a
 * ordem dos blocos são as da seção 6 de {@code docs/sprint4/conteudo-do-relatorio.md} (T150).
 *
 * <ul>
 * <li>UTF-8 <b>com BOM</b> ({@code EF BB BF}), separador {@code ;} e fim de linha {@code \r\n} (RQ-T152-01);</li>
 * <li>primeira linha com o aviso de dados fictícios; depois estudo, período, quem gerou e quando, uma linha em branco e a
 * tabela (RQ-T152-02);</li>
 * <li>cabeçalhos em português, datas {@code dd/mm/aaaa} e data e hora {@code dd/mm/aaaa HH:mm} (RQ-T152-03);</li>
 * <li>campo com {@code ;}, aspas ou quebra de linha vai entre aspas, com as aspas duplicadas (RQ-T152-04);</li>
 * <li>campo de <b>texto</b> que começa com {@code =}, {@code +}, {@code -}, {@code @}, tabulação ou retorno recebe um
 * {@code '} antes, para o Excel não executar um motivo livre como fórmula (RQ-T152-05, ajuste 22);</li>
 * <li>taxa de comparecimento nula aparece como "—" (RQ-T152-07).</li>
 * </ul>
 *
 * <p>Sem estado e sem biblioteca externa (RQ-T152-08). Nunca escreve o nome do participante: o DTO só traz o código.</p>
 */
@Service
public class ExportadorCsv {

    /** Qual dos dois arquivos; o texto é o que entra no nome do arquivo. */
    public enum Tipo {
        RECRUTAMENTO("recrutamento"), ACOMPANHAMENTO("acompanhamento");

        private final String nome;

        Tipo(String nome) {
            this.nome = nome;
        }

        public String nome() {
            return nome;
        }
    }

    static final byte[] BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
    static final String SEPARADOR = ";";
    static final String FIM_DE_LINHA = "\r\n";
    static final String SEM_VALOR = "—";

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATA_E_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final String PREFIXOS_DE_FORMULA = "=+-@\t\r";

    /** CSV do recrutamento: {@code seção; item; quantidade} (funil e critérios de inelegibilidade). */
    public byte[] recrutamento(RelatorioEstudoResponse relatorio) {
        Saida saida = abertura(relatorio.cabecalho());
        saida.linha("seção", "item", "quantidade");
        var r = relatorio.recrutamento();
        saida.linha("Funil", "Cadastrados", numero(r.cadastrados()));
        saida.linha("Funil", "Avaliados", numero(r.avaliados()));
        saida.linha("Funil", "Elegíveis", numero(r.elegiveis()));
        saida.linha("Funil", "Com consentimento", numero(r.comConsentimento()));
        saida.linha("Funil", "Incluídos", numero(r.incluidos()));
        r.criteriosDeInelegibilidade().forEach(criterio -> saida.linha("Critérios de inelegibilidade",
                texto(criterio.titulo() + " (" + rotulo(criterio.tipo()) + ")"), numero(criterio.quantidade())));
        return saida.bytes();
    }

    /**
     * CSV do acompanhamento, em quatro blocos separados por uma linha em branco: visitas (com a linha {@code Total}),
     * comparecimento, retiradas e pedidos. Um bloco sem linhas mantém o cabeçalho.
     */
    public byte[] acompanhamento(RelatorioEstudoResponse relatorio) {
        Saida saida = abertura(relatorio.cabecalho());
        var a = relatorio.acompanhamento();

        saida.linha("visita", "realizadas", "ausentes", "canceladas", "pendentes", "atrasadas", "não agendadas");
        a.visitas().forEach(v -> saida.linha(texto(v.nome()), numero(v.realizadas()), numero(v.ausentes()),
                numero(v.canceladas()), numero(v.pendentes()), numero(v.atrasadas()), numero(v.naoAgendadas())));
        TotaisDeVisitas t = a.totais();
        saida.linha("Total", numero(t.realizadas()), numero(t.ausentes()), numero(t.canceladas()),
                numero(t.pendentes()), numero(t.atrasadas()), numero(t.naoAgendadas()));

        saida.emBranco();
        saida.linha("indicador", "valor");
        saida.linha("Taxa de comparecimento",
                a.taxaComparecimento() == null ? SEM_VALOR : a.taxaComparecimento() + "%");

        saida.emBranco();
        saida.linha("participante", "data da retirada", "motivo", "solicitante");
        a.retiradas().forEach(r -> saida.linha(texto(r.participanteCodigo()), data(r.dataRetirada()),
                texto(r.motivo()), rotulo(r.solicitante())));

        saida.emBranco();
        saida.linha("tipo", "pendentes", "atendidos", "recusados");
        linhaDePedido(saida, "Reagendamento", a.pedidos().reagendamento());
        linhaDePedido(saida, "Retirada", a.pedidos().retirada());
        return saida.bytes();
    }

    /**
     * Nome do arquivo (ajuste 11): {@code relatorio-<tipo>-<8 primeiros caracteres do id do estudo>-<aaaa-mm-dd>.csv},
     * com a data da geração do relatório.
     */
    public String nomeDoArquivo(Tipo tipo, RelatorioEstudoResponse relatorio) {
        Cabecalho cabecalho = relatorio.cabecalho();
        return "relatorio-" + tipo.nome() + "-" + cabecalho.estudoId().toString().substring(0, 8) + "-"
                + cabecalho.geradoEm().toLocalDate() + ".csv";
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** Aviso, estudo, período, quem gerou e quando, e a linha em branco antes da tabela (RQ-T152-02). */
    private static Saida abertura(Cabecalho c) {
        Saida saida = new Saida();
        saida.linha(texto(c.aviso()));
        saida.linha("Estudo", texto(c.titulo()));
        saida.linha("Período", periodo(c.periodoDe(), c.periodoAte()));
        saida.linha("Gerado por", texto(c.geradoPor()));
        saida.linha("Gerado em", dataEHora(c.geradoEm()));
        saida.emBranco();
        return saida;
    }

    private static String periodo(LocalDate de, LocalDate ate) {
        if (de != null && ate != null) {
            return data(de) + " a " + data(ate);
        }
        if (de != null) {
            return "a partir de " + data(de);
        }
        return ate != null ? "até " + data(ate) : "Estudo inteiro";
    }

    private static void linhaDePedido(Saida saida, String tipo, SituacoesDePedido s) {
        saida.linha(tipo, numero(s.pendentes()), numero(s.atendidos()), numero(s.recusados()));
    }

    private static String rotulo(TipoCriterio tipo) {
        return tipo == TipoCriterio.INCLUSAO ? "Inclusão" : "Exclusão";
    }

    private static String rotulo(SolicitanteRetirada solicitante) {
        return switch (solicitante) {
            case PARTICIPANTE -> "Participante";
            case PESQUISADOR -> "Pesquisador";
            case COORDENACAO -> "Coordenação";
        };
    }

    private static String data(LocalDate data) {
        return data.format(DATA);
    }

    private static String dataEHora(OffsetDateTime momento) {
        return momento.format(DATA_E_HORA);
    }

    private static String numero(long valor) {
        return Long.toString(valor);
    }

    /**
     * Protege um campo de <b>texto</b> contra injeção de fórmula: se começa com {@code =}, {@code +}, {@code -},
     * {@code @}, tabulação ou retorno, recebe um {@code '} antes (RQ-T152-05). Números e datas não passam por aqui.
     */
    static String texto(String valor) {
        if (valor != null && !valor.isEmpty() && PREFIXOS_DE_FORMULA.indexOf(valor.charAt(0)) >= 0) {
            return "'" + valor;
        }
        return valor == null ? "" : valor;
    }

    /** Cerca de aspas o campo com separador, aspas ou quebra de linha, duplicando as aspas (RQ-T152-04). */
    static String escapar(String campo) {
        boolean precisa = campo.contains(SEPARADOR) || campo.contains("\"") || campo.contains("\n")
                || campo.contains("\r");
        return precisa ? "\"" + campo.replace("\"", "\"\"") + "\"" : campo;
    }

    /** Acumula as linhas e produz os bytes finais, com o BOM no começo. */
    private static final class Saida {

        private final List<String> linhas = new ArrayList<>();

        void linha(String... campos) {
            StringBuilder linha = new StringBuilder();
            for (int i = 0; i < campos.length; i++) {
                if (i > 0) {
                    linha.append(SEPARADOR);
                }
                linha.append(escapar(campos[i]));
            }
            linhas.add(linha.toString());
        }

        void emBranco() {
            linhas.add("");
        }

        byte[] bytes() {
            byte[] corpo = String.join(FIM_DE_LINHA, linhas).concat(FIM_DE_LINHA).getBytes(StandardCharsets.UTF_8);
            byte[] arquivo = new byte[BOM.length + corpo.length];
            System.arraycopy(BOM, 0, arquivo, 0, BOM.length);
            System.arraycopy(corpo, 0, arquivo, BOM.length, corpo.length);
            return arquivo;
        }
    }
}
