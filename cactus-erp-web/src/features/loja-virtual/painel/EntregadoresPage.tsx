import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { App, Button, Card, Flex, Form, Input, Modal, Select, Space, Switch, Table, Tag, Typography } from 'antd'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { moeda } from '@shared/format/moeda'
import { listarContasBancariasAtivas } from '@features/financeiro/api'
import SeletorLoja from '../SeletorLoja'
import { useTodasLojas } from '../queries'
import {
  useAcerto,
  useEntregadores,
  useFecharAcerto,
  useGerarLink,
  useRevogarLink,
  useSalvarEntregador,
  type Entregador,
  type EntregadorRequest,
} from './entregadorApi'

export default function EntregadoresPage() {
  const { message, modal } = App.useApp()
  const { authorities, lojaId: lojaDoUsuario } = useAuth()
  const podeGerenciar = hasAuthority(authorities, 'LOJA_GERENCIAR')
  const [lojaEscolhida, setLojaEscolhida] = useState<number>()
  const lojaId = lojaDoUsuario ?? lojaEscolhida
  const { data: entregadores, isLoading } = useEntregadores(lojaId)
  const salvar = useSalvarEntregador()
  const gerarLink = useGerarLink()
  const revogar = useRevogarLink()
  const [edicao, setEdicao] = useState<Partial<Entregador>>()
  const [acertando, setAcertando] = useState<Entregador>()
  const acerto = useAcerto(acertando?.id)
  const fechar = useFecharAcerto(acertando?.id)
  const [contaId, setContaId] = useState<number>()
  const [contaTaxaId, setContaTaxaId] = useState<number>()
  const empresaId = useTodasLojas().data?.find((l) => l.id === acertando?.lojaId)?.empresaId
  const contas = useQuery({
    queryKey: ['contas-ativas', empresaId],
    enabled: empresaId != null && hasAuthority(authorities, 'CAIXA_CONSULTAR'),
    queryFn: () => listarContasBancariasAtivas(empresaId!),
  })

  async function executar(acao: () => Promise<unknown>) {
    try {
      await acao()
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha na operação.')
    }
  }

  async function novoLink(e: Entregador) {
    const { token, expiraEm } = await gerarLink.mutateAsync(e.id)
    const url = `${window.location.origin}/entregador/${token}`
    modal.info({
      title: `Link de ${e.nome}`,
      content: (
        <>
          <Typography.Paragraph copyable>{url}</Typography.Paragraph>
          Vale até {dayjs(expiraEm).format('DD/MM HH:mm')}. O link anterior deixou de valer; este não será mostrado de novo.
        </>
      ),
    })
  }

  return (
    <Flex vertical gap={16}>
      <Card
        title="Entregadores"
        extra={
          <Space>
            {lojaDoUsuario == null && <SeletorLoja value={lojaEscolhida} onChange={setLojaEscolhida} />}
            {podeGerenciar && (
              <Button type="primary" disabled={lojaId == null} onClick={() => setEdicao({ ativo: true })}>
                Novo entregador
              </Button>
            )}
          </Space>
        }
      >
        <Table<Entregador>
          rowKey="id"
          loading={isLoading}
          dataSource={entregadores}
          pagination={false}
          columns={[
            { title: 'Nome', dataIndex: 'nome' },
            { title: 'Telefone', dataIndex: 'telefone' },
            { title: 'Situação', dataIndex: 'ativo', render: (v: boolean) => <Tag color={v ? 'success' : 'default'}>{v ? 'Ativo' : 'Inativo'}</Tag> },
            { title: 'Link válido até', dataIndex: 'linkExpiraEm', render: (v: string | null) => (v && dayjs(v).isAfter(dayjs()) ? dayjs(v).format('DD/MM HH:mm') : '—') },
            {
              title: 'Ações',
              render: (_, e) => (
                <Space wrap>
                  <Button size="small" onClick={() => { setContaId(undefined); setContaTaxaId(undefined); setAcertando(e) }}>Acerto</Button>
                  {podeGerenciar && (
                    <>
                      <Button size="small" onClick={() => setEdicao(e)}>Editar</Button>
                      <Button size="small" disabled={!e.ativo} onClick={() => executar(() => novoLink(e))}>Gerar link</Button>
                      <Button size="small" danger disabled={!e.linkExpiraEm} onClick={() => executar(() => revogar.mutateAsync(e.id))}>Revogar</Button>
                    </>
                  )}
                </Space>
              ),
            },
          ]}
        />
      </Card>

      <Modal title="Entregador" open={!!edicao} footer={null} destroyOnHidden onCancel={() => setEdicao(undefined)}>
        <Form<EntregadorRequest>
          layout="vertical"
          initialValues={edicao}
          onFinish={(v) => executar(async () => {
            await salvar.mutateAsync({ ...v, id: edicao?.id, lojaId })
            setEdicao(undefined)
          })}
        >
          <Form.Item name="nome" label="Nome" rules={[{ required: true, whitespace: true }]}>
            <Input maxLength={100} />
          </Form.Item>
          <Form.Item name="telefone" label="Telefone">
            <Input maxLength={20} />
          </Form.Item>
          <Form.Item name="ativo" label="Ativo" valuePropName="checked">
            <Switch />
          </Form.Item>
          <Button type="primary" htmlType="submit" loading={salvar.isPending}>Salvar</Button>
        </Form>
      </Modal>

      <Modal
        title={`Acerto de ${acertando?.nome ?? ''}`}
        open={!!acertando}
        width={640}
        onCancel={() => setAcertando(undefined)}
        okText="Fechar acerto"
        okButtonProps={{ disabled: !podeGerenciar || !acerto.data?.pedidos.length, loading: fechar.isPending }}
        onOk={() => executar(async () => {
          await fechar.mutateAsync({ pedidoIds: acerto.data!.pedidos.map((p) => p.pedidoId), contaBancariaId: contaId, contaTaxaId })
          message.success('Acerto fechado.')
          setAcertando(undefined)
        })}
      >
        <Table
          rowKey="pedidoId"
          size="small"
          loading={acerto.isLoading}
          dataSource={acerto.data?.pedidos}
          pagination={false}
          scroll={{ y: 300 }}
          columns={[
            { title: 'Pedido', dataIndex: 'pedidoId', render: (v: number) => `#${v}` },
            { title: 'Entregue em', dataIndex: 'entregueEm', render: (v: string) => dayjs(v).format('DD/MM HH:mm') },
            { title: 'Taxa', dataIndex: 'taxa', align: 'right', render: (v: number) => moeda(v) },
            { title: 'Dinheiro recebido', dataIndex: 'dinheiro', align: 'right', render: (v: number) => moeda(v) },
          ]}
        />
        {acerto.data && (
          <Typography.Paragraph style={{ marginTop: 12 }}>
            Taxas: {moeda(acerto.data.totalTaxas)} · Dinheiro: {moeda(acerto.data.totalDinheiro)} ·{' '}
            <strong>
              {acerto.data.saldo >= 0 ? `Entregador devolve ${moeda(acerto.data.saldo)}` : `Loja paga ${moeda(-acerto.data.saldo)}`}
            </strong>
          </Typography.Paragraph>
        )}
        {!!acerto.data?.totalDinheiro && contas.data && (
          <>
            <Select
              allowClear
              style={{ width: '100%' }}
              placeholder="Caixa/conta onde o dinheiro entrou"
              value={contaId}
              onChange={setContaId}
              options={contas.data.map((c) => ({ value: c.id, label: c.nome }))}
            />
            <Typography.Text type="secondary">
              Com a conta escolhida, os títulos em dinheiro são baixados nela.
            </Typography.Text>
          </>
        )}
        {!!acerto.data?.totalTaxas && contas.data && (
          <div style={{ marginTop: 12 }}>
            <Select
              allowClear
              style={{ width: '100%' }}
              placeholder="Caixa/conta de onde sai a taxa do entregador (opcional)"
              value={contaTaxaId}
              onChange={setContaTaxaId}
              options={contas.data.map((c) => ({ value: c.id, label: c.nome }))}
            />
            <Typography.Text type="secondary">Sem conta escolhida, a taxa não é lançada no financeiro.</Typography.Text>
          </div>
        )}
      </Modal>
    </Flex>
  )
}
