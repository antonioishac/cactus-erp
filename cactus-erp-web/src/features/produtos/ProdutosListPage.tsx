import { moeda } from '@shared/format/moeda'
import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Button, Card, Flex, Input, Table, Typography } from 'antd'
import { PlusOutlined, PrinterOutlined } from '@ant-design/icons'
import EtiquetasModal from '@shared/etiquetas/EtiquetasModal'
import SituacaoTag from '@shared/ui/SituacaoTag'
import ExportarRelatorioButtons from '@shared/ui/ExportarRelatorioButtons'
import { exportarProdutosCadastro } from './api'
import ReajustePrecoModal from './modals/ReajustePrecoModal'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { useProdutos } from './queries'
import type { ProdutoResponse, ProdutosFiltro } from './types'

const { Title } = Typography
const TAMANHO_PAGINA = 10

export default function ProdutosListPage() {
  const navigate = useNavigate()
  const [filtro, setFiltro] = useState<ProdutosFiltro>({})
  const [pagina, setPagina] = useState(0)
  const [selecionados, setSelecionados] = useState<number[]>([])
  const [imprimindo, setImprimindo] = useState(false)
  const [reajustando, setReajustando] = useState(false)
  const { authorities } = useAuth()
  const podeEditar = hasAuthority(authorities, 'CADASTRO_PRODUTO_EDITAR')

  const { data, isLoading, isPlaceholderData } = useProdutos(filtro, pagina, TAMANHO_PAGINA)

  return (
    <Flex vertical gap={16}>
      <Flex justify="space-between" align="center">
        <Title level={3} style={{ margin: 0 }}>
          Produtos
        </Title>
        <Flex gap={8}>
          <Button icon={<PrinterOutlined />} disabled={selecionados.length === 0} onClick={() => setImprimindo(true)}>
            Etiquetas ({selecionados.length})
          </Button>
          {podeEditar && <Button onClick={() => setReajustando(true)}>Reajustar preços</Button>}
          <Button type="primary" icon={<PlusOutlined />} onClick={() => navigate('/cadastro-base/produtos/novo')}>
            Novo Produto
          </Button>
        </Flex>
      </Flex>

      <Card>
        <Flex gap={12} wrap="wrap" style={{ marginBottom: 16 }}>
          <Input.Search
            placeholder="Buscar por nome"
            allowClear
            style={{ maxWidth: 320 }}
            onSearch={(valor) => {
              setFiltro((f) => ({ ...f, nome: valor || undefined }))
              setPagina(0)
            }}
          />
          <Input.Search
            placeholder="Buscar por código interno"
            allowClear
            style={{ maxWidth: 260 }}
            onSearch={(valor) => {
              setFiltro((f) => ({ ...f, codigoInterno: valor || undefined }))
              setPagina(0)
            }}
          />
          <Input.Search
            placeholder="Buscar por GTIN"
            allowClear
            style={{ maxWidth: 220 }}
            onSearch={(valor) => {
              setFiltro((f) => ({ ...f, gtin: valor || undefined }))
              setPagina(0)
            }}
          />
          <ExportarRelatorioButtons onExportar={(formato) => exportarProdutosCadastro(filtro, formato)} />
        </Flex>

        <Table<ProdutoResponse>
          rowKey="id"
          rowSelection={{
            selectedRowKeys: selecionados,
            preserveSelectedRowKeys: true,
            onChange: (chaves) => setSelecionados(chaves as number[]),
            onCell: () => ({ onClick: (e) => e.stopPropagation() }),
          }}
          loading={isLoading || isPlaceholderData}
          dataSource={data?.conteudo ?? []}
          onRow={(produto) => ({
            style: { cursor: 'pointer' },
            onClick: () => navigate(`/cadastro-base/produtos/${produto.id}`),
          })}
          pagination={{
            current: pagina + 1,
            pageSize: TAMANHO_PAGINA,
            total: data?.totalRegistros ?? 0,
            onChange: (novaPagina) => setPagina(novaPagina - 1),
            showTotal: (total) => `${total} produto(s)`,
          }}
          columns={[
            { title: 'Código', dataIndex: 'codigoInterno', width: 120 },
            { title: 'Nome', dataIndex: 'nome' },
            { title: 'Subgrupo', dataIndex: 'produtoSubgrupoNome', render: (v) => v || '—' },
            { title: 'Marca', dataIndex: 'produtoMarcaNome', render: (v) => v || '—' },
            {
              title: 'Valor de venda',
              dataIndex: 'valorVenda',
              render: (v?: number) => (v != null ? moeda(v) : '—'),
            },
            {
              title: 'Situação',
              dataIndex: 'situacao',
              render: (situacao) => <SituacaoTag situacao={situacao} />,
            },
          ]}
        />
      </Card>
      {reajustando && <ReajustePrecoModal filtro={filtro} onClose={() => setReajustando(false)} />}
      {imprimindo && <EtiquetasModal itens={selecionados.map((produtoId) => ({ produtoId, quantidade: 1 }))} onClose={() => setImprimindo(false)} />}
    </Flex>
  )
}
