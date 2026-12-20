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
      className="kpi-card"
      onClick={() => navigate(rota)}
      onKeyDown={(e) => {
        if (e.key === 'Enter' || e.key === ' ') {
          e.preventDefault()
          navigate(rota)
        }
      }}
      role="link"
      tabIndex={0}
      aria-label={`${titulo}: abrir detalhes`}
      style={{ height: '100%', overflow: 'hidden' }}
      styles={{ body: { padding: 18 } }}
    >
      {carregando ? (
        <Skeleton active paragraph={{ rows: 2 }} title={false} />
      ) : (
        <>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <Typography.Text type="secondary" style={{ fontSize: 13, fontWeight: 500 }}>
              {titulo}
            </Typography.Text>
            <span
              className="kpi-icone"
              style={{
                ['--kpi-cor' as string]: cor,
                width: 36,
                height: 36,
                borderRadius: 11,
                display: 'grid',
                placeItems: 'center',
                background: `${cor}1F`,
                fontSize: 17,
                flexShrink: 0,
              }}
            >
              {icone}
            </span>
          </div>
          <div className="kpi-valor" style={{ color: token.colorTextHeading }}>
            {falhou || valor === undefined ? '—' : valor}
          </div>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-end', gap: 8, minHeight: 36 }}>
            <div style={{ fontSize: 12.5, minWidth: 0 }}>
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
