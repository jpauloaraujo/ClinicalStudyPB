package UEPB.ESWII.ClinicalStudyPB.controller;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import UEPB.ESWII.ClinicalStudyPB.controller.dto.ErroResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RelatorioEstudoResponse;
import UEPB.ESWII.ClinicalStudyPB.security.Permissoes;
import UEPB.ESWII.ClinicalStudyPB.service.ExportadorCsv;
import UEPB.ESWII.ClinicalStudyPB.service.ExportadorCsv.Tipo;
import UEPB.ESWII.ClinicalStudyPB.service.RelatorioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Endpoints do relatório de recrutamento e acompanhamento (RF22; T153): o relatório em JSON (operação 12) e as duas
 * exportações em CSV (operações 13 e 14). Leitura para pesquisador e coordenador. O conteúdo e as fórmulas estão em
 * {@code docs/sprint4/conteudo-do-relatorio.md}, o cálculo no {@link RelatorioService} (T151) e a escrita dos arquivos
 * no {@link ExportadorCsv} (T152).
 *
 * <p>As rotas CSV <b>não</b> declaram {@code produces}: assim os erros (400, 403 e 404) continuam saindo em JSON, no
 * formato único da API, mesmo quando o cliente pede {@code text/csv}. O tipo do arquivo vai no cabeçalho
 * {@code Content-Type} da resposta de sucesso e no Swagger (RQ-T153-02 e 03).</p>
 */
@RestController
@Tag(name = "Relatório",
        description = "RF22 — Relatório simplificado de recrutamento e acompanhamento por estudo, em JSON e em CSV; "
                + "leitura para pesquisador e coordenador")
public class RelatorioController {

    private static final MediaType CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);

    private final RelatorioService relatorioService;
    private final ExportadorCsv exportadorCsv;

    public RelatorioController(RelatorioService relatorioService, ExportadorCsv exportadorCsv) {
        this.relatorioService = relatorioService;
        this.exportadorCsv = exportadorCsv;
    }

    @GetMapping("/api/estudos/{estudoId}/relatorio")
    @PreAuthorize(Permissoes.LEITURA)
    @Operation(operationId = "gerarRelatorioDoEstudo", summary = "Gerar o relatório de recrutamento e acompanhamento de um estudo",
            description = "Devolve o relatório simplificado do estudo (RF22) em JSON, gerado na hora: cabeçalho (estudo, "
                    + "estado, responsável, datas, período, quem gerou, quando e o aviso de dados fictícios), "
                    + "recrutamento (funil e critérios de inelegibilidade) e acompanhamento (visitas por visita "
                    + "prevista, totais, taxa de comparecimento, retiradas e pedidos). Parâmetros opcionais `de` e "
                    + "`ate` (`aaaa-mm-dd`, inclusivos): o período filtra cada número pela data do fato que ele conta "
                    + "(`docs/sprint4/conteudo-do-relatorio.md`). Sem eles, vale o estudo inteiro e os números são os do "
                    + "painel. Erros: 400 `PARAMETRO_INVALIDO` se uma data é malformada, se `de` é posterior a `ate` ou "
                    + "se o id não é um UUID; 404 `RECURSO_NAO_ENCONTRADO` se o estudo não existe. Perfis: PESQUISADOR "
                    + "e COORDENADOR leem; ADMINISTRADOR e PARTICIPANTE recebem 403. Nunca traz o nome do participante.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Relatório do estudo",
                    content = @Content(schema = @Schema(implementation = RelatorioEstudoResponse.class))),
            @ApiResponse(responseCode = "400", description = "Data malformada, `de` posterior a `ate` ou id que não é um UUID",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "401", description = "Token ausente ou inválido",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "403", description = "Perfil sem permissão",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "404", description = "Estudo não encontrado",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    })
    public RelatorioEstudoResponse relatorio(
            @Parameter(description = "UUID do estudo") @PathVariable UUID estudoId,
            @Parameter(description = "Início do período, inclusivo (`aaaa-mm-dd`)")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @Parameter(description = "Fim do período, inclusivo; o dia inteiro entra (`aaaa-mm-dd`)")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @AuthenticationPrincipal Jwt jwt) {
        return relatorioService.gerar(estudoId, de, ate, Autenticacao.idDe(jwt));
    }

    @GetMapping("/api/estudos/{estudoId}/relatorio/recrutamento.csv")
    @PreAuthorize(Permissoes.LEITURA)
    @Operation(operationId = "exportarRelatorioDeRecrutamento", summary = "Exportar o relatório de recrutamento em CSV",
            description = "Exporta a seção de recrutamento (funil e critérios de inelegibilidade) em `text/csv`: UTF-8 "
                    + "com BOM, separador `;`, fim de linha `\\r\\n`, aviso de dados fictícios na primeira linha e, "
                    + "depois, estudo, período, quem gerou e quando. Mesmos parâmetros e perfis do relatório em JSON. "
                    + "Erros, sempre em JSON, também nesta rota: 400 `PARAMETRO_INVALIDO` (data malformada, `de` "
                    + "posterior a `ate` ou id que não é um UUID) e 404 `RECURSO_NAO_ENCONTRADO` (estudo inexistente). O nome do arquivo vem em `Content-Disposition`: "
                    + "`relatorio-recrutamento-<8 primeiros caracteres do id do estudo>-<aaaa-mm-dd>.csv`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Arquivo CSV do relatório de recrutamento",
                    headers = @Header(name = HttpHeaders.CONTENT_DISPOSITION, description = "Nome do arquivo",
                            schema = @Schema(type = "string")),
                    content = @Content(mediaType = "text/csv", schema = @Schema(type = "string"))),
            @ApiResponse(responseCode = "400", description = "Data malformada, `de` posterior a `ate` ou id que não é um UUID",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "401", description = "Token ausente ou inválido",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "403", description = "Perfil sem permissão",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "404", description = "Estudo não encontrado",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErroResponse.class)))
    })
    public ResponseEntity<byte[]> recrutamentoCsv(
            @Parameter(description = "UUID do estudo") @PathVariable UUID estudoId,
            @Parameter(description = "Início do período, inclusivo (`aaaa-mm-dd`)")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @Parameter(description = "Fim do período, inclusivo; o dia inteiro entra (`aaaa-mm-dd`)")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @AuthenticationPrincipal Jwt jwt) {
        RelatorioEstudoResponse relatorio = relatorioService.gerar(estudoId, de, ate, Autenticacao.idDe(jwt));
        return arquivo(exportadorCsv.nomeDoArquivo(Tipo.RECRUTAMENTO, relatorio), exportadorCsv.recrutamento(relatorio));
    }

    @GetMapping("/api/estudos/{estudoId}/relatorio/acompanhamento.csv")
    @PreAuthorize(Permissoes.LEITURA)
    @Operation(operationId = "exportarRelatorioDeAcompanhamento", summary = "Exportar o relatório de acompanhamento em CSV",
            description = "Exporta a seção de acompanhamento (visitas com a linha `Total`, taxa de comparecimento, "
                    + "retiradas e pedidos) em `text/csv`, no mesmo formato do CSV de recrutamento. Mesmos parâmetros e "
                    + "perfis do relatório em JSON. Erros, sempre em JSON, também nesta rota: 400 `PARAMETRO_INVALIDO` "
                    + "(data malformada, `de` posterior a `ate` ou id que não é um UUID) e 404 "
                    + "`RECURSO_NAO_ENCONTRADO` (estudo inexistente). O nome do arquivo vem em `Content-Disposition`: `relatorio-acompanhamento-<8 primeiros caracteres do id do "
                    + "estudo>-<aaaa-mm-dd>.csv`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Arquivo CSV do relatório de acompanhamento",
                    headers = @Header(name = HttpHeaders.CONTENT_DISPOSITION, description = "Nome do arquivo",
                            schema = @Schema(type = "string")),
                    content = @Content(mediaType = "text/csv", schema = @Schema(type = "string"))),
            @ApiResponse(responseCode = "400", description = "Data malformada, `de` posterior a `ate` ou id que não é um UUID",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "401", description = "Token ausente ou inválido",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "403", description = "Perfil sem permissão",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "404", description = "Estudo não encontrado",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErroResponse.class)))
    })
    public ResponseEntity<byte[]> acompanhamentoCsv(
            @Parameter(description = "UUID do estudo") @PathVariable UUID estudoId,
            @Parameter(description = "Início do período, inclusivo (`aaaa-mm-dd`)")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @Parameter(description = "Fim do período, inclusivo; o dia inteiro entra (`aaaa-mm-dd`)")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @AuthenticationPrincipal Jwt jwt) {
        RelatorioEstudoResponse relatorio = relatorioService.gerar(estudoId, de, ate, Autenticacao.idDe(jwt));
        return arquivo(exportadorCsv.nomeDoArquivo(Tipo.ACOMPANHAMENTO, relatorio),
                exportadorCsv.acompanhamento(relatorio));
    }

    /** Resposta 200 de um CSV: tipo, nome do arquivo para download e os bytes (já com o BOM). */
    private static ResponseEntity<byte[]> arquivo(String nome, byte[] conteudo) {
        return ResponseEntity.ok()
                .contentType(CSV)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(nome).build().toString())
                .body(conteudo);
    }
}
