package UEPB.ESWII.ClinicalStudyPB.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import UEPB.ESWII.ClinicalStudyPB.controller.dto.ErroResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.PainelEstudoResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.ResumoDoEstudoResponse;
import UEPB.ESWII.ClinicalStudyPB.security.Permissoes;
import UEPB.ESWII.ClinicalStudyPB.service.PainelService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Endpoints do painel de indicadores (RF21; T145): o painel de um estudo (operação 10) e a visão geral de todos os
 * estudos para a página inicial (operação 11). Leitura para pesquisador e coordenador. As definições de cada número
 * estão em {@code docs/sprint4/indicadores-do-painel.md} e o cálculo, no {@link PainelService} (T144).
 */
@RestController
@Tag(name = "Painel",
        description = "RF21 — Indicadores consolidados dos estudos: painel de um estudo e visão geral; leitura para "
                + "pesquisador e coordenador")
public class PainelController {

    private final PainelService painelService;

    public PainelController(PainelService painelService) {
        this.painelService = painelService;
    }

    @GetMapping("/api/estudos/{estudoId}/painel")
    @PreAuthorize(Permissoes.LEITURA)
    @Operation(summary = "Consultar o painel de indicadores de um estudo",
            description = "Devolve os indicadores do estudo, todos calculados no mesmo instante (`geradoEm`). "
                    + "Candidatos: `total` e uma contagem para cada uma das seis situações. Participantes: `ativos`, "
                    + "`retirados`, `limite` e `vagasRestantes = max(0, limite - (ativos + retirados))`. Visitas: "
                    + "`realizadas`, `ausentes` e `canceladas` contam todas as participações; `pendentes` "
                    + "(`AGENDADA` a partir de `geradoEm`), `atrasadas` (`AGENDADA` antes de `geradoEm`), "
                    + "`naoAgendadas` e `presencasConfirmadasProximos7Dias` contam só participantes ativos. Pedidos: "
                    + "solicitações `PENDENTE` por tipo. Estudo sem dados devolve zeros. Erros: 400 "
                    + "`PARAMETRO_INVALIDO` se o id não é um UUID; 404 `RECURSO_NAO_ENCONTRADO` se o estudo não "
                    + "existe. Perfis: PESQUISADOR e COORDENADOR leem; ADMINISTRADOR e PARTICIPANTE recebem 403.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Indicadores do estudo"),
            @ApiResponse(responseCode = "400", description = "Id do estudo não é um UUID",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "401", description = "Token ausente ou inválido",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "403", description = "Perfil sem permissão",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "404", description = "Estudo não encontrado",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    })
    public PainelEstudoResponse painelDoEstudo(
            @Parameter(description = "UUID do estudo") @PathVariable UUID estudoId) {
        return painelService.doEstudo(estudoId);
    }

    @GetMapping("/api/paineis/estudos")
    @PreAuthorize(Permissoes.LEITURA)
    @Operation(summary = "Listar o resumo de todos os estudos para a página inicial",
            description = "Uma linha por estudo, com as mesmas definições do painel do estudo: `incluidos` (ativos + "
                    + "retirados), `limite`, `visitasAtrasadas` e `pedidosPendentes` (reagendamento + retirada). "
                    + "Ordem: `visitasAtrasadas + pedidosPendentes` decrescente e, no empate, título em ordem "
                    + "alfabética. Sem estudos, lista vazia. Perfis: PESQUISADOR e COORDENADOR leem; ADMINISTRADOR e "
                    + "PARTICIPANTE recebem 403.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Resumo dos estudos, do que tem mais pendências para o que tem menos"),
            @ApiResponse(responseCode = "401", description = "Token ausente ou inválido",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "403", description = "Perfil sem permissão",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    })
    public List<ResumoDoEstudoResponse> resumoDosEstudos() {
        return painelService.resumoDosEstudos();
    }
}
