import type { ReactNode } from 'react'
import { Card, Flex, Statistic, Typography } from 'antd'
import { useNavigate } from 'react-router-dom'

interface KpiCardProps {
  titulo: string
  valor: string | number | undefined
  detalhe?: string
  icone: ReactNode
  cor?: string
  rota: string
  carregando: boolean
  falhou: boolean
}

/** Indicador da tela inicial; clicar abre a tela de onde o número vem. Sem dado, mostra "—", nunca um exemplo. */
export default function KpiCard({ titulo, valor, detalhe, icone, cor = '#047857', rota, carregando, falhou }: KpiCardProps) {
  const navigate = useNavigate()
  return (
    <Card hoverable loading={carregando} onClick={() => navigate(rota)} style={{ height: '100%' }}>
      <Flex justify="space-between" align="flex-start" gap={8}>
        <Statistic title={titulo} value={falhou || valor === undefined ? '—' : valor} styles={{ content: { fontSize: 26 } }} />
        <div style={{ fontSize: 28, color: cor }}>{icone}</div>
      </Flex>
      <Typography.Text type="secondary">{falhou ? 'Indisponível agora' : detalhe}</Typography.Text>
    </Card>
  )
}
