package UEPB.ESWII.ClinicalStudyPB;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import UEPB.ESWII.ClinicalStudyPB.controller.dto.RelatorioEstudoResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RelatorioEstudoResponse.Acompanhamento;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RelatorioEstudoResponse.Cabecalho;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RelatorioEstudoResponse.CriterioDeInelegibilidade;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RelatorioEstudoResponse.PedidosDoRelatorio;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RelatorioEstudoResponse.Recrutamento;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RelatorioEstudoResponse.RetiradaDoRelatorio;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RelatorioEstudoResponse.SituacoesDePedido;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RelatorioEstudoResponse.TotaisDeVisitas;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RelatorioEstudoResponse.VisitaDoRelatorio;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.SolicitanteRetirada;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.StatusEstudo;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.TipoCriterio;
import UEPB.ESWII.ClinicalStudyPB.service.ExportadorCsv;
import UEPB.ESWII.ClinicalStudyPB.service.ExportadorCsv.Tipo;

/** T152 (RF22): bytes, colunas, escape, proteção de fórmula, datas, taxa nula, arquivo sem dados e nome do arquivo. */
class ExportadorCsvTest {

    private static final UUID ESTUDO = UUID.fromString("d7300000-0000-4000-8000-000000002601");
    private static final OffsetDateTime GERADO_EM = OffsetDateTime.of(2026, 12, 3, 9, 5, 0, 0, ZoneOffset.ofHours(-3));

    private final ExportadorCsv exportador = new ExportadorCsv();

    // ---------------------------------------------------------------------------------------------------------------
    // Montagem
    // ---------------------------------------------------------------------------------------------------------------

    private static Cabecalho cabecalho(String titulo, LocalDate de, LocalDate ate) {
        return new Cabecalho(ESTUDO, titulo, StatusEstudo.EXECUCAO, "Pesquisador Demo", LocalDate.of(2026, 11, 1),
                LocalDate.of(2027, 5, 1), de, ate, "Coordenador Demo", GERADO_EM,
                RelatorioEstudoResponse.AVISO_DADOS_FICTICIOS);
    }

    private static RelatorioEstudoResponse relatorio(Cabecalho cabecalho, Recrutamento recrutamento,
            Acompanhamento acompanhamento) {
        return new RelatorioEstudoResponse(cabecalho, recrutamento, acompanhamento);
    }

    private static Recrutamento recrutamentoComCriterios(List<CriterioDeInelegibilidade> criterios) {
        return new Recrutamento(5, 4, 3, 2, 1, criterios);
    }

    private static Acompanhamento acompanhamento(List<VisitaDoRelatorio> visitas, TotaisDeVisitas totais,
            Integer taxa, List<RetiradaDoRelatorio> retiradas) {
        return new Acompanhamento(visitas, totais, taxa, retiradas, new PedidosDoRelatorio(
                new SituacoesDePedido(2, 0, 1), new SituacoesDePedido(1, 1, 0)));
    }

    private static RelatorioEstudoResponse completo() {
        return relatorio(cabecalho("Demo - Solicitações do participante", null, null),
                recrutamentoComCriterios(List.of(
                        new CriterioDeInelegibilidade(UUID.randomUUID(), "Idade", TipoCriterio.INCLUSAO, 3),
                        new CriterioDeInelegibilidade(UUID.randomUUID(), "Gestante", TipoCriterio.EXCLUSAO, 1))),
                acompanhamento(
                        List.of(new VisitaDoRelatorio(UUID.randomUUID(), "Triagem", 1, 2, 1, 0, 0, 1, 0),
                                new VisitaDoRelatorio(UUID.randomUUID(), "Retorno", 11, 0, 0, 1, 2, 0, 1)),
                        new TotaisDeVisitas(2, 1, 1, 2, 1, 1), 67,
                        List.of(new RetiradaDoRelatorio("CAND-005", LocalDate.of(2026, 11, 28), "Mudança de cidade",
                                SolicitanteRetirada.PARTICIPANTE))));
    }

    private static String texto(byte[] bytes) {
        return new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8);
    }

    private static List<String> linhas(byte[] bytes) {
        return Arrays.asList(texto(bytes).split("\r\n", -1));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Formato
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T152 RQ-01: começa com o BOM UTF-8, usa ; e termina cada linha em \\r\\n (sem \\n solto)")
    void bomSeparadorEFimDeLinha() {
        for (byte[] arquivo : List.of(exportador.recrutamento(completo()), exportador.acompanhamento(completo()))) {
            assertThat(arquivo[0]).isEqualTo((byte) 0xEF);
            assertThat(arquivo[1]).isEqualTo((byte) 0xBB);
            assertThat(arquivo[2]).isEqualTo((byte) 0xBF);
            String texto = texto(arquivo);
            assertThat(texto).endsWith("\r\n").contains(";");
            assertThat(texto.replace("\r\n", "")).doesNotContain("\n").doesNotContain("\r");
            // só um BOM: o texto decodificado não repete o caractere U+FEFF
            assertThat(texto).doesNotContain("\uFEFF");
        }
    }

    @Test
    @DisplayName("T152 RQ-02/03: abertura com aviso, estudo, período, quem gerou e quando; depois linha em branco")
    void blocoDeAbertura() {
        List<String> linhas = linhas(exportador.recrutamento(completo()));

        assertThat(linhas.subList(0, 7)).containsExactly(
                "Dados fictícios, gerados para fins acadêmicos.",
                "Estudo;Demo - Solicitações do participante",
                "Período;Estudo inteiro",
                "Gerado por;Coordenador Demo",
                "Gerado em;03/12/2026 09:05",
                "",
                "seção;item;quantidade");
        assertThat(linhas(exportador.acompanhamento(completo())).subList(0, 6))
                .isEqualTo(linhas.subList(0, 6));
    }

    @Test
    @DisplayName("T152 RQ-03: o período sai com datas dd/mm/aaaa nas quatro formas")
    void periodoEmTodasAsFormas() {
        assertThat(periodo(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30))).isEqualTo("01/11/2026 a 30/11/2026");
        assertThat(periodo(LocalDate.of(2026, 11, 1), null)).isEqualTo("a partir de 01/11/2026");
        assertThat(periodo(null, LocalDate.of(2026, 11, 30))).isEqualTo("até 30/11/2026");
        assertThat(periodo(null, null)).isEqualTo("Estudo inteiro");
    }

    private String periodo(LocalDate de, LocalDate ate) {
        var r = relatorio(cabecalho("Estudo", de, ate), recrutamentoComCriterios(List.of()),
                acompanhamento(List.of(), new TotaisDeVisitas(0, 0, 0, 0, 0, 0), null, List.of()));
        return linhas(exportador.recrutamento(r)).get(2).substring("Período;".length());
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Recrutamento
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T152 RQ-03: recrutamento com funil e critérios, com acentos preservados em UTF-8")
    void recrutamento() {
        List<String> linhas = linhas(exportador.recrutamento(completo()));

        assertThat(linhas.subList(6, linhas.size())).containsExactly(
                "seção;item;quantidade",
                "Funil;Cadastrados;5",
                "Funil;Avaliados;4",
                "Funil;Elegíveis;3",
                "Funil;Com consentimento;2",
                "Funil;Incluídos;1",
                "Critérios de inelegibilidade;Idade (Inclusão);3",
                "Critérios de inelegibilidade;Gestante (Exclusão);1",
                "");
    }

    @Test
    @DisplayName("T152: recrutamento sem critérios mantém o funil e não tem linha de critério")
    void recrutamentoSemCriterios() {
        var r = relatorio(cabecalho("Estudo", null, null), new Recrutamento(0, 0, 0, 0, 0, List.of()),
                acompanhamento(List.of(), new TotaisDeVisitas(0, 0, 0, 0, 0, 0), null, List.of()));

        assertThat(texto(exportador.recrutamento(r))).contains("Funil;Incluídos;0")
                .doesNotContain("Critérios de inelegibilidade");
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Acompanhamento
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T152 RQ-03/07: acompanhamento em quatro blocos, com Total, taxa, retiradas em português e pedidos")
    void acompanhamento() {
        List<String> linhas = linhas(exportador.acompanhamento(completo()));

        assertThat(linhas.subList(5, linhas.size())).containsExactly(
                "",
                "visita;realizadas;ausentes;canceladas;pendentes;atrasadas;não agendadas",
                "Triagem;2;1;0;0;1;0",
                "Retorno;0;0;1;2;0;1",
                "Total;2;1;1;2;1;1",
                "",
                "indicador;valor",
                "Taxa de comparecimento;67%",
                "",
                "participante;data da retirada;motivo;solicitante",
                "CAND-005;28/11/2026;Mudança de cidade;Participante",
                "",
                "tipo;pendentes;atendidos;recusados",
                "Reagendamento;2;0;1",
                "Retirada;1;1;0",
                "");
    }

    @Test
    @DisplayName("T152 RQ-07: taxa nula aparece como —; zero aparece como 0%")
    void taxaNulaEZero() {
        assertThat(taxa(null)).isEqualTo("Taxa de comparecimento;—");
        assertThat(taxa(0)).isEqualTo("Taxa de comparecimento;0%");
        assertThat(taxa(100)).isEqualTo("Taxa de comparecimento;100%");
    }

    private String taxa(Integer valor) {
        var r = relatorio(cabecalho("Estudo", null, null), recrutamentoComCriterios(List.of()),
                acompanhamento(List.of(), new TotaisDeVisitas(0, 0, 0, 0, 0, 0), valor, List.of()));
        return linhas(exportador.acompanhamento(r)).stream().filter(l -> l.startsWith("Taxa")).findFirst()
                .orElseThrow();
    }

    @Test
    @DisplayName("T152: arquivo sem dados mantém cabeçalhos e a linha Total, sem linhas de dados nos blocos vazios")
    void arquivoSemDados() {
        var vazio = relatorio(cabecalho("Estudo vazio", null, null), new Recrutamento(0, 0, 0, 0, 0, List.of()),
                new Acompanhamento(List.of(), new TotaisDeVisitas(0, 0, 0, 0, 0, 0), null, List.of(),
                        new PedidosDoRelatorio(new SituacoesDePedido(0, 0, 0), new SituacoesDePedido(0, 0, 0))));

        List<String> linhas = linhas(exportador.acompanhamento(vazio));

        assertThat(linhas.subList(5, linhas.size())).containsExactly(
                "",
                "visita;realizadas;ausentes;canceladas;pendentes;atrasadas;não agendadas",
                "Total;0;0;0;0;0;0",
                "",
                "indicador;valor",
                "Taxa de comparecimento;—",
                "",
                "participante;data da retirada;motivo;solicitante",
                "",
                "tipo;pendentes;atendidos;recusados",
                "Reagendamento;0;0;0",
                "Retirada;0;0;0",
                "");
    }

    @Test
    @DisplayName("T152: o solicitante sai em português nos três casos")
    void solicitanteEmPortugues() {
        var retiradas = List.of(
                new RetiradaDoRelatorio("CAND-001", LocalDate.of(2026, 1, 2), "a", SolicitanteRetirada.PARTICIPANTE),
                new RetiradaDoRelatorio("CAND-002", LocalDate.of(2026, 1, 3), "b", SolicitanteRetirada.PESQUISADOR),
                new RetiradaDoRelatorio("CAND-003", LocalDate.of(2026, 1, 4), "c", SolicitanteRetirada.COORDENACAO));
        var r = relatorio(cabecalho("Estudo", null, null), recrutamentoComCriterios(List.of()),
                acompanhamento(List.of(), new TotaisDeVisitas(0, 0, 0, 0, 0, 0), null, retiradas));

        assertThat(texto(exportador.acompanhamento(r))).contains("CAND-001;02/01/2026;a;Participante",
                "CAND-002;03/01/2026;b;Pesquisador", "CAND-003;04/01/2026;c;Coordenação");
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Escape e fórmula
    // ---------------------------------------------------------------------------------------------------------------

    private String motivo(String motivo) {
        var r = relatorio(cabecalho("Estudo", null, null), recrutamentoComCriterios(List.of()),
                acompanhamento(List.of(), new TotaisDeVisitas(0, 0, 0, 0, 0, 0), null,
                        List.of(new RetiradaDoRelatorio("CAND-001", LocalDate.of(2026, 1, 2), motivo,
                                SolicitanteRetirada.PESQUISADOR))));
        String texto = texto(exportador.acompanhamento(r));
        int inicio = texto.indexOf("CAND-001;02/01/2026;") + "CAND-001;02/01/2026;".length();
        return texto.substring(inicio, texto.indexOf(";Pesquisador", inicio));
    }

    @Test
    @DisplayName("T152 RQ-04: campo com ;, aspas ou quebra de linha vai entre aspas, e as aspas são duplicadas")
    void escapeDeCampos() {
        assertThat(motivo("a;b")).isEqualTo("\"a;b\"");
        assertThat(motivo("disse \"não\"")).isEqualTo("\"disse \"\"não\"\"\"");
        assertThat(motivo("linha 1\nlinha 2")).isEqualTo("\"linha 1\nlinha 2\"");
        assertThat(motivo("linha 1\r\nlinha 2")).isEqualTo("\"linha 1\r\nlinha 2\"");
        assertThat(motivo("sem nada de especial")).isEqualTo("sem nada de especial");
    }

    @Test
    @DisplayName("T152 RQ-05: texto iniciado por =, +, -, @, tabulação ou retorno recebe ' antes")
    void protecaoContraFormula() {
        assertThat(motivo("=SOMA(A1;A2)")).isEqualTo("\"'=SOMA(A1;A2)\"");
        assertThat(motivo("=1+1")).isEqualTo("'=1+1");
        assertThat(motivo("+55 83")).isEqualTo("'+55 83");
        assertThat(motivo("-2")).isEqualTo("'-2");
        assertThat(motivo("@usuario")).isEqualTo("'@usuario");
        assertThat(motivo("\tabc")).isEqualTo("'\tabc");
        // só o primeiro caractere conta: um = no meio não muda nada
        assertThat(motivo("a=b")).isEqualTo("a=b");
    }

    @Test
    @DisplayName("T152 RQ-05: o título do estudo e o nome de quem gerou também são protegidos; números e datas, não")
    void protecaoNoCabecalhoENuncaEmNumeros() {
        var cab = new Cabecalho(ESTUDO, "=cmd|' /C calc'!A0", StatusEstudo.EXECUCAO, "R", LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 2, 1), null, null, "+quem", GERADO_EM,
                RelatorioEstudoResponse.AVISO_DADOS_FICTICIOS);
        var r = relatorio(cab, new Recrutamento(0, 0, 0, 0, 0, List.of()),
                acompanhamento(List.of(), new TotaisDeVisitas(0, 0, 0, 0, 0, 0), null, List.of()));

        List<String> linhas = linhas(exportador.recrutamento(r));

        assertThat(linhas.get(1)).isEqualTo("Estudo;'=cmd|' /C calc'!A0");
        assertThat(linhas.get(3)).isEqualTo("Gerado por;'+quem");
        assertThat(linhas.get(4)).isEqualTo("Gerado em;03/12/2026 09:05");
        assertThat(linhas.get(7)).isEqualTo("Funil;Cadastrados;0");
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Nome do arquivo e privacidade
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T152 RQ-06: nome do arquivo com o tipo, os 8 primeiros caracteres do id e a data da geração")
    void nomeDoArquivo() {
        assertThat(exportador.nomeDoArquivo(Tipo.RECRUTAMENTO, completo()))
                .isEqualTo("relatorio-recrutamento-d7300000-2026-12-03.csv");
        assertThat(exportador.nomeDoArquivo(Tipo.ACOMPANHAMENTO, completo()))
                .isEqualTo("relatorio-acompanhamento-d7300000-2026-12-03.csv");
    }

    @Test
    @DisplayName("T150 RQ-07: nenhum CSV traz o nome do participante, só o código")
    void semNomeDeParticipante() {
        String tudo = texto(exportador.recrutamento(completo())) + texto(exportador.acompanhamento(completo()));

        assertThat(tudo).contains("CAND-005").doesNotContain("nomeFicticio").doesNotContain("Pessoa");
    }
}
