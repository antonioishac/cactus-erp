import { Navigate } from 'react-router-dom'
import { Col, Row, Skeleton, Typography } from 'antd'
import { useAuth } from '@features/auth/useAuth'
import { useMe } from '@features/auth/queries'
import { hasAuthority } from '@features/auth/authority'
import { ClientesAtivos, FaturamentoDoMes, ProdutosAcabando, Vencidos } from './Indicadores'

const { Title, Text } = Typography

export default function DashboardPage() {
  const { login, lojaId, empresaAtivaId, authorities } = useAuth()
  const { data: me, isLoading } = useMe()

  if (lojaId != null) return <Navigate to="/loja-virtual/pedidos" replace />

  const pode = (permissao: string) => hasAuthority(authorities, permissao)
  const empresaId = empresaAtivaId
  const indicadores =
    empresaId == null
      ? []
      : [
          pode('BI_CONSULTAR') && <FaturamentoDoMes key="faturamento" empresaId={empresaId} />,
          pode('FINANCEIRO_CONSULTAR') && <Vencidos key="receber" empresaId={empresaId} tipo="RECEBER" />,
          pode('FINANCEIRO_CONSULTAR') && <Vencidos key="pagar" empresaId={empresaId} tipo="PAGAR" />,
          pode('ESTOQUE_CONSULTAR') && <ProdutosAcabando key="estoque" empresaId={empresaId} />,
          pode('CADASTRO_CLIENTE_CONSULTAR') && <ClientesAtivos key="clientes" />,
        ].filter((i) => i !== false)

  return (
    <div>
      <Title level={3} style={{ marginTop: 0 }}>
        Bem-vindo{login ? `, ${login}` : ''}
      </Title>
      {isLoading ? (
        <Skeleton.Input active size="small" />
      ) : (
        <Text type="secondary">
          Empresa ativa: <strong>{me?.empresaId ?? '—'}</strong>
        </Text>
      )}

      <Row gutter={[16, 16]} style={{ marginTop: 24 }}>
        {indicadores.map((indicador) => (
          <Col key={indicador.key} xs={24} sm={12} lg={8} xl={6}>
            {indicador}
          </Col>
        ))}
      </Row>
    </div>
  )
}
