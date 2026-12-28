import { useState } from 'react'
import { App, Button, Card, Flex, InputNumber, Progress, Typography } from 'antd'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { useDefinirMetaVenda, usePainelVendas } from './queries'

const { Text } = Typography
const moeda = (v: number) => v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })

/** Meta do mês da empresa ativa: realizado, projeção, quanto falta por dia e comparação com o mês anterior. */
export default function PainelMetaCard({ somenteLeitura = false }: { somenteLeitura?: boolean }) {
  const { empresaAtivaId, authorities } = useAuth()
  const { message } = App.useApp()
  const { data } = usePainelVendas(empresaAtivaId ?? undefined)
  const definir = useDefinirMetaVenda()
  const [valor, setValor] = useState<number | null>(null)

  if (!data) return null
  const percentualMes = data.variacaoMes.percentual

  const salvar = () => {
    if (!empresaAtivaId || !valor) return
    definir.mutate(
      { empresaId: empresaAtivaId, mes: dayjs().startOf('month').format('YYYY-MM-DD'), valor },
      {
        onSuccess: () => {
          setValor(null)
          message.success('Meta salva')
        },
        onError: () => message.error('Não foi possível salvar a meta'),
      },
    )
  }

  return (
    <Card size="small" title="Meta do mês">
      <Flex vertical gap={8}>
        <Text strong>
          {moeda(data.vendidoNoMes)}
          {data.meta !== null && ` de ${moeda(data.meta)}`}
        </Text>
        {data.percentualAtingido !== null ? (
          <Progress percent={Math.min(data.percentualAtingido, 100)} format={() => `${Math.round(data.percentualAtingido ?? 0)}%`} />
        ) : (
          <Text type="secondary">Nenhuma meta definida para este mês.</Text>
        )}
        <Text type="secondary">Projeção de fechamento: {moeda(data.projecaoMes)}</Text>
        {data.necessarioPorDia !== null && data.necessarioPorDia > 0 && (
          <Text type="secondary">Para bater a meta: {moeda(data.necessarioPorDia)} por dia</Text>
        )}
        <Text type={percentualMes === null ? 'secondary' : percentualMes >= 0 ? 'success' : 'danger'}>
          {percentualMes === null ? '—' : `${percentualMes >= 0 ? '▲ +' : '▼ '}${percentualMes.toFixed(1).replace('.', ',')}%`} vs.
          mesmo período do mês anterior ({moeda(data.mesAnteriorMesmoPeriodo)})
        </Text>
        {!somenteLeitura && hasAuthority(authorities, 'BI_GERENCIAR') && (
          <Flex gap={8}>
            <InputNumber<number>
              min={0.01}
              decimalSeparator=","
              prefix="R$"
              placeholder="Meta deste mês"
              style={{ width: 220 }}
              value={valor}
              onChange={setValor}
            />
            <Button onClick={salvar} disabled={!valor} loading={definir.isPending}>
              Salvar meta
            </Button>
          </Flex>
        )}
      </Flex>
    </Card>
  )
}
