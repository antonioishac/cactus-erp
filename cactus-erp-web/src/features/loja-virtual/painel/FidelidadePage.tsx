import { useState } from 'react'
import { App, Button, Card, Empty, Flex, Form, InputNumber, Modal, Switch, Table, Typography } from 'antd'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { lojaApi } from '@shared/api/httpClients'
import SeletorLoja from '../SeletorLoja'
import { useTodasLojas } from '../queries'

const { Title, Text } = Typography

type Programa = Record<string, number | boolean>
interface Conta { clienteId: number; nome: string; email: string; pontos: number; selos: number; credito: number }
interface Lancamento { carteira: string; valor: number; descricao: string; criadoEm: string }

const GRUPOS: { titulo: string; ativo: string; campos: [string, string, number, number?][] }[] = [
  { titulo: 'Pontos', ativo: 'pontosAtivo', campos: [['pontosPorReal', 'Pontos por R$ 1', 0], ['valorPonto', 'Valor de 1 ponto (R$)', 0], ['resgateMinimo', 'Resgate mínimo (pontos)', 1]] },
  { titulo: 'Cartão de selos', ativo: 'selosAtivo', campos: [['selosNecessarios', 'Selos para completar', 2, 100], ['seloPedidoMinimo', 'Pedido mínimo por selo (R$)', 0], ['seloPremio', 'Prêmio em crédito (R$)', 0]] },
  { titulo: 'Cashback', ativo: 'cashbackAtivo', campos: [['cashbackPercentual', 'Cashback (%)', 0, 50]] },
  { titulo: 'Indique um amigo', ativo: 'indicacaoAtivo', campos: [['indicacaoBonusIndicador', 'Crédito de quem indica (R$)', 0], ['indicacaoBonusIndicado', 'Crédito do amigo (R$)', 0], ['indicacaoPedidoMinimo', 'Primeira compra mínima (R$)', 0], ['indicacaoMaximo', 'Máximo de indicações premiadas', 0]] },
]

const reais = (v: number) => v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })

export default function FidelidadePage() {
  const { message } = App.useApp()
  const { authorities } = useAuth()
  const podeGerenciar = hasAuthority(authorities, 'LOJA_GERENCIAR')
  const [escolhida, setEscolhida] = useState<number | undefined>(undefined)
  const { data: lojas } = useTodasLojas()
  const lojaId = escolhida ?? (lojas?.length === 1 ? lojas[0]?.id : undefined)
  const [conta, setConta] = useState<Conta | undefined>(undefined)
  const cliente = useQueryClient()
  const base = `/api/v1/lojas/${lojaId}/fidelidade`
  const programa = useQuery({
    queryKey: ['fidelidade', lojaId],
    enabled: !!lojaId,
    queryFn: async () => (await lojaApi.get<Programa>(`${base}/programa`)).data,
  })
  const contas = useQuery({
    queryKey: ['fidelidade-contas', lojaId],
    enabled: !!lojaId,
    queryFn: async () => (await lojaApi.get<Conta[]>(`${base}/contas`)).data,
  })
  const extrato = useQuery({
    queryKey: ['fidelidade-extrato', lojaId, conta?.clienteId],
    enabled: !!conta,
    queryFn: async () => (await lojaApi.get<Lancamento[]>(`${base}/contas/${conta!.clienteId}/extrato`)).data,
  })
  const salvar = useMutation({
    mutationFn: (dados: Programa) => lojaApi.put(`${base}/programa`, dados),
    onSuccess: () => {
      message.success('Programa salvo.')
      return cliente.invalidateQueries({ queryKey: ['fidelidade', lojaId] })
    },
    onError: (e) => message.error(e instanceof Error ? e.message : 'Falha na operação.'),
  })

  return (
    <Flex vertical gap={16}>
      <Title level={3} style={{ margin: 0 }}>Fidelidade e indicação</Title>
      <SeletorLoja value={lojaId} onChange={setEscolhida} />
      {!lojaId ? <Empty description="Escolha a loja" /> : (
        <>
          {programa.data && (
            <Form key={lojaId} layout="vertical" initialValues={programa.data} disabled={!podeGerenciar}
              onFinish={(v: Programa) => salvar.mutate({ ...programa.data, ...v })}>
              <Flex vertical gap={12}>
                <Text type="secondary">Tudo começa desligado. Os ganhos valem quando o pedido é entregue e são desfeitos em cancelamento ou devolução.</Text>
                {GRUPOS.map((g) => (
                  <Card key={g.ativo} size="small" title={g.titulo}>
                    <Flex gap={12} wrap>
                      <Form.Item name={g.ativo} label="Ligado" valuePropName="checked"><Switch /></Form.Item>
                      {g.campos.map(([nome, rotulo, min, max]) => (
                        <Form.Item key={nome} name={nome} label={rotulo} rules={[{ required: true }]}>
                          <InputNumber min={min} max={max} style={{ width: 180 }} />
                        </Form.Item>
                      ))}
                    </Flex>
                  </Card>
                ))}
                <Form.Item name="usoMaximoPercentual" label="Quanto do pedido pode ser pago com saldo (%)">
                  <InputNumber min={1} max={100} />
                </Form.Item>
                <Button type="primary" htmlType="submit" loading={salvar.isPending} style={{ alignSelf: 'flex-start' }}>Salvar</Button>
              </Flex>
            </Form>
          )}
          <Card title="Saldos dos clientes">
            <Table<Conta> rowKey="clienteId" dataSource={contas.data ?? []} loading={contas.isLoading} scroll={{ x: true }}
              columns={[
                { title: 'Cliente', dataIndex: 'nome' },
                { title: 'E-mail', dataIndex: 'email' },
                { title: 'Pontos', dataIndex: 'pontos' },
                { title: 'Selos', dataIndex: 'selos' },
                { title: 'Crédito', dataIndex: 'credito', render: reais },
                { title: '', render: (_, c) => <Button type="link" onClick={() => setConta(c)}>Extrato</Button> },
              ]} />
          </Card>
        </>
      )}
      <Modal open={!!conta} title={`Extrato · ${conta?.nome ?? ''}`} footer={null} onCancel={() => setConta(undefined)} width={700}>
        <Table<Lancamento> rowKey={(l) => `${l.criadoEm}${l.carteira}${l.descricao}`} size="small" loading={extrato.isLoading}
          dataSource={extrato.data ?? []}
          columns={[
            { title: 'Data', dataIndex: 'criadoEm', render: (v: string) => new Date(v).toLocaleString('pt-BR') },
            { title: 'Descrição', dataIndex: 'descricao' },
            { title: 'Valor', render: (_, l) => (l.carteira === 'CREDITO' ? reais(l.valor) : `${l.valor} ${l.carteira.toLowerCase()}`) },
          ]} />
      </Modal>
    </Flex>
  )
}
