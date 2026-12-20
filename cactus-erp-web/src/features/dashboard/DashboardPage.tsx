import { Navigate } from 'react-router-dom'
import { Col, Flex, Row, Tag, Typography } from 'antd'
import dayjs from 'dayjs'
import 'dayjs/locale/pt-br'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import {
  ClientesAtivos,
  CurvaAbcResumo,
  EstoqueParadoKpi,
  FaturamentoKpi,
  FluxoFinanceiro,
  FormasPagamento,
  GraficoFaturamento,
  ProdutosAcabando,
  ReposicaoUrgente,
  TicketMedioKpi,
  TopProdutos,
  TopVendedores,
  Vencidos,
  VendasKpi,
} from './Indicadores'

const { Title, Text } = Typography

function saudacao() {
  const h = dayjs().hour()
  return h < 12 ? 'Bom dia' : h < 18 ? 'Boa tarde' : 'Boa noite'
}

export default function DashboardPage() {
  const { login, lojaId, empresaAtivaId, authorities } = useAuth()

  if (lojaId != null) return <Navigate to="/loja-virtual/pedidos" replace />

  const pode = (permissao: string) => hasAuthority(authorities, permissao)
  const empresaId = empresaAtivaId
  const bi = pode('BI_CONSULTAR')
  const fin = pode('FINANCEIRO_CONSULTAR')
  const est = pode('ESTOQUE_CONSULTAR')

  const kpis =
    empresaId == null
      ? []
      : [
          bi && <FaturamentoKpi key="fat" empresaId={empresaId} />,
          bi && <VendasKpi key="vendas" empresaId={empresaId} />,
          bi && <TicketMedioKpi key="ticket" empresaId={empresaId} />,
          pode('CADASTRO_CLIENTE_CONSULTAR') && <ClientesAtivos key="clientes" />,
          fin && <Vencidos key="receber" empresaId={empresaId} tipo="RECEBER" />,
          fin && <Vencidos key="pagar" empresaId={empresaId} tipo="PAGAR" />,
          est && <ProdutosAcabando key="acabando" empresaId={empresaId} />,
          est && <EstoqueParadoKpi key="parado" empresaId={empresaId} />,
        ].filter((i) => i !== false)

  return (
    <div>
      <Flex justify="space-between" align="flex-end" wrap gap={8}>
        <div>
          <Title level={2} style={{ margin: 0, fontSize: 'clamp(20px, 2.4vw, 26px)' }}>
            {saudacao()}
            {login ? `, ${login}` : ''}
          </Title>
          <Text type="secondary">Visão geral da operação — {dayjs().locale('pt-br').format('dddd, DD [de] MMMM [de] YYYY')}</Text>
        </div>
        <Tag color="success" variant="filled" style={{ marginInlineEnd: 0 }}>
          Indicadores do BI refletem a última carga do ETL
        </Tag>
      </Flex>

      <Row gutter={[16, 16]} style={{ marginTop: 20 }}>
        {kpis.map((kpi) => (
          <Col key={kpi.key} xs={24} sm={12} xl={6}>
            {kpi}
          </Col>
        ))}
      </Row>

      {empresaId != null && (
        <Row gutter={[16, 16]} style={{ marginTop: 16 }}>
          {bi && (
            <Col xs={24} xl={16}>
              <GraficoFaturamento empresaId={empresaId} />
            </Col>
          )}
          {bi && (
            <Col xs={24} xl={8}>
              <FormasPagamento empresaId={empresaId} />
            </Col>
          )}
          {bi && (
            <Col xs={24} md={12} xl={8}>
              <TopProdutos empresaId={empresaId} />
            </Col>
          )}
          {bi && (
            <Col xs={24} md={12} xl={8}>
              <TopVendedores empresaId={empresaId} />
            </Col>
          )}
          {fin && (
            <Col xs={24} md={12} xl={8}>
              <FluxoFinanceiro empresaId={empresaId} />
            </Col>
          )}
          {bi && (
            <Col xs={24} md={12} xl={12}>
              <CurvaAbcResumo />
            </Col>
          )}
          {est && (
            <Col xs={24} md={12} xl={12}>
              <ReposicaoUrgente empresaId={empresaId} />
            </Col>
          )}
        </Row>
      )}
    </div>
  )
}
