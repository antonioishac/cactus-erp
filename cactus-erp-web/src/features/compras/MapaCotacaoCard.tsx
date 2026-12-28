import { Card, Table, Tag, Typography } from 'antd'
import { moeda } from '@shared/format/moeda'
import ProdutoResumoCell from '@shared/ui/ProdutoResumoCell'
import { FornecedorResumoCell } from './ResumoCells'
import { montarMapaCotacao, type LinhaMapaCotacao } from './mapaCotacao'
import type { FornecedorCotacaoResponse } from './types'

export default function MapaCotacaoCard({ fornecedores }: { fornecedores: FornecedorCotacaoResponse[] }) {
  return (
    <Card title="Mapa comparativo (preço unitário com desconto)">
      <Table<LinhaMapaCotacao>
        rowKey="produtoId"
        size="small"
        pagination={false}
        scroll={{ x: 'max-content' }}
        dataSource={montarMapaCotacao(fornecedores)}
        columns={[
          { title: 'Produto', key: 'produto', render: (_, linha) => <ProdutoResumoCell produtoId={linha.produtoId} /> },
          ...fornecedores.map((fornecedor) => ({
            title: <FornecedorResumoCell fornecedorId={fornecedor.fornecedorId} />,
            key: String(fornecedor.id),
            align: 'right' as const,
            render: (_: unknown, linha: LinhaMapaCotacao) => {
              const oferta = linha.ofertas[fornecedor.id]
              if (!oferta) return <Typography.Text type="secondary">não cotou</Typography.Text>
              return oferta.melhor ? <Tag color="success">{moeda(oferta.unitarioLiquido)}</Tag> : moeda(oferta.unitarioLiquido)
            },
          })),
        ]}
      />
    </Card>
  )
}
