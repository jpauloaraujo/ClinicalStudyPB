package UEPB.ESWII.ClinicalStudyPB.controller;

import java.net.URI;
import java.time.Clock;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import UEPB.ESWII.ClinicalStudyPB.controller.dto.AtendimentoRequest;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.ContagemPendentesResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.EfetivacaoRetiradaRequest;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.ErroResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.PaginaResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RecusaRequest;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RetiradaResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.SolicitacaoResponse;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.TipoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.security.Permissoes;
import UEPB.ESWII.ClinicalStudyPB.service.AtendimentoSolicitacaoService;
import UEPB.ESWII.ClinicalStudyPB.service.RetiradaService.ResultadoRetirada;
import UEPB.ESWII.ClinicalStudyPB.service.SolicitacaoConsultaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Endpoints web das solicitações dos participantes (RF19/RF20; T131): listagem paginada e contagem de pendentes por
 * estudo (leitura para coordenador e pesquisador) e atendimento/recusa de reagendamento e efetivação de retirada
 * (escrita somente para coordenador). As rotas têm bases diferentes ({@code /api/estudos/{estudoId}/solicitacoes...}
 * e {@code /api/solicitacoes/{solicitacaoId}/...}), por isso não há {@code @RequestMapping} de classe.
 */
@RestController
@Tag(name = "Solicitações",
        description = "RF19/RF20 — Consulta e atendimento de solicitações dos participantes na web; leitura para "
                + "coordenador e pesquisador, escrita somente para coordenador")
public class SolicitacaoController {

    private final SolicitacaoConsultaService consultaService;
    private final AtendimentoSolicitacaoService atendimentoService;
    private final Clock clock;

    public SolicitacaoController(SolicitacaoConsultaService consultaService,
            AtendimentoSolicitacaoService atendimentoService, Clock clock) {
        this.consultaService = consultaService;
        this.atendimentoService = atendimentoService;
        this.clock = clock;
    }

    @GetMapping("/api/estudos/{estudoId}/solicitacoes")
    @PreAuthorize(Permissoes.LEITURA)
    @Operation(summary = "Listar solicitações de um estudo",
            description = "Lista os pedidos dos participantes de um estudo (reagendamento e retirada), com filtros "
                    + "opcionais por `tipo` e `situacao` e paginação (`pagina` base 0, `tamanho` de 1 a 100, padrão "
                    + "20). Ordenação: pendentes primeiro (por `criadoEm` crescente), depois respondidas (por "
                    + "`criadoEm` decrescente), com desempate por `id`. Erros: 404 `RECURSO_NAO_ENCONTRADO` se o "
                    + "estudo não existe; 400 `PARAMETRO_INVALIDO` se `pagina` < 0, `tamanho` fora de 1 a 100 ou "
                    + "valor inválido em `tipo`/`situacao`. Perfis: COORDENADOR e PESQUISADOR leem; ADMINISTRADOR e "
                    + "PARTICIPANTE recebem 403.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Página das solicitações do estudo"),
            @ApiResponse(responseCode = "400", description = "Paginação ou filtro inválido",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "401", description = "Token ausente ou inválido",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "403", description = "Perfil sem permissão",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "404", description = "Estudo não encontrado",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    })
    public PaginaResponse<SolicitacaoResponse> listar(
            @Parameter(description = "UUID do estudo") @PathVariable UUID estudoId,
            @Parameter(description = "Filtra pelo tipo da solicitação (REAGENDAMENTO ou RETIRADA)")
            @RequestParam(required = false) TipoSolicitacao tipo,
            @Parameter(description = "Filtra pela situação da solicitação (PENDENTE, ATENDIDA ou RECUSADA)")
            @RequestParam(required = false) SituacaoSolicitacao situacao,
            @Parameter(description = "Página, base 0", example = "0")
            @RequestParam(defaultValue = "0") int pagina,
            @Parameter(description = "Itens por página (1 a 100)", example = "20")
            @RequestParam(defaultValue = "20") int tamanho) {
        return consultaService.listar(estudoId, tipo, situacao, pagina, tamanho);
    }

    @GetMapping("/api/estudos/{estudoId}/solicitacoes/pendentes")
    @PreAuthorize(Permissoes.LEITURA)
    @Operation(summary = "Contar solicitações pendentes de um estudo",
            description = "Devolve a contagem de solicitações `PENDENTE` do estudo, separada por tipo "
                    + "(`reagendamento` e `retirada`) e o `total`. Tipos sem pedido pendente voltam com zero. "
                    + "Erros: 404 `RECURSO_NAO_ENCONTRADO` se o estudo não existe. Perfis: COORDENADOR e "
                    + "PESQUISADOR leem; ADMINISTRADOR e PARTICIPANTE recebem 403.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Contagem de solicitações pendentes do estudo por tipo"),
            @ApiResponse(responseCode = "401", description = "Token ausente ou inválido",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "403", description = "Perfil sem permissão",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "404", description = "Estudo não encontrado",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    })
    public ContagemPendentesResponse pendentes(
            @Parameter(description = "UUID do estudo") @PathVariable UUID estudoId) {
        return consultaService.contarPendentes(estudoId);
    }

    @PostMapping("/api/solicitacoes/{solicitacaoId}/atendimento")
    @PreAuthorize(Permissoes.ESCRITA_RECRUTAMENTO)
    @Operation(summary = "Atender um pedido de reagendamento",
            description = "Regra 3: atende um pedido de reagendamento em uma única transação, reagendando a visita "
                    + "pelas regras do RF12, limpando a confirmação de presença e marcando o pedido como `ATENDIDA`. "
                    + "Antes das verificações abaixo, responde 400 `CORPO_INVALIDO` ou `VALIDACAO_CAMPOS` "
                    + "(`dataHora` obrigatória). Ordem de verificação: 404 `RECURSO_NAO_ENCONTRADO`; 409 "
                    + "`TIPO_DE_SOLICITACAO_INCOMPATIVEL`; 409 `SOLICITACAO_JA_RESPONDIDA`; regras do RF12: 409 "
                    + "`ESTUDO_FORA_DE_RECRUTAMENTO_OU_EXECUCAO`, 409 `PARTICIPANTE_RETIRADO`, 409 "
                    + "`VISITA_NAO_ESTA_AGENDADA`, 400 `DATA_NO_PASSADO` e 409 `DATA_FORA_DA_JANELA`. Perfis: só "
                    + "COORDENADOR; PESQUISADOR, ADMINISTRADOR e PARTICIPANTE recebem 403.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Solicitação atendida, com a visita já reagendada"),
            @ApiResponse(responseCode = "400", description = "Corpo inválido, data obrigatória ausente ou data no passado",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "401", description = "Token ausente ou inválido",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "403", description = "Perfil sem permissão",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "404", description = "Solicitação não encontrada",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "409", description = "Regra de negócio violada; o código identifica a regra",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    })
    public SolicitacaoResponse atender(
            @Parameter(description = "UUID da solicitação do participante") @PathVariable UUID solicitacaoId,
            @Valid @RequestBody AtendimentoRequest corpo,
            @AuthenticationPrincipal Jwt jwt) {
        return SolicitacaoResponse.de(
                atendimentoService.atender(solicitacaoId, corpo.dataHora(), Autenticacao.idDe(jwt)), clock);
    }

    @PostMapping("/api/solicitacoes/{solicitacaoId}/recusa")
    @PreAuthorize(Permissoes.ESCRITA_RECRUTAMENTO)
    @Operation(summary = "Recusar um pedido de reagendamento",
            description = "Regra 3 e regra 5: recusa um pedido de reagendamento com resposta obrigatória (5 a 500 "
                    + "caracteres após trim), sem alterar a visita agendada. Antes das verificações abaixo, responde "
                    + "400 `CORPO_INVALIDO` ou `VALIDACAO_CAMPOS` (`resposta` acima de 500 caracteres). Ordem de "
                    + "verificação: 404 `RECURSO_NAO_ENCONTRADO`; 409 `RETIRADA_NAO_PODE_SER_RECUSADA`; 409 "
                    + "`SOLICITACAO_JA_RESPONDIDA`; 400 `RESPOSTA_OBRIGATORIA`. Perfis: só COORDENADOR; PESQUISADOR, "
                    + "ADMINISTRADOR e PARTICIPANTE recebem 403.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Solicitação recusada, com a resposta registrada"),
            @ApiResponse(responseCode = "400", description = "Corpo inválido ou resposta fora do tamanho permitido",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "401", description = "Token ausente ou inválido",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "403", description = "Perfil sem permissão",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "404", description = "Solicitação não encontrada",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "409", description = "Regra de negócio violada; o código identifica a regra",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    })
    public SolicitacaoResponse recusar(
            @Parameter(description = "UUID da solicitação do participante") @PathVariable UUID solicitacaoId,
            @Valid @RequestBody RecusaRequest corpo,
            @AuthenticationPrincipal Jwt jwt) {
        return SolicitacaoResponse.de(
                atendimentoService.recusar(solicitacaoId, corpo.resposta(), Autenticacao.idDe(jwt)), clock);
    }

    @PostMapping("/api/solicitacoes/{solicitacaoId}/retirada")
    @PreAuthorize(Permissoes.ESCRITA_RECRUTAMENTO)
    @Operation(summary = "Efetivar um pedido de retirada",
            description = "Efetiva a retirada pedida pelo participante (T138), chamando o registro de retirada do RF16 "
                    + "com o solicitante sempre PARTICIPANTE, definido pelo servidor (o corpo não o aceita). Em uma "
                    + "única transação: o pedido vira ATENDIDA, a participação passa a RETIRADO, as visitas futuras "
                    + "AGENDADA são canceladas com o motivo \"retirada do estudo\" e os pedidos de reagendamento "
                    + "pendentes da participação são recusados com a resposta \"participante retirado\". A vaga "
                    + "continua ocupada. Se qualquer regra falhar, nada é gravado. Pedidos de retirada não podem ser "
                    + "recusados. Verificações, nesta ordem: 404 (solicitação inexistente), "
                    + "409 `TIPO_DE_SOLICITACAO_INCOMPATIVEL`, 409 `SOLICITACAO_JA_RESPONDIDA`, "
                    + "409 `PARTICIPANTE_JA_RETIRADO`, 409 `ESTUDO_ENCERRADO`, 400 `MOTIVO_OBRIGATORIO` e "
                    + "400 `DATA_RETIRADA_FUTURA`. Perfis: só COORDENADOR; PESQUISADOR, ADMINISTRADOR e "
                    + "PARTICIPANTE recebem 403.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Retirada registrada, com a quantidade de visitas canceladas",
                    content = @Content(schema = @Schema(implementation = RetiradaResponse.class))),
            @ApiResponse(responseCode = "400",
                    description = "Corpo inválido, motivo curto demais ou data da retirada no futuro",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "401", description = "Token ausente ou inválido",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "403", description = "Perfil sem permissão",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "404", description = "Solicitação não encontrada",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "409", description = "Regra de negócio violada; o código identifica a regra",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    })
    public ResponseEntity<RetiradaResponse> efetivarRetirada(
            @Parameter(description = "UUID da solicitação do participante") @PathVariable UUID solicitacaoId,
            @Valid @RequestBody EfetivacaoRetiradaRequest corpo,
            @AuthenticationPrincipal Jwt jwt) {
        ResultadoRetirada resultado = atendimentoService.efetivarRetirada(
                solicitacaoId, corpo.motivo(), corpo.dataRetirada(), Autenticacao.idDe(jwt));
        URI localizacao = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/participacoes/{participacaoId}/retirada")
                .buildAndExpand(resultado.retirada().getParticipacao().getId())
                .toUri();
        return ResponseEntity.created(localizacao)
                .body(RetiradaResponse.de(resultado.retirada(), resultado.visitasCanceladas(), clock.getZone()));
    }
}
