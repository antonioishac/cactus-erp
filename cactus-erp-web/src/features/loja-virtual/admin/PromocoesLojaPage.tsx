import { useState } from 'react'
import { App, Button, Card, DatePicker, Flex, Form, InputNumber, Select, Space, Table, Typography } from 'antd'
import { MinusCircleOutlined, PlusOutlined } from '@ant-design/icons'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import type { Dayjs } from 'dayjs'
import { moeda } from '@shared/format/moeda'
import SituacaoTag from '@shared/ui/SituacaoTag'
import { alterarSituacaoCupom, criarCupom, listarCupons } from '../api'
import { useTodasCategorias } from '../queries'
import { formatarValorCupom } from '../cupomUtils'
import type { CupomResponse } from '../types'
import LojaShell from './LojaShell'
import OfertasCard from './OfertasCard'

const { Text, Paragraph } = Typography

interface Faixa {
  minimo: number
  percentual: number
}
interface Valores {
  faixas: Faixa[]
  categoriaLojaId?: number
  validoAte?: Dayjs
}

function Promocoes({ lojaId, podeGerenciar }: { lojaId: number; podeGerenciar: boolean }) {
  const { message } = App.useApp()
  const queryClient = useQueryClient()
  const [form] = Form.useForm<Valores>()
  const [salvando, setSalvando] = useState(false)
  const { data: categorias = [] } = useTodasCategorias(lojaId)
  const { data } = useQuery({ queryKey: ['loja-promocoes', lojaId], queryFn: () => listarCupons(lojaId, 0, 200) })
  const automaticas = (data?.conteudo ?? []).filter((c) => c.automatico)
  const nomeCategoria = (id?: number) => categorias.find((c) => c.id === id)?.nome

  async function criar() {
    const v = await form.validateFields()
    const base = Date.now().toString(36).toUpperCase()
    setSalvando(true)
    try {
      for (const [i, f] of v.faixas.entries()) {
        await criarCupom({
          lojaId,
          codigo: `PROMO-${base}-${i + 1}`,
          tipo: 'PERCENTUAL',
          valor: f.percentual,
          valorMinimo: f.minimo > 0 ? f.minimo : undefined,
          validoAte: v.validoAte?.format('YYYY-MM-DD'),
          automatico: true,
          categoriaLojaId: v.categoriaLojaId,
        })
      }
      message.success('Promoção criada. Vale sozinha no checkout; o comprador recebe o melhor desconto.')
      form.resetFields()
      form.setFieldsValue({ faixas: [{ minimo: 100, percentual: 5 }] })
      void queryClient.invalidateQueries({ queryKey: ['loja-promocoes', lojaId] })
    } catch (e) {
      message.error(e instanceof Error ? e.message : 'Falha ao criar a promoção.')
    } finally {
      setSalvando(false)
    }
  }
  async function alternar(c: CupomResponse) {
    await alterarSituacaoCupom(c.id, c.situacao === 'ATIVO' ? 'INATIVO' : 'ATIVO')
    void queryClient.invalidateQueries({ queryKey: ['loja-promocoes', lojaId] })
  }

  return (
    <Flex vertical gap={16}>
      <Card title="Nova promoção automática">
        <Paragraph type="secondary">
          Descontos aplicados sem digitar código. Cadastre várias faixas para um desconto progressivo (ex.: 5% acima de R$ 100, 10% acima de
          R$ 200) — vale sempre a faixa que dá mais desconto. Escolha uma categoria para limitar a promoção a ela. Cupons com código e frete grátis
          acima de um valor ficam em Cupons e Frete.
        </Paragraph>
        <Form form={form} name="promocaoForm" layout="vertical" initialValues={{ faixas: [{ minimo: 100, percentual: 5 }] }} disabled={!podeGerenciar}>
          <Form.List name="faixas">
            {(campos, { add, remove }) => (
              <>
                {campos.map((campo) => (
                  <Space key={campo.key} align="baseline">
                    <Form.Item name={[campo.name, 'minimo']} label={campo.name === 0 ? 'Pedido a partir de (R$)' : undefined} rules={[{ required: true }]}>
                      <InputNumber min={0} />
                    </Form.Item>
                    <Form.Item name={[campo.name, 'percentual']} label={campo.name === 0 ? 'Desconto (%)' : undefined} rules={[{ required: true }]}>
                      <InputNumber min={0.01} max={100} />
                    </Form.Item>
                    {campos.length > 1 && <Button type="text" icon={<MinusCircleOutlined />} aria-label="Remover faixa" onClick={() => remove(campo.name)} />}
                  </Space>
                ))}
                <Button type="dashed" icon={<PlusOutlined />} onClick={() => add({ minimo: 200, percentual: 10 })} style={{ marginBottom: 16 }}>
                  Adicionar faixa
                </Button>
              </>
            )}
          </Form.List>
          <Flex gap={16} wrap>
            <Form.Item name="categoriaLojaId" label="Somente na categoria (opcional)">
              <Select allowClear placeholder="Pedido todo" style={{ width: 240 }} options={categorias.map((c) => ({ value: c.id, label: c.nome }))} />
            </Form.Item>
            <Form.Item name="validoAte" label="Válida até (opcional)">
              <DatePicker format="DD/MM/YYYY" />
            </Form.Item>
          </Flex>
          <Button type="primary" onClick={criar} loading={salvando} disabled={!podeGerenciar}>
            Criar promoção
          </Button>
        </Form>
      </Card>
      <Card title="Promoções automáticas cadastradas">
        <Table
          rowKey="id"
          size="small"
          dataSource={automaticas}
          pagination={false}
          columns={[
            { title: 'Desconto', render: (_, c) => <Text strong>{formatarValorCupom(c)}</Text> },
            { title: 'Pedido a partir de', dataIndex: 'valorMinimo', render: (v) => (v ? moeda(v) : 'qualquer valor') },
            { title: 'Escopo', render: (_, c) => nomeCategoria(c.categoriaLojaId) ?? (c.produtoLojaId ? `Produto #${c.produtoLojaId}` : 'Pedido todo') },
            { title: 'Validade', dataIndex: 'validoAte', render: (v) => v ?? 'sem prazo' },
            { title: 'Usos', dataIndex: 'usosRealizados' },
            { title: 'Situação', dataIndex: 'situacao', render: (s) => <SituacaoTag situacao={s} /> },
            {
              title: '',
              render: (_, c) => (
                <Button size="small" disabled={!podeGerenciar} onClick={() => alternar(c)}>
                  {c.situacao === 'ATIVO' ? 'Pausar' : 'Ativar'}
                </Button>
              ),
            },
          ]}
        />
      </Card>
    </Flex>
  )
}

export default function PromocoesLojaPage() {
  return (
    <LojaShell titulo="Promoções" descricao="Descontos automáticos, preço por horário e combos.">
      {(ctx) => (
        <Flex vertical gap={16}>
          <OfertasCard key={ctx.lojaId} {...ctx} />
          <Promocoes {...ctx} />
        </Flex>
      )}
    </LojaShell>
  )
}
