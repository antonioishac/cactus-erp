import { useState } from 'react'
import { Alert, App, Button, Card, Flex, Form, Input, InputNumber, Popconfirm, Space, Table, Typography } from 'antd'
import { useCustosIa, useRemoverPrecoModelo, useSalvarPrecoModelo } from './credenciaisQueries'

const reais = (v: number) => v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL', maximumFractionDigits: 4 })
const numero = (v: number) => v.toLocaleString('pt-BR')

/** Consumo do mês em R$ e a tabela de preços por modelo (começa vazia; o administrador preenche). */
export function CustosIaCard({ podeGerenciar }: { podeGerenciar: boolean }) {
  const { message } = App.useApp()
  const { data, isLoading, error } = useCustosIa(podeGerenciar)
  const salvar = useSalvarPrecoModelo()
  const remover = useRemoverPrecoModelo()
  const [modelo, setModelo] = useState('')
  const [entrada, setEntrada] = useState<number | null>(null)
  const [saida, setSaida] = useState<number | null>(null)

  if (!podeGerenciar) return null

  const falhou = (e: unknown) => message.error(e instanceof Error ? e.message : 'Não foi possível salvar.')

  const aoSalvar = async () => {
    if (!modelo.trim() || entrada === null || saida === null) return
    try {
      await salvar.mutateAsync({ modelo: modelo.trim(), precoEntradaMilhao: entrada, precoSaidaMilhao: saida })
      setModelo('')
      setEntrada(null)
      setSaida(null)
    } catch (e) {
      falhou(e)
    }
  }

  if (error && !data) {
    return (
      <Card title="Custo por modelo no mês">
        <Alert type="error" showIcon title="Não foi possível carregar os custos" />
      </Card>
    )
  }

  return (
    <Card title="Custo por modelo no mês" loading={isLoading}>
      <Flex vertical gap={16}>
        <Table
          size="small"
          rowKey="modelo"
          pagination={false}
          dataSource={data?.consumo ?? []}
          locale={{ emptyText: 'Sem uso da chave própria neste mês' }}
          columns={[
            { title: 'Modelo', dataIndex: 'modelo' },
            { title: 'Tokens de entrada', dataIndex: 'tokensEntrada', render: numero },
            { title: 'Tokens de saída', dataIndex: 'tokensSaida', render: numero },
            { title: 'Custo', dataIndex: 'custo', render: (v: number | null) => (v === null ? 'sem preço' : reais(v)) },
          ]}
        />
        {data && data.custoTotal !== null && (
          <Typography.Text strong>
            Total: {reais(data.custoTotal)}
            {data.haModeloSemPreco ? ' (parcial: há modelo sem preço)' : ''}
          </Typography.Text>
        )}
        <Table
          size="small"
          rowKey="id"
          pagination={false}
          dataSource={data?.precos ?? []}
          locale={{ emptyText: 'Nenhum preço cadastrado' }}
          columns={[
            { title: 'Modelo', dataIndex: 'modelo' },
            { title: 'R$ por milhão (entrada)', dataIndex: 'precoEntradaMilhao', render: reais },
            { title: 'R$ por milhão (saída)', dataIndex: 'precoSaidaMilhao', render: reais },
            {
              title: '',
              key: 'acoes',
              render: (_, p) => (
                <Popconfirm title="Remover este preço?" okText="Remover" cancelText="Voltar" onConfirm={() => remover.mutateAsync(p.id).catch(falhou)}>
                  <Button type="link" danger>
                    Remover
                  </Button>
                </Popconfirm>
              ),
            },
          ]}
        />
        <Form onFinish={aoSalvar}>
          <Space wrap>
            <Input aria-label="Modelo do preço" placeholder="Modelo" value={modelo} maxLength={100} onChange={(e) => setModelo(e.target.value)} />
            <InputNumber aria-label="Preço de entrada" placeholder="R$ entrada" min={0} decimalSeparator="," value={entrada} onChange={setEntrada} />
            <InputNumber aria-label="Preço de saída" placeholder="R$ saída" min={0} decimalSeparator="," value={saida} onChange={setSaida} />
            <Button htmlType="submit" loading={salvar.isPending}>
              Salvar preço
            </Button>
          </Space>
        </Form>
      </Flex>
    </Card>
  )
}
