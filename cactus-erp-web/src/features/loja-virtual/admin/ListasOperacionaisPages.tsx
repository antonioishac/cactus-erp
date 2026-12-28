import { useState } from 'react'
import { App, Button, Card, Flex, Input, InputNumber, Switch, Table, Tag, Typography } from 'antd'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import dayjs from 'dayjs'
import { moeda } from '@shared/format/moeda'
import SituacaoTag from '@shared/ui/SituacaoTag'
import LojaShell from './LojaShell'
import { ajustarEstoque, listarCarrinhosAbandonados, listarClientes, listarEstoque, type CarrinhoAbandonadoResumo, type EstoqueLinha } from './adminApi'

const data = (v?: string) => (v ? dayjs(v).format('DD/MM/YYYY HH:mm') : '—')

function Clientes({ lojaId }: { lojaId: number; podeGerenciar: boolean }) {
  const [q, setQ] = useState('')
  const [busca, setBusca] = useState('')
  const [pagina, setPagina] = useState(0)
  const { data: dados, isLoading } = useQuery({ queryKey: ['loja-clientes', lojaId, busca, pagina], queryFn: () => listarClientes(lojaId, busca, pagina) })
  return (
    <Card>
      <Input.Search
        allowClear
        placeholder="Buscar por nome ou e-mail"
        style={{ maxWidth: 360, marginBottom: 12 }}
        value={q}
        onChange={(e) => setQ(e.target.value)}
        onSearch={(v) => {
          setBusca(v)
          setPagina(0)
        }}
      />
      <Table
        rowKey="id"
        size="small"
        loading={isLoading}
        dataSource={dados?.conteudo}
        pagination={{ current: pagina + 1, pageSize: 20, total: dados?.totalRegistros, showSizeChanger: false, onChange: (p) => setPagina(p - 1) }}
        columns={[
          { title: 'Nome', dataIndex: 'nome' },
          { title: 'E-mail', dataIndex: 'email' },
          { title: 'Telefone', dataIndex: 'telefone', render: (v) => v ?? '—' },
          { title: 'Pedidos', dataIndex: 'pedidos', align: 'right' },
          { title: 'Total gasto', dataIndex: 'totalGasto', align: 'right', render: (v) => moeda(v) },
          { title: 'Última compra', dataIndex: 'ultimaCompra', render: data },
          { title: 'Cliente desde', dataIndex: 'dataCriacao', render: data },
        ]}
      />
    </Card>
  )
}

const LEMBRETE = {
  ENVIADO: { texto: 'enviado', cor: 'success' },
  PENDENTE: { texto: 'pendente', cor: 'default' },
  SEM_CONSENTIMENTO: { texto: 'sem consentimento', cor: 'default' },
  DESCADASTRADO: { texto: 'descadastrado', cor: 'warning' },
} as const

function Carrinhos({ lojaId }: { lojaId: number; podeGerenciar: boolean }) {
  const [pagina, setPagina] = useState(0)
  const { data: dados, isLoading } = useQuery({ queryKey: ['loja-abandonados', lojaId, pagina], queryFn: () => listarCarrinhosAbandonados(lojaId, pagina) })
  return (
    <Card>
      <Typography.Paragraph type="secondary">
        Quem informa o e-mail no carrinho recebe um lembrete automático (se ligado em Configurações → E-mails), no máximo um por dia e três por semana, com link para descadastrar.
      </Typography.Paragraph>
      <Table
        rowKey="id"
        size="small"
        loading={isLoading}
        dataSource={dados?.conteudo}
        pagination={{ current: pagina + 1, pageSize: 20, total: dados?.totalRegistros, showSizeChanger: false, onChange: (p) => setPagina(p - 1) }}
        columns={[
          { title: 'E-mail', dataIndex: 'email', render: (v) => v ?? <Tag>sem e-mail</Tag> },
          { title: 'Itens', dataIndex: 'itens', align: 'right' },
          { title: 'Valor', dataIndex: 'valor', align: 'right', render: (v) => moeda(v) },
          { title: 'Lembrete', dataIndex: 'situacaoLembrete', render: (v: CarrinhoAbandonadoResumo['situacaoLembrete']) => <Tag color={LEMBRETE[v]?.cor}>{LEMBRETE[v]?.texto}</Tag> },
          { title: 'Abandonado em', dataIndex: 'dataAtualizacao', render: data },
        ]}
      />
    </Card>
  )
}

function Estoque({ lojaId, podeGerenciar }: { lojaId: number; podeGerenciar: boolean }) {
  const { message } = App.useApp()
  const queryClient = useQueryClient()
  const [q, setQ] = useState('')
  const [busca, setBusca] = useState('')
  const [baixo, setBaixo] = useState(false)
  const [pagina, setPagina] = useState(0)
  const [edicao, setEdicao] = useState<Record<number, number | null>>({})
  const { data: dados, isLoading } = useQuery({ queryKey: ['loja-estoque', lojaId, busca, baixo, pagina], queryFn: () => listarEstoque(lojaId, busca, baixo, pagina) })
  const ajustar = useMutation({
    mutationFn: ({ id, qtd }: { id: number; qtd: number }) => ajustarEstoque(id, qtd),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['loja-estoque', lojaId] }),
  })
  async function salvarLinha(l: EstoqueLinha) {
    const qtd = edicao[l.varianteId]
    if (qtd == null) return
    try {
      await ajustar.mutateAsync({ id: l.varianteId, qtd })
      setEdicao((e) => {
        const { [l.varianteId]: _removido, ...resto } = e
        return resto
      })
      message.success('Estoque atualizado.')
    } catch (e) {
      message.error(e instanceof Error ? e.message : 'Falha ao ajustar.')
    }
  }
  return (
    <Card>
      <Flex gap={16} wrap align="center" style={{ marginBottom: 12 }}>
        <Input.Search
          allowClear
          placeholder="Produto ou SKU"
          style={{ maxWidth: 320 }}
          value={q}
          onChange={(e) => setQ(e.target.value)}
          onSearch={(v) => {
            setBusca(v)
            setPagina(0)
          }}
        />
        <Flex gap={8} align="center">
          <Switch
            checked={baixo}
            onChange={(v) => {
              setBaixo(v)
              setPagina(0)
            }}
          />
          <span>Só estoque baixo (≤ 5 disponíveis)</span>
        </Flex>
      </Flex>
      <Table
        rowKey="varianteId"
        size="small"
        loading={isLoading}
        dataSource={dados?.conteudo}
        pagination={{ current: pagina + 1, pageSize: 20, total: dados?.totalRegistros, showSizeChanger: false, onChange: (p) => setPagina(p - 1) }}
        columns={[
          { title: 'Produto', dataIndex: 'produto' },
          { title: 'SKU', dataIndex: 'sku' },
          { title: 'Reservado', dataIndex: 'reservado', align: 'right' },
          {
            title: 'Disponível',
            dataIndex: 'disponivel',
            align: 'right',
            render: (v: number) => <Tag color={v <= 0 ? 'error' : v <= 5 ? 'warning' : 'success'}>{v}</Tag>,
          },
          {
            title: 'Saldo',
            render: (_, l) => (
              <Flex gap={6}>
                <InputNumber
                  size="small"
                  min={0}
                  disabled={!podeGerenciar}
                  value={edicao[l.varianteId] ?? l.quantidade}
                  onChange={(v) => setEdicao((e) => ({ ...e, [l.varianteId]: v }))}
                  style={{ width: 90 }}
                />
                <Button size="small" type="primary" disabled={!podeGerenciar || edicao[l.varianteId] == null} loading={ajustar.isPending} onClick={() => salvarLinha(l)}>
                  Salvar
                </Button>
              </Flex>
            ),
          },
          { title: 'Situação', dataIndex: 'situacao', render: (s) => <SituacaoTag situacao={s} /> },
        ]}
      />
    </Card>
  )
}

export function ClientesLojaAdminPage() {
  return (
    <LojaShell titulo="Clientes" descricao="Quem comprou na sua loja, quantos pedidos e quanto gastou.">
      {(ctx) => <Clientes {...ctx} />}
    </LojaShell>
  )
}
export function CarrinhosAbandonadosPage() {
  return (
    <LojaShell titulo="Carrinhos abandonados" descricao="Oportunidades de venda que ficaram pelo caminho.">
      {(ctx) => <Carrinhos {...ctx} />}
    </LojaShell>
  )
}
export function EstoqueLojaPage() {
  return (
    <LojaShell titulo="Estoque da loja" descricao="Saldo por variante, do menor disponível para o maior; ajuste rápido do saldo.">
      {(ctx) => <Estoque {...ctx} />}
    </LojaShell>
  )
}
