import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Button, Card, Flex, Table, Tag, Tooltip, Typography } from 'antd'
import { EditOutlined, PlusOutlined } from '@ant-design/icons'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import LoteProdutosModal from './painel/LoteProdutosModal'
import SituacaoTag from '@shared/ui/SituacaoTag'
import AvisoFalhaLista from './AvisoFalhaLista'
import SeletorLoja from './SeletorLoja'
import { useProdutos, useUsoPlano } from './queries'
import type { ProdutoLojaResponse } from './types'

const { Title } = Typography
const TAMANHO_PAGINA = 10

export default function ProdutosListPage() {
  const navigate = useNavigate()
  const { authorities } = useAuth()
  const podeGerenciar = hasAuthority(authorities, 'LOJA_GERENCIAR')
  const [lojaId, setLojaId] = useState<number | undefined>(undefined)
  const [pagina, setPagina] = useState(0)
  const [selecionados, setSelecionados] = useState<number[]>([])
  const [emLote, setEmLote] = useState(false)

  const { data, isLoading, isPlaceholderData, error } = useProdutos(lojaId, pagina, TAMANHO_PAGINA)
  const { data: uso } = useUsoPlano(lojaId)

  return (
    <Flex vertical gap={16}>
      <Flex justify="space-between" align="center">
        <Title level={3} style={{ margin: 0 }}>
          Produtos
        </Title>
        <Tooltip title={podeGerenciar ? undefined : 'Você não tem permissão para gerenciar produtos'}>
          <Button
            type="primary"
            icon={<PlusOutlined />}
            disabled={!podeGerenciar}
            onClick={() => navigate('/loja-virtual/produtos/novo')}
          >
            Novo Produto
          </Button>
        </Tooltip>
      </Flex>

      <Card>
        <AvisoFalhaLista erro={error} lojaId={lojaId} />
        <Flex style={{ marginBottom: 16 }} align="center" gap={16} wrap="wrap">
          <SeletorLoja
            value={lojaId}
            onChange={(v) => {
              setLojaId(v)
              setPagina(0)
            }}
          />
          {uso && (
            <Typography.Text type="secondary">
              Plano {uso.plano}: {uso.produtos} {uso.limiteProdutos ? `de ${uso.limiteProdutos} produtos` : 'produtos (sem limite)'}
            </Typography.Text>
          )}
          {uso && uso.mensalidadesVencidas > 0 && (
            <Tag color="error">{uso.mensalidadesVencidas} mensalidade(s) vencida(s)</Tag>
          )}
        </Flex>

        {podeGerenciar && selecionados.length > 0 && (
          <Flex align="center" gap={12} style={{ marginBottom: 12 }}>
            <Typography.Text>{selecionados.length} selecionado(s)</Typography.Text>
            <Button icon={<EditOutlined />} onClick={() => setEmLote(true)}>Editar em lote</Button>
            <Button type="link" onClick={() => setSelecionados([])}>Limpar seleção</Button>
          </Flex>
        )}

        <Table<ProdutoLojaResponse>
          rowKey="id"
          rowSelection={podeGerenciar ? { selectedRowKeys: selecionados, onChange: (k) => setSelecionados(k as number[]), preserveSelectedRowKeys: true } : undefined}
          loading={isLoading || isPlaceholderData}
          dataSource={data?.conteudo ?? []}
          onRow={(produto) => ({
            style: { cursor: 'pointer' },
            onClick: (e) => {
              if ((e.target as HTMLElement).closest('.ant-table-selection-column')) return
              navigate(`/loja-virtual/produtos/${produto.id}`)
            },
          })}
          locale={{ emptyText: lojaId ? 'Nenhum produto' : 'Selecione uma loja (ou veja todos)' }}
          pagination={{
            current: pagina + 1,
            pageSize: TAMANHO_PAGINA,
            total: data?.totalRegistros ?? 0,
            onChange: (novaPagina) => setPagina(novaPagina - 1),
            showTotal: (total) => `${total} produto(s)`,
          }}
          columns={[
            { title: 'Nome', dataIndex: 'nome' },
            { title: 'Categoria', dataIndex: 'categoriaLojaNome' },
            { title: 'Marca', dataIndex: 'marca', render: (v) => v || '—' },
            { title: 'Variantes', key: 'variantes', render: (_, p) => p.variantes.length },
            { title: 'Situação', dataIndex: 'situacao', render: (v) => <SituacaoTag situacao={v} /> },
          ]}
        />
      </Card>
      {emLote && (
        <LoteProdutosModal
          lojaId={lojaId}
          produtoIds={selecionados}
          onClose={(aplicou) => {
            setEmLote(false)
            if (aplicou) setSelecionados([])
          }}
        />
      )}
    </Flex>
  )
}
