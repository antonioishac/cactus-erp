import { useState } from 'react'
import { Alert, Tag } from 'antd'
import dayjs from 'dayjs'
import { SITUACAO_MANIFESTACAO_LABEL, consultaLiberada } from './dfeTypes'
import type { DfeControleResponse, SituacaoManifestacaoDfe } from './dfeTypes'

const COR_SITUACAO: Record<SituacaoManifestacaoDfe, string> = {
  NAO_MANIFESTADA: 'default',
  CIENCIA: 'processing',
  CONFIRMADA: 'success',
  DESCONHECIDA: 'warning',
  NAO_REALIZADA: 'error',
}

export function SituacaoManifestacaoTag({ situacao }: { situacao: SituacaoManifestacaoDfe }) {
  return <Tag color={COR_SITUACAO[situacao]}>{SITUACAO_MANIFESTACAO_LABEL[situacao]}</Tag>
}

/** Mostra o último NSU e, quando a SEFAZ ainda não aceita nova consulta, a partir de quando ela aceita. */
export function ControleConsultaInfo({ controle, agora }: { controle: DfeControleResponse | undefined; agora?: number }) {
  const [montadoEm] = useState(() => Date.now())
  if (!controle) {
    return null
  }
  const liberada = consultaLiberada(controle.proximaConsultaApos, agora ?? montadoEm)
  return (
    <Alert
      type={liberada ? 'info' : 'warning'}
      showIcon
      title={
        liberada
          ? `Consulta liberada. Último NSU: ${controle.ultimoNsu}`
          : `Próxima consulta só a partir de ${dayjs(controle.proximaConsultaApos).format('DD/MM/YYYY HH:mm')} (a SEFAZ bloqueia consultas repetidas)`
      }
      description={controle.ultimoCodigoStatus ? `Último retorno: ${controle.ultimoCodigoStatus} - ${controle.ultimoMotivo ?? ''}` : undefined}
    />
  )
}
