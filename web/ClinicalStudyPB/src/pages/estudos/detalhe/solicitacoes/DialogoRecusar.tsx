import { useEffect, useId, useRef, useState, type FormEvent } from 'react'
import { solicitacoesApi } from '../../../../api/solicitacoes'
import type { SolicitacaoResponse } from '../../../../api/tipos'
import { Campo } from '../../../../components/ui/Campo'
import {
  interpretarErroDeRecusa,
  RESPOSTA_RECUSA_MAXIMO,
  RESPOSTA_RECUSA_MINIMO,
} from './mensagensSolicitacao'
import '../recrutamento.css'
import '../acompanhamento/acompanhamento.css'
import './solicitacoes.css'

type DialogoRecusarProps = {
  solicitacao: SolicitacaoResponse
  aoFechar: () => void
  aoRecusar: (atualizada: SolicitacaoResponse) => void
  aoJaRespondida?: (mensagem: string) => void
}

// RF19 (T132): diálogo em duas etapas para recusar um pedido de reagendamento.
// Etapa 1: resposta obrigatória (5 a 500 caracteres sem espaços das pontas), com contador.
// Etapa 2: confirmação explícita antes de gravar a recusa definitiva.
export function DialogoRecusar({ solicitacao, aoFechar, aoRecusar, aoJaRespondida }: DialogoRecusarProps) {
  const idTitulo = useId()
  const campoResposta = useRef<HTMLTextAreaElement>(null)
  const botaoConfirmar = useRef<HTMLButtonElement>(null)

  const [etapa, setEtapa] = useState<'formulario' | 'confirmacao'>('formulario')
  const [resposta, setResposta] = useState('')
  const [tentouAvancar, setTentouAvancar] = useState(false)
  const [enviando, setEnviando] = useState(false)
  const [erroGeral, setErroGeral] = useState<string | null>(null)
  const [erroCampo, setErroCampo] = useState<string | null>(null)

  useEffect(() => {
    if (etapa === 'formulario') {
      campoResposta.current?.focus()
    } else {
      botaoConfirmar.current?.focus()
    }
  }, [etapa])

  const respostaLimpa = resposta.trim()
  const erroLocal =
    respostaLimpa.length < RESPOSTA_RECUSA_MINIMO
      ? `Informe a resposta da recusa, com ao menos ${RESPOSTA_RECUSA_MINIMO} caracteres.`
      : undefined

  function avancarParaConfirmacao(evento: FormEvent) {
    evento.preventDefault()
    setTentouAvancar(true)
    setErroGeral(null)
    setErroCampo(null)
    if (erroLocal) {
      campoResposta.current?.focus()
      return
    }
    setEtapa('confirmacao')
  }

  async function confirmarRecusa() {
    if (enviando) return
    setEnviando(true)
    setErroGeral(null)
    setErroCampo(null)
    try {
      const atualizada = await solicitacoesApi.recusar(solicitacao.id, { resposta: respostaLimpa })
      aoRecusar(atualizada)
      aoFechar()
    } catch (falha) {
      const { geral, resposta: erroDaResposta, jaRespondida } = interpretarErroDeRecusa(falha)
      if (jaRespondida && geral && aoJaRespondida) {
        aoJaRespondida(geral)
        aoFechar()
        return
      }
      setErroGeral(geral)
      setErroCampo(erroDaResposta)
      if (erroDaResposta) {
        setEtapa('formulario')
      }
    } finally {
      setEnviando(false)
    }
  }

  return (
    <div
      className="dialogo-fundo"
      onKeyDown={(evento) => {
        if (evento.key === 'Escape' && !enviando) aoFechar()
      }}
    >
      {etapa === 'formulario' ? (
        <form
          className="dialogo dialogo--solicitacao"
          role="dialog"
          aria-modal="true"
          aria-labelledby={idTitulo}
          onSubmit={avancarParaConfirmacao}
          noValidate
        >
          <div>
            <h2 id={idTitulo}>Recusar solicitação</h2>
            <p className="solicitacao__resumo">
              {solicitacao.participanteCodigo} · {solicitacao.participanteNome}
              {solicitacao.visitaNome ? ` — ${solicitacao.visitaNome}` : ''}
            </p>
          </div>

          {solicitacao.motivo?.trim() && (
            <dl className="detalhes">
              <div>
                <dt>Motivo do participante</dt>
                <dd>{solicitacao.motivo}</dd>
              </div>
            </dl>
          )}

          <div>
            <Campo
              rotulo="Resposta ao participante"
              erro={(tentouAvancar ? erroLocal : undefined) ?? erroCampo ?? undefined}
            >
              <textarea
                ref={campoResposta}
                value={resposta}
                maxLength={RESPOSTA_RECUSA_MAXIMO}
                rows={4}
                aria-required="true"
                onChange={(e) => {
                  setResposta(e.target.value)
                  if (erroCampo) setErroCampo(null)
                }}
              />
            </Campo>
            <span className="desfecho__contador" aria-live="polite">
              {resposta.length}/{RESPOSTA_RECUSA_MAXIMO} · mínimo de {RESPOSTA_RECUSA_MINIMO} caracteres
            </span>
          </div>

          {erroGeral && (
            <p className="alerta alerta--erro" role="alert">
              {erroGeral}
            </p>
          )}

          <div className="formulario__acoes">
            <button type="submit" className="botao botao--perigo">
              Continuar
            </button>
            <button type="button" className="botao botao--secundario" onClick={aoFechar}>
              Cancelar
            </button>
          </div>
        </form>
      ) : (
        <div
          className="dialogo dialogo--solicitacao"
          role="dialog"
          aria-modal="true"
          aria-labelledby={idTitulo}
        >
          <div>
            <h2 id={idTitulo}>Confirmar recusa da solicitação</h2>
            <p className="solicitacao__resumo">
              {solicitacao.participanteCodigo} · {solicitacao.participanteNome}
              {solicitacao.visitaNome ? ` — ${solicitacao.visitaNome}` : ''}
            </p>
          </div>

          <p className="alerta alerta--info" role="status">
            A visita manterá a data atual, esta recusa não poderá ser desfeita e a resposta ficará visível para o
            participante.
          </p>

          <dl className="detalhes">
            <div>
              <dt>Resposta ao participante</dt>
              <dd>{respostaLimpa}</dd>
            </div>
          </dl>

          {erroGeral && (
            <p className="alerta alerta--erro" role="alert">
              {erroGeral}
            </p>
          )}

          <div className="formulario__acoes">
            <button
              ref={botaoConfirmar}
              type="button"
              className="botao botao--perigo"
              disabled={enviando}
              onClick={confirmarRecusa}
            >
              {enviando ? 'Recusando…' : 'Confirmar recusa'}
            </button>
            <button
              type="button"
              className="botao botao--secundario"
              disabled={enviando}
              onClick={() => {
                setErroGeral(null)
                setEtapa('formulario')
              }}
            >
              Voltar
            </button>
          </div>
        </div>
      )}
    </div>
  )
}
