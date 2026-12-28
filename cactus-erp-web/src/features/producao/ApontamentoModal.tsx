import { useState } from 'react'
import { App, Button, Form, Input, InputNumber, Modal, Space } from 'antd'
import type { AppError } from '@shared/api/problemDetail'
import ProdutoResumoCell from '@shared/ui/ProdutoResumoCell'
import { apontar, type Ordem } from './ordens'
import { useAcao } from './queries'
import ProdutoSelect from './ProdutoSelect'

interface Campos {
  quantidadeBoa: number
  quantidadeRefugo?: number
  motivoRefugo?: string
  lote?: string
  validade?: string
  consumos?: Record<number, number | undefined>
  horas?: Record<number, number | undefined>
  coprodutos?: { produtoId: number; quantidade: number; percentualCusto?: number }[]
}

export default function ApontamentoModal({
  ordem,
  onFechar,
}: {
  ordem: Ordem
  onFechar: () => void
}) {
  const { message } = App.useApp()
  const [form] = Form.useForm<Campos>()
  const enviar = useAcao(apontar)
  // Uma chave por abertura: repetir o envio não baixa o estoque duas vezes.
  const [chave] = useState(() => `${Date.now()}-${Math.random().toString(36).slice(2)}`)
  const boa = Form.useWatch('quantidadeBoa', form) ?? 0
  const refugo = Form.useWatch('quantidadeRefugo', form) ?? 0
  const materiais = (ordem.materiais ?? []).filter((m) => m.quantidadePrevista > 0)

  const proporcional = (previsto: number, processada: number) =>
    Number(((previsto * processada) / ordem.quantidadePlanejada).toFixed(6))

  async function salvar(c: Campos) {
    const processada = c.quantidadeBoa + (c.quantidadeRefugo ?? 0)
    const informado = Object.values(c.consumos ?? {}).some((v) => v != null)
    const temHoras = Object.values(c.horas ?? {}).some((v) => v != null)
    try {
      const resultado = await enviar.mutateAsync({
        id: ordem.id,
        request: {
          chave,
          quantidadeBoa: c.quantidadeBoa,
          quantidadeRefugo: c.quantidadeRefugo ?? 0,
          motivoRefugo: c.motivoRefugo,
          lote: c.lote || undefined,
          coprodutos: c.coprodutos?.length ? c.coprodutos : undefined,
          validade: c.validade || undefined,
          consumos: informado
            ? materiais.map((m) => ({
                produtoId: m.produtoId,
                quantidade:
                  c.consumos?.[m.produtoId] ?? proporcional(m.quantidadePrevista, processada),
              }))
            : undefined,
          horas: temHoras
            ? (ordem.operacoes ?? []).map((o) => ({
                centroId: o.centroId,
                minutos: c.horas?.[o.centroId] ?? proporcional(o.minutosPrevistos, processada),
              }))
            : undefined,
        },
      })
      if (resultado.situacao === 'CONCLUIDO') message.success('Apontamento lançado.')
      else message.warning('Estoque indisponível: reprocesse o apontamento.')
      onFechar()
    } catch (erro) {
      // o modal fica aberto só quando nada foi gravado (ex.: validação); recusa do estoque fecha
      const { codigo, message: texto } = erro as AppError
      message.error(texto)
      if (codigo === 'PRODUCAO_ESTOQUE_RECUSOU') onFechar()
    }
  }

  return (
    <Modal
      open
      title="Apontar produção"
      okText="Lançar"
      confirmLoading={enviar.isPending}
      onOk={() => form.submit()}
      onCancel={onFechar}
    >
      <Form form={form} layout="vertical" onFinish={salvar}>
        <Form.Item name="quantidadeBoa" label="Quantidade boa" rules={[{ required: true }]}>
          <InputNumber min={0} decimalSeparator="," style={{ width: '100%' }} />
        </Form.Item>
        <Form.Item name="quantidadeRefugo" label="Refugo">
          <InputNumber min={0} decimalSeparator="," style={{ width: '100%' }} />
        </Form.Item>
        {refugo > 0 && (
          <Form.Item name="motivoRefugo" label="Motivo do refugo" rules={[{ required: true }]}>
            <Input maxLength={250} />
          </Form.Item>
        )}
        <Form.Item
          name="lote"
          label="Lote do produto acabado"
          extra="Com validade e sem lote, o código é gerado."
        >
          <Input maxLength={60} />
        </Form.Item>
        <Form.Item name="validade" label="Validade">
          <Input type="date" />
        </Form.Item>
        <p>Coprodutos e subprodutos (o rateio tira essa parte do custo do produto da ordem):</p>
        <Form.List name="coprodutos">
          {(campos, { add, remove }) => (
            <>
              {campos.map((campo) => (
                <Space key={campo.key} align="start" wrap>
                  <Form.Item
                    name={[campo.name, 'produtoId']}
                    rules={[{ required: true }]}
                    style={{ width: 240 }}
                  >
                    <ProdutoSelect placeholder="Produto" />
                  </Form.Item>
                  <Form.Item name={[campo.name, 'quantidade']} rules={[{ required: true }]}>
                    <InputNumber min={0.000001} decimalSeparator="," placeholder="Quantidade" />
                  </Form.Item>
                  <Form.Item name={[campo.name, 'percentualCusto']}>
                    <InputNumber
                      min={0}
                      max={99.99}
                      decimalSeparator=","
                      placeholder="% do custo"
                    />
                  </Form.Item>
                  <Button onClick={() => remove(campo.name)}>Remover</Button>
                </Space>
              ))}
              <Form.Item>
                <Button onClick={() => add()}>Adicionar coproduto</Button>
              </Form.Item>
            </>
          )}
        </Form.List>
        <p>Consumo real (em branco, usa o previsto proporcional):</p>
        {materiais.map((m) => (
          <Form.Item
            key={m.produtoId}
            name={['consumos', m.produtoId]}
            label={<ProdutoResumoCell produtoId={m.produtoId} />}
          >
            <InputNumber
              min={0}
              decimalSeparator=","
              style={{ width: '100%' }}
              placeholder={String(proporcional(m.quantidadePrevista, boa + refugo))}
            />
          </Form.Item>
        ))}
        {!!ordem.operacoes?.length && <p>Tempo real em minutos (em branco, usa o previsto):</p>}
        {ordem.operacoes?.map((o) => (
          <Form.Item key={o.centroId} name={['horas', o.centroId]} label={o.centro}>
            <InputNumber
              min={0}
              decimalSeparator=","
              style={{ width: '100%' }}
              placeholder={String(proporcional(o.minutosPrevistos, boa + refugo))}
            />
          </Form.Item>
        ))}
      </Form>
    </Modal>
  )
}
