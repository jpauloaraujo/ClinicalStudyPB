package UEPB.ESWII.ClinicalStudyPB.domain.model;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnore;

import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.TipoSolicitacao;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Solicitação que o participante faz pelo app (T122): pedido de reagendamento de uma visita (RF19) ou de retirada do
 * estudo (RF20). Há várias por {@link Participacao}.
 *
 * <p>Nasce {@link SituacaoSolicitacao#PENDENTE} e só é respondida uma vez, por {@link #atender} ou
 * {@link #recusar}. A entidade não aplica as regras de negócio: quem pode pedir, o limite de um pedido pendente e a
 * proibição de recusar uma retirada ficam em serviço (o banco também recusa a retirada recusada, pelo
 * {@code chk_solicitacoes_resposta}).</p>
 */
@Entity
@Table(name = "solicitacoes_participante")
@Getter
@Setter
@NoArgsConstructor
public class SolicitacaoParticipante {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "participacao_id", nullable = false, updatable = false)
    private Participacao participacao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private TipoSolicitacao tipo;

    /** Só no pedido de reagendamento; nula na retirada. */
    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "visita_agendada_id", updatable = false)
    private VisitaAgendada visitaAgendada;

    /** Obrigatório no reagendamento e opcional na retirada. */
    @Column(length = 500)
    private String motivo;

    /** Preferência opcional do pedido de reagendamento; nula na retirada. */
    @Column(name = "data_preferida")
    private LocalDate dataPreferida;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Setter(AccessLevel.NONE)
    private SituacaoSolicitacao situacao = SituacaoSolicitacao.PENDENTE;

    @Column(length = 500)
    @Setter(AccessLevel.NONE)
    private String resposta;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "respondido_por_id")
    @Setter(AccessLevel.NONE)
    private Usuario respondidoPor;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private LocalDateTime criadoEm;

    @Column(name = "respondido_em")
    @Setter(AccessLevel.NONE)
    private LocalDateTime respondidoEm;

    @Version
    @Column(nullable = false)
    private Long versao;

    /** Preenche a data de criação se o serviço não a informou (o serviço usa o {@code Clock} da aplicação). */
    @PrePersist
    private void registrarCriacao() {
        if (criadoEm == null) {
            criadoEm = LocalDateTime.now();
        }
    }

    public boolean pendente() {
        return situacao == SituacaoSolicitacao.PENDENTE;
    }

    /**
     * Marca a solicitação como atendida.
     *
     * @throws IllegalStateException se ela já foi respondida; nada é alterado
     */
    public void atender(Usuario usuario, LocalDateTime quando) {
        exigirPendente();
        responder(SituacaoSolicitacao.ATENDIDA, null, usuario, quando);
    }

    /**
     * Marca a solicitação como recusada, com a resposta mostrada ao participante.
     *
     * @throws IllegalStateException se ela já foi respondida; nada é alterado
     */
    public void recusar(String resposta, Usuario usuario, LocalDateTime quando) {
        exigirPendente();
        responder(SituacaoSolicitacao.RECUSADA, resposta, usuario, quando);
    }

    private void exigirPendente() {
        if (!pendente()) {
            throw new IllegalStateException("A solicitação já foi respondida (situação " + situacao + ").");
        }
    }

    private void responder(SituacaoSolicitacao novaSituacao, String texto, Usuario usuario, LocalDateTime quando) {
        this.situacao = novaSituacao;
        this.resposta = texto;
        this.respondidoPor = usuario;
        this.respondidoEm = quando;
    }
}
