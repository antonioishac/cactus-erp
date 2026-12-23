import { Descriptions, Progress, Tag, Typography } from 'antd'
import dayjs from 'dayjs'
import { ROTULO_PROVEDOR, percentualDoLimite, totalTokens } from './credenciais'
import type { CredencialResponse } from './credenciaisTypes'

const { Text } = Typography

/** Resumo da credencial: a chave aparece só mascarada (os 4 últimos caracteres), nunca inteira. */
export function CredencialResumo({
  credencial,
  tokensNoMes,
  limiteMensalTokens,
}: {
  credencial: CredencialResponse
  tokensNoMes: number
  limiteMensalTokens: number | null
}) {
  const pct = percentualDoLimite(tokensNoMes, limiteMensalTokens)
  return (
    <Descriptions column={1} size="small" bordered>
      <Descriptions.Item label="Provedor">{ROTULO_PROVEDOR[credencial.provedor]}</Descriptions.Item>
      {credencial.urlBase && <Descriptions.Item label="URL base">{credencial.urlBase}</Descriptions.Item>}
      <Descriptions.Item label="Modelo">{credencial.modelo}</Descriptions.Item>
      <Descriptions.Item label="Chave">
        <Text code>{credencial.chaveMascarada}</Text>
      </Descriptions.Item>
      <Descriptions.Item label="Situação">
        <Tag color={credencial.ativa ? 'green' : 'default'}>{credencial.ativa ? 'Em uso' : 'Desativada (usa o modelo padrão)'}</Tag>
      </Descriptions.Item>
      <Descriptions.Item label="Último teste">
        {credencial.ultimoTesteEm ? (
          <>
            <Tag color={credencial.ultimoTesteOk ? 'green' : 'red'}>{credencial.ultimoTesteOk ? 'OK' : 'Falhou'}</Tag>
            {dayjs(credencial.ultimoTesteEm).format('DD/MM/YYYY HH:mm')}
          </>
        ) : (
          '—'
        )}
      </Descriptions.Item>
      <Descriptions.Item label="Consumo da chave no mês">
        {totalTokens(credencial).toLocaleString('pt-BR')} tokens ({credencial.tokensEntradaMes.toLocaleString('pt-BR')} entrada ·{' '}
        {credencial.tokensSaidaMes.toLocaleString('pt-BR')} saída)
      </Descriptions.Item>
      <Descriptions.Item label="Limite mensal da empresa">
        {pct == null ? (
          'Sem limite'
        ) : (
          <>
            <Progress percent={pct} size="small" status={pct >= 100 ? 'exception' : 'normal'} />
            <Text type="secondary">
              {tokensNoMes.toLocaleString('pt-BR')} de {limiteMensalTokens?.toLocaleString('pt-BR')} tokens (todas as execuções)
            </Text>
          </>
        )}
      </Descriptions.Item>
    </Descriptions>
  )
}
