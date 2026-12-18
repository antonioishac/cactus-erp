import type { ReactNode } from 'react'
import { Card, Skeleton, Tag, Typography, theme } from 'antd'
import { ArrowDownOutlined, ArrowUpOutlined } from '@ant-design/icons'
import { useNavigate } from 'react-router-dom'
import { Sparkline } from './graficos'

interface KpiCardProps {
  titulo: string
  valor: string | number | undefined
  detalhe?: string
  icone: ReactNode
  cor?: string
  rota: string
  carregando: boolean
  falhou: boolean
  /** Variação percentual contra o período anterior (null/undefined = sem base de comparação). */
  variacao?: number | null
  /** Quando true, queda é boa (ex.: valor vencido): inverte as cores da variação. */
  quedaEBoa?: boolean
  serie?: number[]
}

/** Indicador da tela inicial; clicar abre a tela de onde o número vem. Sem dado, mostra "—", nunca um exemplo. */
export default function KpiCard({
  titulo,
  valor,
  detalhe,
  icone,
  cor = '#047857',
  rota,
  carregando,
  falhou,
  variacao,
  quedaEBoa = false,
  serie,
}: KpiCardProps) {
  const navigate = useNavigate()
  const { token } = theme.useToken()
  const bom = variacao != null && (quedaEBoa ? variacao <= 0 : variacao >= 0)
  return (
    <Card
      hoverable
      onClick={() => navigate(rota)}
      style={{ height: '100%', borderTop: `3px solid ${cor}`, overflow: 'hidden' }}
      styles={{ body: { padding: 16 } }}
    >
      {carregando ? (
        <Skeleton active paragraph={{ rows: 2 }} title={false} />
      ) : (
        <>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <Typography.Text type="secondary" style={{ fontSize: 13 }}>
              {titulo}
            </Typography.Text>
            <span
              style={{
                width: 32,
                height: 32,
                borderRadius: 10,
                display: 'grid',
                placeItems: 'center',
                background: `${cor}22`,
                color: cor,
                fontSize: 16,
              }}
            >
              {icone}
            </span>
          </div>
          <div style={{ fontSize: 26, fontWeight: 700, lineHeight: 1.3, marginTop: 6, color: token.colorText }}>
            {falhou || valor === undefined ? '—' : valor}
          </div>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-end', gap: 8, minHeight: 36 }}>
            <div style={{ fontSize: 12.5 }}>
              {variacao != null && !falhou && (
                <Tag color={bom ? 'success' : 'error'} bordered={false} style={{ marginInlineEnd: 6 }}>
                  {variacao >= 0 ? <ArrowUpOutlined /> : <ArrowDownOutlined />} {Math.abs(variacao).toLocaleString('pt-BR', { maximumFractionDigits: 1 })}%
                </Tag>
              )}
              <Typography.Text type="secondary">{falhou ? 'Indisponível agora' : detalhe}</Typography.Text>
            </div>
            {serie && !falhou && <Sparkline valores={serie} cor={cor} />}
          </div>
        </>
      )}
    </Card>
  )
}
