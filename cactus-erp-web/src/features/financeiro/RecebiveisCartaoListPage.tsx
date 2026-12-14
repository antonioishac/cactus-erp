import { duasCasas } from '@shared/format/moeda'
import { useMemo, useState } from 'react'
import { Button, Card, Col, Flex, Form, Input, Row, Select, Space, Statistic, Table, Tag, Tooltip, Typography } from 'antd'
import { SearchOutlined } from '@ant-design/icons'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import BaixarRecebivelModal from './modals/BaixarRecebivelModal'
import ConciliarRecebivelModal from './modals/ConciliarRecebivelModal'
import { formatarParcela, formatarReais, limparFiltro, totalizarRecebiveis } from './recebivelCartao'
import { useRecebiveisCartao } from './queries'
import { MODALIDADE_RECEBIVEL_LABEL, SITUACAO_RECEBIVEL_LABEL } from './types'
import type { RecebivelCartaoResponse, RecebiveisCartaoFiltro } from './types'

const { Title } = Typography
const TAMANHO_PAGINA = 10

const COR_SITUACAO: Record<string, string> = {
  A_RECEBER: 'processing',
  RECEBIDO: 'success',
  CANCELADO: 'default',
}

const formatarData = (v?: string | null) => (v ? dayjs(v).format('DD/MM/YYYY') : '—')

/** Escopado pela empresa ativa da sessão. Totais do rodapé são da PÁGINA exibida, não do filtro inteiro. */
export default function RecebiveisCartaoListPage() {
  const { empresaAtivaId, authorities } = useAuth()
  const podeLancar = hasAuthority(authorities, 'FINANCEIRO_LANCAR')
  const [form] = Form.useForm<RecebiveisCartaoFiltro>()
  const [filtro, setFiltro] = useState<RecebiveisCartaoFiltro>({})
  const [pagina, setPagina] = useState(0)
  const [emBaixa, setEmBaixa] = useState<RecebivelCartaoResponse | null>(null)
  const [emConciliacao, setEmConciliacao] = useState<RecebivelCartaoResponse | null>(null)

  const { data, isLoading, isPlaceholderData } = useRecebiveisCartao(filtro, empresaAtivaId ?? undefined, pagina, TAMANHO_PAGINA)
  const totais = useMemo(() => totalizarRecebiveis(data?.conteudo ?? []), [data])

  return (
    <Flex vertical gap={16}>
      <Title level={3} style={{ margin: 0 }}>
        Recebíveis de cartão / PIX
      </Title>

      <Card>
        <Form
          form={form}
          name="recebiveisCartaoFiltroForm"
          layout="vertical"
          onFinish={(valores) => {
            setFiltro(limparFiltro(valores))
            setPagina(0)
          }}
        >
          <Row gutter={12}>
            <Col xs={24} md={6}>
              <Form.Item name="situacao" label="Situação">
                <Select allowClear options={Object.entries(SITUACAO_RECEBIVEL_LABEL).map(([value, label]) => ({ value, label }))} />
              </Form.Item>
            </Col>
            <Col xs={24} md={6}>
              <Form.Item name="modalidade" label="Modalidade">
                <Select allowClear options={Object.entries(MODALIDADE_RECEBIVEL_LABEL).map(([value, label]) => ({ value, label }))} />
              </Form.Item>
            </Col>
            <Col xs={24} md={6}>
              <Form.Item name="bandeira" label="Bandeira">
                <Input allowClear />
              </Form.Item>
            </Col>
            <Col xs={24} md={6}>
              <Form.Item name="adquirente" label="Adquirente">
                <Input allowClear />
              </Form.Item>
            </Col>
          </Row>
          <Row gutter={12}>
            <Col xs={24} md={6}>
              <Form.Item name="nsu" label="NSU">
                <Input allowClear />
              </Form.Item>
            </Col>
            <Col xs={24} md={6}>
              <Form.Item name="autorizacao" label="Autorização">
                <Input allowClear />
              </Form.Item>
            </Col>
            <Col xs={12} md={6}>
              <Form.Item name="vencimentoDe" label="Vencimento de">
                <Input type="date" />
              </Form.Item>
            </Col>
            <Col xs={12} md={6}>
              <Form.Item name="vencimentoAte" label="Vencimento até">
                <Input type="date" />
              </Form.Item>
            </Col>
          </Row>
          <Row gutter={12}>
            <Col xs={12} md={6}>
              <Form.Item name="vendaDe" label="Venda de">
                <Input type="date" />
              </Form.Item>
            </Col>
            <Col xs={12} md={6}>
              <Form.Item name="vendaAte" label="Venda até">
                <Input type="date" />
              </Form.Item>
            </Col>
            <Col xs={24} md={6}>
              <Form.Item name="conciliado" label="Conciliação">
                <Select
                  allowClear
                  options={[
                    { value: true, label: 'Conciliados' },
                    { value: false, label: 'Não conciliados' },
                  ]}
                />
              </Form.Item>
            </Col>
            <Col xs={24} md={6}>
              <Form.Item label=" ">
                <Space>
                  <Button type="primary" htmlType="submit" icon={<SearchOutlined />}>
                    Filtrar
                  </Button>
                  <Button
                    onClick={() => {
                      form.resetFields()
                      setFiltro({})
                      setPagina(0)
                    }}
                  >
                    Limpar
                  </Button>
                </Space>
              </Form.Item>
            </Col>
          </Row>
        </Form>
      </Card>

      <Card>
        <Table<RecebivelCartaoResponse>
          rowKey="id"
          size="middle"
          loading={isLoading || isPlaceholderData}
          dataSource={data?.conteudo ?? []}
          scroll={{ x: 'max-content' }}
          pagination={{
            current: pagina + 1,
            pageSize: TAMANHO_PAGINA,
            total: data?.totalRegistros ?? 0,
            showSizeChanger: false,
            onChange: (novaPagina) => setPagina(novaPagina - 1),
            showTotal: (total) => `${total} recebível(is)`,
          }}
          summary={() => (
            <Table.Summary fixed>
              <Table.Summary.Row>
                <Table.Summary.Cell index={0} colSpan={5}>
                  <strong>Total da página (sem cancelados)</strong>
                </Table.Summary.Cell>
                <Table.Summary.Cell index={5} align="right">
                  <strong>{formatarReais(totais.bruto)}</strong>
                </Table.Summary.Cell>
                <Table.Summary.Cell index={6} align="right">
                  <strong>{formatarReais(totais.taxa)}</strong>
                </Table.Summary.Cell>
                <Table.Summary.Cell index={7} align="right">
                  <strong>{formatarReais(totais.liquido)}</strong>
                </Table.Summary.Cell>
                <Table.Summary.Cell index={8} colSpan={3} />
              </Table.Summary.Row>
            </Table.Summary>
          )}
          columns={[
            { title: 'Venda', dataIndex: 'dataVenda', render: formatarData },
            { title: 'Vencimento', dataIndex: 'dataVencimento', render: formatarData },
            { title: 'Modalidade', dataIndex: 'modalidade', render: (m: keyof typeof MODALIDADE_RECEBIVEL_LABEL) => MODALIDADE_RECEBIVEL_LABEL[m] },
            {
              title: 'Bandeira / Adquirente',
              key: 'bandeira',
              render: (_, r) => [r.bandeira, r.adquirente].filter(Boolean).join(' / ') || '—',
            },
            {
              title: 'NSU / Parcela',
              key: 'nsu',
              render: (_, r) => (
                <Tooltip title={r.autorizacao ? `Autorização ${r.autorizacao}` : undefined}>
                  {r.nsu || '—'} · {formatarParcela(r.parcela, r.totalParcelas)}
                </Tooltip>
              ),
            },
            { title: 'Bruto', dataIndex: 'valorBruto', align: 'right', render: (v: number) => formatarReais(v) },
            {
              title: 'Taxa',
              key: 'taxa',
              align: 'right',
              render: (_, r) => (
                <Tooltip title={`${duasCasas(r.percentualTaxa)}%`}>{formatarReais(r.valorTaxa)}</Tooltip>
              ),
            },
            { title: 'Líquido', dataIndex: 'valorLiquido', align: 'right', render: (v: number) => formatarReais(v) },
            {
              title: 'Situação',
              key: 'situacao',
              render: (_, r) => (
                <Space size={4} wrap>
                  <Tag color={COR_SITUACAO[r.situacao]}>{SITUACAO_RECEBIVEL_LABEL[r.situacao]}</Tag>
                  {r.situacao === 'CANCELADO' && r.dataRecebimento && (
                    <Tooltip
                      title={`A venda foi cancelada depois do repasse de ${formatarReais(r.valorRecebido ?? r.valorLiquido)}. O dinheiro segue na conta até a adquirente debitar: quando o débito aparecer no extrato, lance-o pela Conciliação Bancária (Gerar Ajuste).`}
                    >
                      <Tag color="warning">A devolver à adquirente</Tag>
                    </Tooltip>
                  )}
                  {r.conciliado && (
                    <Tooltip title={r.referenciaConciliacao ? `Ref.: ${r.referenciaConciliacao}` : undefined}>
                      <Tag color="success">Conciliado</Tag>
                    </Tooltip>
                  )}
                </Space>
              ),
            },
            { title: 'Recebido em', dataIndex: 'dataRecebimento', render: formatarData },
            {
              title: 'Ações',
              key: 'acoes',
              render: (_, r) => (
                <Space wrap>
                  {r.situacao === 'A_RECEBER' && (
                    <Tooltip title={podeLancar ? undefined : 'Você não tem permissão para lançar baixas'}>
                      <Button size="small" disabled={!podeLancar} onClick={() => setEmBaixa(r)}>
                        Baixar
                      </Button>
                    </Tooltip>
                  )}
                  {r.situacao === 'RECEBIDO' && !r.conciliado && (
                    <Tooltip title={podeLancar ? undefined : 'Você não tem permissão para conciliar'}>
                      <Button size="small" disabled={!podeLancar} onClick={() => setEmConciliacao(r)}>
                        Conciliar
                      </Button>
                    </Tooltip>
                  )}
                </Space>
              ),
            },
          ]}
        />
        <Flex gap={32} wrap style={{ marginTop: 16 }}>
          <Statistic title="Bruto (página)" value={formatarReais(totais.bruto)} />
          <Statistic title="Taxa (página)" value={formatarReais(totais.taxa)} />
          <Statistic title="Líquido (página)" value={formatarReais(totais.liquido)} />
        </Flex>
      </Card>

      <BaixarRecebivelModal recebivel={emBaixa} onClose={() => setEmBaixa(null)} />
      <ConciliarRecebivelModal recebivel={emConciliacao} onClose={() => setEmConciliacao(null)} />
    </Flex>
  )
}
