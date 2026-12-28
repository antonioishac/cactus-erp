import { useState } from 'react'
import { App, Button, Card, Empty, Flex, Form, Input, InputNumber, Modal, Popconfirm, Select, Space, Table, Tag, Typography } from 'antd'
import { PlusOutlined } from '@ant-design/icons'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { lojaApi } from '@shared/api/httpClients'
import SeletorLoja from '../SeletorLoja'
import AutomacoesPushCard from './AutomacoesPushCard'
import { useTodasLojas } from '../queries'

const { Title, Text } = Typography

interface Campanha {
  id: number
  titulo: string
  segmento: string
  segmentoValor?: string
  agendadaPara: string
  situacao: 'AGENDADA' | 'ENVIADA' | 'CANCELADA'
  destinatarios: number
  enviados: number
  falhas: number
  abertos: number
  pedidos: number
  receita: number
  descadastros: number
}

interface Limites { porDia: number; porSemana: number; silencioDe: number; silencioAte: number }

const SEGMENTOS = [
  { value: 'TODOS', label: 'Todos que aceitam ofertas' },
  { value: 'COMPRARAM', label: 'Compraram nos últimos N dias' },
  { value: 'INATIVOS', label: 'Sem comprar há N dias' },
  { value: 'TICKET_MEDIO', label: 'Ticket médio a partir de R$' },
  { value: 'CATEGORIA', label: 'Compraram da categoria (código)' },
  { value: 'BAIRRO', label: 'Bairro de entrega' },
]
const DESTINOS = [
  { value: 'NENHUM', label: 'Só a mensagem' },
  { value: 'PRODUTO', label: 'Produto' },
  { value: 'CATEGORIA', label: 'Categoria' },
  { value: 'PROMOCAO', label: 'Promoções' },
  { value: 'CUPOM', label: 'Cupom' },
]

const base = (lojaId: number) => `/api/v1/lojas/${lojaId}/push`

export default function CampanhasPushPage() {
  const { message } = App.useApp()
  const { authorities } = useAuth()
  const podeGerenciar = hasAuthority(authorities, 'LOJA_GERENCIAR')
  const [escolhida, setEscolhida] = useState<number | undefined>(undefined)
  const { data: lojas } = useTodasLojas()
  const lojaId = escolhida ?? (lojas?.length === 1 ? lojas[0]?.id : undefined)
  const cliente = useQueryClient()
  const [nova, setNova] = useState(false)
  const [teste, setTeste] = useState<number | undefined>(undefined)
  const [email, setEmail] = useState('')
  const [form] = Form.useForm()
  const segmento = Form.useWatch('segmento', form)
  const destino = Form.useWatch('destinoTipo', form)

  const { data: campanhas = [], isLoading } = useQuery({
    queryKey: ['push-campanhas', lojaId],
    queryFn: async () => (await lojaApi.get<Campanha[]>(`${base(lojaId!)}/campanhas`)).data,
    enabled: lojaId !== undefined,
  })
  const { data: limites } = useQuery({
    queryKey: ['push-limites', lojaId],
    queryFn: async () => (await lojaApi.get<Limites>(`${base(lojaId!)}/limites`)).data,
    enabled: lojaId !== undefined,
  })
  const acao = useMutation({
    mutationFn: (executar: () => Promise<unknown>) => executar(),
    onSuccess: () => cliente.invalidateQueries({ predicate: (q) => String(q.queryKey[0]).startsWith('push-') }),
    onError: (e) => message.error(e instanceof Error ? e.message : 'Falha na operação.'),
  })

  async function criar() {
    const v = await form.validateFields()
    await acao.mutateAsync(() => lojaApi.post(`${base(lojaId!)}/campanhas`, {
      ...v,
      segmentoValor: v.segmentoValor?.trim(),
      agendadaPara: v.agendadaPara ? new Date(v.agendadaPara).toISOString() : null,
    }))
    setNova(false)
  }

  return (
    <Flex vertical gap={16}>
      <Flex justify="space-between" align="center" wrap gap={12}>
        <div>
          <Title level={3} style={{ margin: 0 }}>Campanhas no app</Title>
          <Text type="secondary">Só recebe quem aceitou ofertas no aplicativo.</Text>
        </div>
        <Flex gap={12}>
          <SeletorLoja value={lojaId} onChange={setEscolhida} />
          <Button type="primary" icon={<PlusOutlined />} disabled={!podeGerenciar || lojaId === undefined}
            onClick={() => { form.resetFields(); setNova(true) }}>
            Nova campanha
          </Button>
        </Flex>
      </Flex>

      {lojaId === undefined ? (
        <Card><Empty description="Selecione uma loja" /></Card>
      ) : (
        <>
          <Table<Campanha>
            rowKey="id" loading={isLoading} dataSource={campanhas} scroll={{ x: true }}
            columns={[
              { title: 'Título', dataIndex: 'titulo' },
              { title: 'Público', render: (_, c) => `${SEGMENTOS.find((s) => s.value === c.segmento)?.label ?? c.segmento} ${c.segmentoValor ?? ''}` },
              { title: 'Agendada para', render: (_, c) => new Date(c.agendadaPara).toLocaleString('pt-BR') },
              { title: 'Situação', render: (_, c) => <Tag color={c.situacao === 'ENVIADA' ? 'green' : c.situacao === 'AGENDADA' ? 'blue' : undefined}>{c.situacao}</Tag> },
              { title: 'Aparelhos', dataIndex: 'destinatarios' },
              { title: 'Enviados', dataIndex: 'enviados' },
              { title: 'Falhas', dataIndex: 'falhas' },
              { title: 'Abertos', dataIndex: 'abertos' },
              { title: 'Pedidos (24 h)', dataIndex: 'pedidos' },
              { title: 'Receita', render: (_, c) => c.receita.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' }) },
              { title: 'Descadastros', dataIndex: 'descadastros' },
              {
                title: '',
                render: (_, c) => podeGerenciar && (
                  <Space>
                    <Button size="small" onClick={() => setTeste(c.id)}>Testar</Button>
                    {c.situacao === 'AGENDADA' && (
                      <Popconfirm title="Cancelar esta campanha?" onConfirm={() => acao.mutate(() => lojaApi.post(`${base(lojaId)}/campanhas/${c.id}/cancelar`))}>
                        <Button size="small" danger>Cancelar</Button>
                      </Popconfirm>
                    )}
                  </Space>
                ),
              },
            ]}
          />
          <AutomacoesPushCard key={lojaId} lojaId={lojaId} podeGerenciar={podeGerenciar} />
          {limites && (
            <Card title="Limites de envio">
              <Form key={lojaId} layout="inline" initialValues={limites} disabled={!podeGerenciar}
                onFinish={(v: Limites) => acao.mutate(() => lojaApi.put(`${base(lojaId)}/limites`, v).then(() => message.success('Limites salvos.')))}>
                <Form.Item name="porDia" label="Por dia" rules={[{ required: true }]}><InputNumber min={1} max={20} /></Form.Item>
                <Form.Item name="porSemana" label="Por semana" rules={[{ required: true }]}><InputNumber min={1} max={100} /></Form.Item>
                <Form.Item name="silencioDe" label="Silêncio das (h)" rules={[{ required: true }]}><InputNumber min={0} max={23} /></Form.Item>
                <Form.Item name="silencioAte" label="até (h)" rules={[{ required: true }]}><InputNumber min={0} max={23} /></Form.Item>
                <Button htmlType="submit">Salvar</Button>
              </Form>
            </Card>
          )}
        </>
      )}

      <Modal title="Nova campanha" open={nova} onCancel={() => setNova(false)} onOk={() => void criar().catch(() => undefined)}
        okText="Criar" confirmLoading={acao.isPending}>
        <Form form={form} layout="vertical" initialValues={{ segmento: 'TODOS', destinoTipo: 'NENHUM' }}>
          <Form.Item name="titulo" label="Título" rules={[{ required: true }]}><Input maxLength={100} /></Form.Item>
          <Form.Item name="texto" label="Texto" rules={[{ required: true }]}><Input.TextArea maxLength={250} showCount /></Form.Item>
          <Form.Item name="imagemUrl" label="Imagem (endereço https)"><Input maxLength={500} /></Form.Item>
          <Form.Item name="destinoTipo" label="Ao tocar, abrir"><Select options={DESTINOS} /></Form.Item>
          {(destino === 'PRODUTO' || destino === 'CATEGORIA') && (
            <Form.Item name="destinoId" label="Código do destino" rules={[{ required: true }]}><InputNumber min={1} /></Form.Item>
          )}
          <Form.Item name="segmento" label="Público"><Select options={SEGMENTOS} /></Form.Item>
          {segmento !== 'TODOS' && (
            <Form.Item name="segmentoValor" label="Valor do público" rules={[{ required: true }]}><Input maxLength={80} /></Form.Item>
          )}
          <Form.Item name="agendadaPara" label="Agendar para (vazio = agora)"><Input type="datetime-local" /></Form.Item>
        </Form>
      </Modal>

      <Modal title="Testar campanha" open={teste !== undefined} onCancel={() => setTeste(undefined)} okText="Enviar"
        okButtonProps={{ disabled: !email.trim() }}
        onOk={() => acao.mutate(async () => {
          const { data } = await lojaApi.post<number>(`${base(lojaId!)}/campanhas/${teste}/testar`, { email })
          message.info(data ? `Enviado para ${data} aparelho(s).` : 'Este comprador não tem aparelho com ofertas ativadas.')
          setTeste(undefined)
        })}>
        <Input placeholder="E-mail de um comprador logado no app" value={email} onChange={(e) => setEmail(e.target.value)} />
      </Modal>
    </Flex>
  )
}
