import { useEffect, useId, useRef, useState } from 'react'
import { solicitacoesApi } from '../../../../api/solicitacoes'
import type { SolicitacaoResponse } from '../../../../api/tipos'
import { formatarData, formatarDataHora, formatarJanela } from '../../../../utils/datas'
import { FormularioDataHora } from '../acompanhamento/FormularioDataHora'
import {
  dataInicialDoAtendimento,
  horaInicialDoAtendimento,
  interpretarErroDeAtendimento,
  janelaDaSolicitacao,
  preferenciaEstaNaJanela,
} from './mensagensSolicitacao'
import '../recrutamento.css'
import '../acompanhamento/acompanhamento.css'
import './solicitacoes.css'

type DialogoAtenderProps = {
  solicitacao: SolicitacaoResponse
  aoFechar: () => void
  aoAtender: (atualizada: SolicitacaoResponse) => void
  aoJaRespondida?: (mensagem: string) => void
}

// RF19 (T132): diálogo de atendimento de pedido de reagendamento. Reaproveita FormularioDataHora (T77) com a janela
// válida da visita, sem duplicar validação de janela no cliente além dos atributos min/max.
export function DialogoAtender({ solicitacao, aoFechar, aoAtender, aoJaRespondida }: DialogoAtenderProps) {
  const idTitulo = useId()
  const dialogoRef = useRef<HTMLDivElement>(null)
  const [enviando, setEnviando] = useState(false)
  const [erroGeral, setErroGeral] = useState<string | null>(null)
  const [erroData, setErroData] = useState<string | null>(null)

  const janela = janelaDaSolicitacao(solicitacao)
  const preferenciaForaDaJanela = Boolean(solicitacao.dataPreferida) && !preferenciaEstaNaJanela(solicitacao)

  // RQ-T132-11: foco no primeiro campo ao abrir o diálogo
  useEffect(() => {
    dialogoRef.current?.querySelector<HTMLInputElement>('input')?.focus()
  }, [])

  async function confirmar(dataHora: string) {
    if (enviando) return
    setEnviando(true)
    setErroGeral(null)
    setErroData(null)
    try {
      const atualizada = await solicitacoesApi.atender(solicitacao.id, { dataHora })
      aoAtender(atualizada)
      aoFechar()
    } catch (falha) {
      const { geral, data, jaRespondida } = interpretarErroDeAtendimento(falha, janela)
      if (jaRespondida && geral && aoJaRespondida) {
        aoJaRespondida(geral)
        aoFechar()
        return
      }
      setErroGeral(geral)
      setErroData(data)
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
      <div
        ref={dialogoRef}
        className="dialogo dialogo--solicitacao"
        role="dialog"
        aria-modal="true"
        aria-labelledby={idTitulo}
      >
        <div>
          <h2 id={idTitulo}>Atender solicitação de reagendamento</h2>
          <p className="solicitacao__resumo">
            {solicitacao.participanteCodigo} · {solicitacao.participanteNome}
            {solicitacao.visitaNome ? ` — ${solicitacao.visitaNome}` : ''}
          </p>
        </div>

        <dl className="detalhes">
          <div>
            <dt>Data atual</dt>
            <dd>{formatarDataHora(solicitacao.dataHoraAtual ?? solicitacao.dataHoraVisita)}</dd>
          </div>
          <div>
            <dt>Motivo do participante</dt>
            <dd>{solicitacao.motivo?.trim() ? solicitacao.motivo : '—'}</dd>
          </div>
          <div>
            <dt>Preferência</dt>
            <dd>{solicitacao.dataPreferida ? formatarData(solicitacao.dataPreferida) : 'Não informada'}</dd>
          </div>
          {janela && (
            <div>
              <dt>Janela válida</dt>
              <dd>{formatarJanela(janela.inicio, janela.fim)}</dd>
            </div>
          )}
        </dl>

        {preferenciaForaDaJanela && (
          <p className="alerta alerta--info" role="status">
            A data preferida está fora da janela válida; o campo foi preenchido com a data atual da visita.
          </p>
        )}

        <FormularioDataHora
          titulo="Nova data e hora da visita"
          dataInicial={dataInicialDoAtendimento(solicitacao)}
          horaInicial={horaInicialDoAtendimento(solicitacao)}
          janela={janela}
          rotuloSalvar="Confirmar atendimento"
          enviando={enviando}
          erroGeral={erroGeral}
          erroData={erroData}
          onSalvar={confirmar}
          onCancelar={aoFechar}
        />
      </div>
    </div>
  )
}
