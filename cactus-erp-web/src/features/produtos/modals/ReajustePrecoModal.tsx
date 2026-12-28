import { useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Checkbox, Flex, Form, InputNumber, Modal, Select, Table } from 'antd'
import { moeda } from '@shared/format/moeda'
import { reajustarPrecos, type ReajustePrecoResponse } from '../api'
import { useProdutoMarcas, useProdutoSubgrupos } from '../queries'
import type { ProdutosFiltro } from '../types'

interface Valores {
  produtoSubgrupoId?: number
  produtoMarcaId?: number
  percentual: number
  centavos?: number | null
  todosOsProdutos?: boolean
}

/** Reajuste em massa dos produtos do filtro atual da lista (nome), mais subgrupo e marca, com prévia obrigatória. */
export default function ReajustePrecoModal({ filtro, onClose }: { filtro: ProdutosFiltro; onClose: () => void }) {
  const { message } = App.useApp()
  const queryClient = useQueryClient()
  const [form] = Form.useForm<Valores>()
  const [previa, setPrevia] = useState<ReajustePrecoResponse>()
  const [enviando, setEnviando] = useState(false)
  const subgrupos = useProdutoSubgrupos()
  const marcas = useProdutoMarcas()
  const subgrupoId = Form.useWatch('produtoSubgrupoId', form)
  const marcaId = Form.useWatch('produtoMarcaId', form)
  const semFiltro = !filtro.nome && subgrupoId == null && marcaId == null

  async function enviar(simular: boolean) {
    const valores = await form.validateFields()
    setEnviando(true)
    try {
      const resposta = await reajustarPrecos({
        nome: filtro.nome,
        produtoSubgrupoId: valores.produtoSubgrupoId,
        produtoMarcaId: valores.produtoMarcaId,
        percentual: valores.percentual,
        centavos: valores.centavos ?? undefined,
        todosOsProdutos: !!valores.todosOsProdutos,
        simular,
      })
      if (simular) {
        setPrevia(resposta)
      } else {
        message.success(`${resposta.total} preço(s) reajustado(s).`)
        await queryClient.invalidateQueries()
        onClose()
      }
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha no reajuste de preços.')
    } finally {
      setEnviando(false)
    }
  }

  return (
    <Modal
      open
      width={720}
      title="Reajustar preços de venda"
      onCancel={onClose}
      footer={[
        <Button key="previa" loading={enviando} onClick={() => enviar(true)}>
          Ver prévia
        </Button>,
        <Button key="aplicar" type="primary" loading={enviando} disabled={!previa?.total} onClick={() => enviar(false)}>
          Aplicar em {previa?.total ?? 0} produto(s)
        </Button>,
      ]}
    >
      <Alert
        type="info"
        showIcon
        style={{ marginBottom: 16 }}
        title={filtro.nome ? `Produtos ativos com "${filtro.nome}" no nome.` : 'Sem busca por nome: filtre por subgrupo ou marca, ou confirme todos os produtos.'}
        description="O preço vale para todas as filiais e segue para o PDV."
      />
      <Form form={form} layout="vertical" onValuesChange={() => setPrevia(undefined)}>
        <Flex gap={12} wrap="wrap">
          <Form.Item name="produtoSubgrupoId" label="Subgrupo">
            <Select
              allowClear
              showSearch
              optionFilterProp="label"
              style={{ width: 240 }}
              options={subgrupos.data?.map((s) => ({ value: s.id, label: s.nome }))}
            />
          </Form.Item>
          <Form.Item name="produtoMarcaId" label="Marca">
            <Select
              allowClear
              showSearch
              optionFilterProp="label"
              style={{ width: 240 }}
              options={marcas.data?.map((m) => ({ value: m.id, label: m.nome }))}
            />
          </Form.Item>
          <Form.Item name="percentual" label="Percentual (negativo reduz)" rules={[{ required: true, message: 'Informe o percentual' }]}>
            <InputNumber min={-90} max={500} step={1} suffix="%" style={{ width: 180 }} />
          </Form.Item>
          <Form.Item name="centavos" label="Arredondar para final (centavos)">
            <InputNumber min={0} max={99} precision={0} placeholder="ex.: 90" style={{ width: 180 }} />
          </Form.Item>
        </Flex>
        {semFiltro && (
          <Form.Item
            name="todosOsProdutos"
            valuePropName="checked"
            rules={[{ validator: (_, v) => (v ? Promise.resolve() : Promise.reject(new Error('Confirme para continuar'))) }]}
          >
            <Checkbox>Reajustar todos os produtos ativos</Checkbox>
          </Form.Item>
        )}
      </Form>
      {previa && (
        <Table
          rowKey="produtoId"
          size="small"
          dataSource={previa.itens}
          pagination={{ pageSize: 8, showTotal: () => `${previa.total} produto(s) mudam de preço` }}
          columns={[
            { title: 'Produto', dataIndex: 'nome' },
            { title: 'Preço atual', dataIndex: 'precoAtual', align: 'right', render: (v: number) => moeda(v) },
            { title: 'Preço novo', dataIndex: 'precoNovo', align: 'right', render: (v: number) => moeda(v) },
          ]}
        />
      )}
    </Modal>
  )
}
