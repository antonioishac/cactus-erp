import { useState } from 'react'
import { App, Button, Card, DatePicker, Flex, Form, Input, InputNumber, Segmented, Select, Space, Table, TimePicker, Typography } from 'antd'
import { MinusCircleOutlined, PlusOutlined } from '@ant-design/icons'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import type { Dayjs } from 'dayjs'
import { moeda } from '@shared/format/moeda'
import SituacaoTag from '@shared/ui/SituacaoTag'
import { alterarSituacaoOferta, criarOferta, listarOfertas, listarProdutos, type OfertaResponse } from '../api'
import { useTodasCategorias } from '../queries'

const DIAS = ['Seg', 'Ter', 'Qua', 'Qui', 'Sex', 'Sáb', 'Dom']

interface Valores {
  tipo: 'HORARIO' | 'COMBO' | 'LEVE_PAGUE'
  pagueQuantidade?: number
  nome: string
  diasSemana?: number[]
  horario?: [Dayjs, Dayjs]
  periodo?: [Dayjs, Dayjs]
  descontoPercentual?: number
  categoriaLojaId?: number
  produtoLojaId?: number
  precoCombo?: number
  itens?: { varianteId: number; quantidade: number }[]
}

export default function OfertasCard({ lojaId, podeGerenciar }: { lojaId: number; podeGerenciar: boolean }) {
  const { message } = App.useApp()
  const queryClient = useQueryClient()
  const [form] = Form.useForm<Valores>()
  const [salvando, setSalvando] = useState(false)
  const tipo = Form.useWatch('tipo', form) ?? 'HORARIO'
  const { data: categorias = [] } = useTodasCategorias(lojaId)
  const { data: produtos } = useQuery({ queryKey: ['loja-ofertas-produtos', lojaId], queryFn: () => listarProdutos(lojaId, 0, 200) })
  const { data: ofertas = [] } = useQuery({ queryKey: ['loja-ofertas', lojaId], queryFn: () => listarOfertas(lojaId) })
  const listaProdutos = produtos?.conteudo ?? []
  const variantes = listaProdutos.flatMap((p) => p.variantes.map((v) => ({ value: v.id, label: `${p.nome} (${v.sku}) - ${moeda(v.precoVenda)}` })))
  const recarregar = () => queryClient.invalidateQueries({ queryKey: ['loja-ofertas', lojaId] })

  async function criar() {
    const { horario, periodo, ...dados } = await form.validateFields()
    setSalvando(true)
    try {
      await criarOferta({
        ...dados,
        itens: dados.tipo === 'LEVE_PAGUE' ? dados.itens?.slice(0, 1) : dados.itens,
        lojaId,
        horaInicio: horario?.[0].format('HH:mm'),
        horaFim: horario?.[1].format('HH:mm'),
        dataInicio: periodo?.[0].format('YYYY-MM-DD'),
        dataFim: periodo?.[1].format('YYYY-MM-DD'),
      })
      message.success('Oferta criada. O preço é calculado pelo servidor no site e no app.')
      form.resetFields()
      void recarregar()
    } catch (e) {
      message.error(e instanceof Error ? e.message : 'Falha ao criar a oferta.')
    } finally {
      setSalvando(false)
    }
  }

  const resumo = (o: OfertaResponse) => (o.tipo === 'COMBO'
    ? `Combo por ${moeda(o.precoCombo ?? 0)}`
    : o.tipo === 'LEVE_PAGUE'
      ? `Leve ${o.itens?.[0]?.quantidade} pague ${o.pagueQuantidade}`
      : `${o.descontoPercentual}% de desconto`)
  const quando = (o: OfertaResponse) =>
    [o.diasSemana?.length ? o.diasSemana.map((d) => DIAS[d - 1]).join(', ') : 'Todos os dias', o.horaInicio && `${o.horaInicio.slice(0, 5)} às ${o.horaFim?.slice(0, 5)}`]
      .filter(Boolean)
      .join(' · ')

  return (
    <Card title="Preço por horário e combos">
      <Flex vertical gap={16}>
        <Typography.Text type="secondary">
          Preço por horário dá desconto sobre o preço de venda nos dias e horas escolhidos (não acumula com o preço promocional: vale o menor).
          Combo cobra um preço fechado quando todos os itens estão no carrinho.
          Combos e leve X pague Y também valem no caixa, para itens ligados ao cadastro do ERP.
        </Typography.Text>
        <Form form={form} name="ofertaForm" layout="vertical" initialValues={{ tipo: 'HORARIO', itens: [{ quantidade: 1 }, { quantidade: 1 }] }} disabled={!podeGerenciar}>
          <Form.Item name="tipo">
            <Segmented options={[{ value: 'HORARIO', label: 'Preço por horário' }, { value: 'COMBO', label: 'Combo' }, { value: 'LEVE_PAGUE', label: 'Leve X pague Y' }]} />
          </Form.Item>
          <Flex gap={16} wrap>
            <Form.Item name="nome" label="Nome" rules={[{ required: true }]}>
              <Input maxLength={80} style={{ width: 240 }} />
            </Form.Item>
            <Form.Item name="diasSemana" label="Dias (vazio = todos)">
              <Select mode="multiple" style={{ minWidth: 240 }} options={DIAS.map((d, i) => ({ value: i + 1, label: d }))} />
            </Form.Item>
            <Form.Item name="horario" label="Horário (opcional)">
              <TimePicker.RangePicker format="HH:mm" order={false} />
            </Form.Item>
            <Form.Item name="periodo" label="Período (opcional)">
              <DatePicker.RangePicker format="DD/MM/YYYY" />
            </Form.Item>
          </Flex>
          {tipo === 'HORARIO' ? (
            <Flex gap={16} wrap>
              <Form.Item name="descontoPercentual" label="Desconto (%)" rules={[{ required: true }]}>
                <InputNumber min={1} max={90} />
              </Form.Item>
              <Form.Item name="categoriaLojaId" label="Somente na categoria">
                <Select allowClear placeholder="Todas" style={{ width: 220 }} options={categorias.map((c) => ({ value: c.id, label: c.nome }))} />
              </Form.Item>
              <Form.Item name="produtoLojaId" label="Somente no produto">
                <Select allowClear showSearch optionFilterProp="label" placeholder="Todos" style={{ width: 260 }} options={listaProdutos.map((p) => ({ value: p.id, label: p.nome }))} />
              </Form.Item>
            </Flex>
          ) : tipo === 'LEVE_PAGUE' ? (
            <Flex gap={16} wrap>
              <Form.Item name={['itens', 0, 'varianteId']} label="Item" rules={[{ required: true, message: 'Escolha o item' }]}>
                <Select showSearch optionFilterProp="label" style={{ width: 360 }} options={variantes} />
              </Form.Item>
              <Form.Item name={['itens', 0, 'quantidade']} label="Leve" rules={[{ required: true }]}>
                <InputNumber min={2} precision={0} />
              </Form.Item>
              <Form.Item name="pagueQuantidade" label="Pague" rules={[{ required: true }]}>
                <InputNumber min={1} precision={0} />
              </Form.Item>
            </Flex>
          ) : (
            <>
              <Form.List name="itens">
                {(campos, { add, remove }) => (
                  <>
                    {campos.map((campo) => (
                      <Space key={campo.key} align="baseline" wrap>
                        <Form.Item name={[campo.name, 'varianteId']} rules={[{ required: true, message: 'Escolha o item' }]}>
                          <Select showSearch optionFilterProp="label" placeholder="Item" style={{ width: 360 }} options={variantes} />
                        </Form.Item>
                        <Form.Item name={[campo.name, 'quantidade']} rules={[{ required: true }]}>
                          <InputNumber min={1} precision={0} />
                        </Form.Item>
                        <Button type="text" icon={<MinusCircleOutlined />} aria-label="Remover item" onClick={() => remove(campo.name)} />
                      </Space>
                    ))}
                    <Button type="dashed" icon={<PlusOutlined />} onClick={() => add({ quantidade: 1 })} style={{ marginBottom: 16 }}>
                      Adicionar item
                    </Button>
                  </>
                )}
              </Form.List>
              <Form.Item name="precoCombo" label="Preço do combo (R$)" rules={[{ required: true }]}>
                <InputNumber min={0.01} />
              </Form.Item>
            </>
          )}
          <Button type="primary" onClick={criar} loading={salvando} disabled={!podeGerenciar}>
            Criar oferta
          </Button>
        </Form>
        <Table
          rowKey="id"
          size="small"
          dataSource={ofertas}
          pagination={false}
          columns={[
            { title: 'Nome', dataIndex: 'nome' },
            { title: 'Oferta', render: (_, o) => resumo(o) },
            { title: 'Quando', render: (_, o) => quando(o) },
            { title: 'Situação', dataIndex: 'situacao', render: (s) => <SituacaoTag situacao={s} /> },
            {
              title: '',
              render: (_, o) => (
                <Button
                  size="small"
                  disabled={!podeGerenciar}
                  onClick={async () => {
                    await alterarSituacaoOferta(o.id, o.situacao === 'ATIVO' ? 'INATIVO' : 'ATIVO')
                    void recarregar()
                  }}
                >
                  {o.situacao === 'ATIVO' ? 'Pausar' : 'Ativar'}
                </Button>
              ),
            },
          ]}
        />
      </Flex>
    </Card>
  )
}
