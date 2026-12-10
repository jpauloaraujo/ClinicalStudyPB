package UEPB.ESWII.ClinicalStudyPB.controller;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import UEPB.ESWII.ClinicalStudyPB.controller.dto.ErroResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.HistoricoMinhasVisitasResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.MeuEstudoDetalheResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.MeuEstudoResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.MinhaSolicitacaoResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.MinhaVisitaResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.PedidoReagendamentoRequest;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.PedidoRetiradaRequest;
import UEPB.ESWII.ClinicalStudyPB.security.Permissoes;
import UEPB.ESWII.ClinicalStudyPB.service.MeusEstudosService;
import UEPB.ESWII.ClinicalStudyPB.service.MinhasVisitasService;
import UEPB.ESWII.ClinicalStudyPB.service.SolicitacaoParticipanteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Base dos endpoints do app do participante (RF17, T109). O participante é sempre o dono do token: nenhum endpoint
 * recebe id de participante. Restrito ao perfil PARTICIPANTE (403 para os demais).
 *
 * <p>RF19 (T125): confirmar presença, pedir reagendamento e listar os pedidos. O controller só lê o token, chama o
 * serviço e converte; as regras estão na {@code RegraSolicitacao} (T124) e a ordem delas está documentada no
 * {@code openapi-sprint4.yaml}.</p>
 */
@RestController
@RequestMapping("/api/me")
@PreAuthorize(Permissoes.PARTICIPANTE)
@Tag(name = "Participante (me)",
        description = "RF17 a RF19 — Estudos, visitas e pedidos do participante logado; identificado pelo token, só o "
                + "perfil PARTICIPANTE acessa")
public class MeController {

    /** Verificações comuns à confirmação e ao pedido de reagendamento, na ordem em que são feitas. */
    private static final String ORDEM_COMUM = "As verificações param no primeiro erro, nesta ordem: 404 "
            + "`RECURSO_NAO_ENCONTRADO` (visita inexistente ou de outra conta, nunca 403); 409 "
            + "`VISITA_NAO_ESTA_AGENDADA`; 409 `VISITA_JA_OCORREU`; 409 `ESTUDO_FORA_DE_RECRUTAMENTO_OU_EXECUCAO`; "
            + "409 `PARTICIPANTE_RETIRADO`; 409 `RETIRADA_PENDENTE`";

    private final MeusEstudosService meusEstudos;
    private final MinhasVisitasService minhasVisitas;
    private final SolicitacaoParticipanteService solicitacoes;
    private final Clock clock;

    public MeController(MeusEstudosService meusEstudos, MinhasVisitasService minhasVisitas,
            SolicitacaoParticipanteService solicitacoes, Clock clock) {
        this.meusEstudos = meusEstudos;
        this.minhasVisitas = minhasVisitas;
        this.solicitacoes = solicitacoes;
        this.clock = clock;
    }

    @GetMapping("/visitas/proximas")
    @Operation(summary = "Próximas visitas do participante logado",
            description = "Visitas AGENDADA de agora em diante, da mais próxima para a mais distante, com os nomes das "
                    + "atividades previstas e sem resultados. Cada visita traz a presença confirmada, o pedido de "
                    + "reagendamento pendente e se a confirmação e o pedido seriam aceitos agora. O filtro opcional "
                    + "estudoId que não é do participante devolve lista vazia (200). Perfis: só PARTICIPANTE; os "
                    + "demais recebem 403.")
    public List<MinhaVisitaResponse> proximasVisitas(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) UUID estudoId) {
        return minhasVisitas.proximas(Autenticacao.idDe(jwt), estudoId);
    }

    @GetMapping("/visitas/historico")
    @Operation(summary = "Histórico de comparecimento do participante logado",
            description = "Visitas REALIZADA, AUSENTE e CANCELADA (inclusive as canceladas pela retirada, com o "
                    + "motivo), da mais recente para a mais antiga, paginadas (pagina base 0, tamanho 1 a 100, padrão "
                    + "20), com o resumo de comparecimento independente da página. Perfis: só PARTICIPANTE.")
    public HistoricoMinhasVisitasResponse historicoVisitas(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) UUID estudoId,
            @RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "20") int tamanho) {
        return minhasVisitas.historico(Autenticacao.idDe(jwt), estudoId, pagina, tamanho);
    }

    @PostMapping("/visitas/{visitaAgendadaId}/confirmacao")
    @Operation(summary = "Confirmar presença em uma visita agendada",
            description = "Registra quando o participante confirmou presença; não tem corpo e não muda a situação da "
                    + "visita (continua AGENDADA). A confirmação é única. " + ORDEM_COMUM
                    + "; 409 `PRESENCA_JA_CONFIRMADA`. Devolve a visita atualizada. Perfis: só PARTICIPANTE; os "
                    + "demais recebem 403.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "A visita atualizada, com a presença confirmada"),
            @ApiResponse(responseCode = "401", description = "Token ausente ou inválido",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "403", description = "Perfil sem permissão",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "404", description = "Visita inexistente ou de outra conta",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "409", description = "Regra de negócio violada; o código identifica a regra",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    })
    public MinhaVisitaResponse confirmarPresenca(@AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID visitaAgendadaId) {
        return minhasVisitas.detalhar(solicitacoes.confirmarPresenca(Autenticacao.idDe(jwt), visitaAgendadaId));
    }

    @PostMapping("/visitas/{visitaAgendadaId}/pedidos-reagendamento")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Pedir o reagendamento de uma visita agendada",
            description = "Cria um pedido PENDENTE; a visita não muda (só o coordenador altera a data). Antes das "
                    + "verificações, 400 `CORPO_INVALIDO` (corpo malformado) ou `VALIDACAO_CAMPOS` (motivo acima de "
                    + "500 caracteres). " + ORDEM_COMUM + "; 409 `PEDIDO_REAGENDAMENTO_PENDENTE`; 400 "
                    + "`MOTIVO_OBRIGATORIO` (menos de 5 caracteres); 400 `DATA_PREFERIDA_NO_PASSADO`. Perfis: só "
                    + "PARTICIPANTE; os demais recebem 403.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Pedido criado, com a situação PENDENTE"),
            @ApiResponse(responseCode = "400", description = "Corpo inválido ou motivo/data fora da regra",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "401", description = "Token ausente ou inválido",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "403", description = "Perfil sem permissão",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "404", description = "Visita inexistente ou de outra conta",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "409", description = "Regra de negócio violada; o código identifica a regra",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    })
    public MinhaSolicitacaoResponse pedirReagendamento(@AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID visitaAgendadaId, @Valid @RequestBody PedidoReagendamentoRequest corpo) {
        return MinhaSolicitacaoResponse.de(solicitacoes.pedirReagendamento(Autenticacao.idDe(jwt), visitaAgendadaId,
                corpo.motivo(), corpo.dataPreferida()), clock);
    }

    @GetMapping("/pedidos")
    @Operation(summary = "Pedidos do participante logado",
            description = "Pedidos de todas as participações da conta, com a situação e a resposta, os mais recentes "
                    + "primeiro. Conta sem pedido ou sem participação devolve lista vazia (200). Perfis: só "
                    + "PARTICIPANTE; os demais recebem 403.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Pedidos do participante, os mais recentes primeiro"),
            @ApiResponse(responseCode = "401", description = "Token ausente ou inválido",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "403", description = "Perfil sem permissão",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    })
    public List<MinhaSolicitacaoResponse> pedidos(@AuthenticationPrincipal Jwt jwt) {
        return solicitacoes.listar(Autenticacao.idDe(jwt)).stream()
                .map(pedido -> MinhaSolicitacaoResponse.de(pedido, clock))
                .toList();
    }

    @GetMapping("/estudos")
    @Operation(summary = "Estudos do participante logado",
            description = "Um item por participação, da inclusão mais recente para a mais antiga. Conta sem candidato "
                    + "vinculado devolve lista vazia (200). Perfis: só PARTICIPANTE; os demais recebem 403.")
    public List<MeuEstudoResponse> estudos(@AuthenticationPrincipal Jwt jwt) {
        return meusEstudos.listar(Autenticacao.idDe(jwt));
    }

    @GetMapping("/estudos/{estudoId}")
    @Operation(summary = "Detalhe de um estudo do participante logado",
            description = "Devolve 404 (RECURSO_NAO_ENCONTRADO) se o estudo não existe ou não é da conta logada. O "
                    + "motivo da retirada nunca é exposto. Perfis: só PARTICIPANTE; os demais recebem 403.")
    public MeuEstudoDetalheResponse estudo(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID estudoId) {
        return meusEstudos.detalhar(Autenticacao.idDe(jwt), estudoId);
    }

    @PostMapping("/estudos/{estudoId}/pedido-retirada")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Solicitar retirada voluntária de um estudo",
            description = "Regra 4 (RF20): registra um pedido de retirada PENDENTE do participante logado no estudo "
                    + "informado, sem justificativa obrigatória (o motivo é opcional, até 500 caracteres) e com a "
                    + "ciência dos efeitos obrigatória (cienteDosEfeitos verdadeiro). O pedido não altera a participação, "
                    + "não cancela visitas e não altera pedidos de reagendamento já pendentes: quem efetiva a retirada é "
                    + "o coordenador. Enquanto o pedido estiver pendente, confirmar presença e pedir reagendamento "
                    + "respondem 409 `RETIRADA_PENDENTE`. O participante é identificado pelo token: o endpoint não "
                    + "recebe id de participante. Verificações, nesta ordem: 404 (estudo inexistente ou de outra conta), "
                    + "409 `ESTUDO_ENCERRADO`, 409 `PARTICIPANTE_JA_RETIRADO`, 409 `PEDIDO_RETIRADA_PENDENTE`, "
                    + "400 `CIENCIA_OBRIGATORIA`. Perfis: só PARTICIPANTE; os demais recebem 403.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Pedido de retirada criado com situação PENDENTE",
                    content = @Content(schema = @Schema(implementation = MinhaSolicitacaoResponse.class))),
            @ApiResponse(responseCode = "400", description = "Corpo inválido, ciência dos efeitos ausente ou motivo "
                    + "acima de 500 caracteres",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "401", description = "Token ausente ou inválido",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "403", description = "Perfil sem permissão",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "404", description = "Estudo inexistente ou sem participação da conta",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class))),
            @ApiResponse(responseCode = "409", description = "Regra de negócio violada; o código identifica a regra",
                    content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    })
    public MinhaSolicitacaoResponse pedirRetirada(@AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID estudoId, @Valid @RequestBody PedidoRetiradaRequest corpo) {
        return MinhaSolicitacaoResponse.de(
                solicitacoes.pedirRetirada(Autenticacao.idDe(jwt), estudoId,
                        corpo == null ? null : corpo.cienteDosEfeitos(),
                        corpo == null ? null : corpo.motivo()),
                clock);
    }
}
