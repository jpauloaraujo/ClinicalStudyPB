package UEPB.ESWII.ClinicalStudyPB;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import UEPB.ESWII.ClinicalStudyPB.controller.dto.PainelEstudoResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.PainelEstudoResponse.VisitasDoPainel;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.StatusEstudo;
import UEPB.ESWII.ClinicalStudyPB.repository.CandidatoRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.EstudoRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.EstudoRepository.DadosDoPainel;
import UEPB.ESWII.ClinicalStudyPB.repository.ParticipacaoRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.SolicitacaoParticipanteRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.VisitaAgendadaRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.VisitaAgendadaRepository.ContagemDoPainel;
import UEPB.ESWII.ClinicalStudyPB.repository.VisitaPlanejadaRepository;
import UEPB.ESWII.ClinicalStudyPB.service.PainelService;

/**
 * T148: caminhos defensivos do {@link PainelService} que o banco real não produz (sem estudos, limite nulo, somas
 * nulas), com os repositórios substituídos por dublês e um {@link Clock} fixo.
 */
class PainelServiceDefensivoTest {

    private static final ZoneId RECIFE = ZoneId.of("America/Recife");
    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 11, 30, 10, 0);

    private EstudoRepository estudos;
    private CandidatoRepository candidatos;
    private ParticipacaoRepository participacoes;
    private VisitaPlanejadaRepository visitasPlanejadas;
    private VisitaAgendadaRepository visitasAgendadas;
    private SolicitacaoParticipanteRepository solicitacoes;
    private PainelService service;

    @BeforeEach
    void preparar() {
        estudos = mock(EstudoRepository.class);
        candidatos = mock(CandidatoRepository.class);
        participacoes = mock(ParticipacaoRepository.class);
        visitasPlanejadas = mock(VisitaPlanejadaRepository.class);
        visitasAgendadas = mock(VisitaAgendadaRepository.class);
        solicitacoes = mock(SolicitacaoParticipanteRepository.class);
        Instant instante = AGORA.atZone(RECIFE).toInstant();
        service = new PainelService(estudos, candidatos, participacoes, visitasPlanejadas, visitasAgendadas,
                solicitacoes, Clock.fixed(instante, RECIFE));
    }

    private static DadosDoPainel dados(UUID id, Integer limite) {
        return new DadosDoPainel() {
            @Override
            public UUID getId() {
                return id;
            }

            @Override
            public String getTitulo() {
                return "Estudo ficticio";
            }

            @Override
            public StatusEstudo getStatus() {
                return StatusEstudo.EXECUCAO;
            }

            @Override
            public Integer getLimiteParticipantes() {
                return limite;
            }
        };
    }

    @Test
    @DisplayName("sem estudos cadastrados, a visão geral é vazia e não faz as consultas de contagem")
    void visaoGeralSemEstudos() {
        when(estudos.listarDadosDoPainel()).thenReturn(List.of());

        assertThat(service.resumoDosEstudos()).isEmpty();
        verifyNoInteractions(participacoes, visitasAgendadas, solicitacoes);
    }

    @Test
    @DisplayName("limite nulo vira zero e somas nulas do banco viram zero, sem NullPointerException")
    void limiteESomasNulos() {
        UUID id = UUID.randomUUID();
        ContagemDoPainel contagemNula = mock(ContagemDoPainel.class);
        when(contagemNula.getEstudoId()).thenReturn(id);
        when(estudos.buscarDadosDoPainel(id)).thenReturn(Optional.of(dados(id, null)));
        when(estudos.listarDadosDoPainel()).thenReturn(List.of(dados(id, null)));
        when(visitasAgendadas.contarParaOPainel(anyCollection(), any(), any())).thenReturn(List.of(contagemNula));

        PainelEstudoResponse painel = service.doEstudo(id);

        assertThat(painel.geradoEm().toLocalDateTime()).isEqualTo(AGORA);
        assertThat(painel.participantes().limite()).isZero();
        assertThat(painel.participantes().vagasRestantes()).isZero();
        assertThat(painel.visitas()).isEqualTo(new VisitasDoPainel(0, 0, 0, 0, 0, 0, 0));
        assertThat(service.resumoDosEstudos()).singleElement().satisfies(linha -> {
            assertThat(linha.limite()).isZero();
            assertThat(linha.visitasAtrasadas()).isZero();
        });
    }
}
