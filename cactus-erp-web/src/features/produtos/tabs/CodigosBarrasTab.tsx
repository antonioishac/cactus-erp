import { useState } from 'react'
import { App, Button, Flex, Input, InputNumber, Table, Typography } from 'antd'
import { DeleteOutlined, PlusOutlined } from '@ant-design/icons'
import type { ProdutoCodigoBarrasDTO } from '../types'

interface CodigosBarrasTabProps {
  codigos: ProdutoCodigoBarrasDTO[]
  onChange: (codigos: ProdutoCodigoBarrasDTO[]) => void
  somenteLeitura?: boolean
}

/** Códigos de embalagem além do GTIN principal (que fica em Dados Gerais e vale 1). */
export default function CodigosBarrasTab({ codigos, onChange, somenteLeitura }: CodigosBarrasTabProps) {
  const { message } = App.useApp()
  const [codigo, setCodigo] = useState('')
  const [fator, setFator] = useState<number | null>(null)
  const [descricao, setDescricao] = useState('')

  function adicionar() {
    if (!/^\d{6,14}$/.test(codigo)) return void message.warning('O código deve ter de 6 a 14 dígitos.')
    if (!fator || fator <= 0) return void message.warning('Informe quantas unidades de estoque o código representa.')
    if (codigos.some((c) => c.codigo === codigo)) return void message.warning('Código já incluído.')
    onChange([...codigos, { codigo, fator, descricao: descricao.trim() || undefined }])
    setCodigo('')
    setFator(null)
    setDescricao('')
  }

  return (
    <Flex vertical gap={16}>
      <Typography.Text type="secondary">
        Caixas, fardos e códigos alternativos. Cada leitura vale a quantidade informada, na unidade de estoque do produto.
      </Typography.Text>
      {!somenteLeitura && (
        <Flex gap={8} wrap="wrap">
          <Input aria-label="Código de barras" placeholder="Código de barras" maxLength={14} style={{ width: 200 }} value={codigo} onChange={(e) => setCodigo(e.target.value.trim())} onPressEnter={adicionar} />
          <InputNumber aria-label="Quantidade" placeholder="Quantidade" min={0.000001} style={{ width: 140 }} value={fator} onChange={setFator} />
          <Input aria-label="Descrição" placeholder="Descrição (ex.: Caixa com 12)" maxLength={60} style={{ width: 240 }} value={descricao} onChange={(e) => setDescricao(e.target.value)} onPressEnter={adicionar} />
          <Button icon={<PlusOutlined />} onClick={adicionar}>
            Adicionar código
          </Button>
        </Flex>
      )}
      <Table<ProdutoCodigoBarrasDTO>
        rowKey="codigo"
        size="small"
        pagination={false}
        dataSource={codigos}
        columns={[
          { title: 'Código', dataIndex: 'codigo' },
          { title: 'Quantidade', dataIndex: 'fator', align: 'right' },
          { title: 'Descrição', dataIndex: 'descricao' },
          ...(somenteLeitura
            ? []
            : [
                {
                  title: '',
                  key: 'acoes',
                  render: (_: unknown, item: ProdutoCodigoBarrasDTO) => (
                    <Button type="text" danger aria-label="Remover código" icon={<DeleteOutlined />} onClick={() => onChange(codigos.filter((c) => c.codigo !== item.codigo))} />
                  ),
                },
              ]),
        ]}
      />
    </Flex>
  )
}
