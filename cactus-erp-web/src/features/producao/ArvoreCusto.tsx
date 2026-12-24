import { Table, Tag } from 'antd'
import { moeda } from '@shared/format/moeda'
import { ORIGEM_CUSTO_LABEL, type CustoNo } from './types'

type Linha = Omit<CustoNo, 'componentes'> & { chave: string; children?: Linha[] }

function linhas(nos: CustoNo[], prefixo: string): Linha[] {
  return nos.map(({ componentes, ...no }, i) => {
    const chave = `${prefixo}${i}`
    return {
      ...no,
      chave,
      children: componentes.length ? linhas(componentes, `${chave}.`) : undefined,
    }
  })
}

export default function ArvoreCusto({ componentes }: { componentes: CustoNo[] }) {
  return (
    <Table<Linha>
      rowKey="chave"
      size="small"
      pagination={false}
      scroll={{ x: 'max-content' }}
      expandable={{ defaultExpandAllRows: true }}
      dataSource={linhas(componentes, '')}
      columns={[
        { title: 'Insumo', key: 'insumo', render: (_, n) => `${n.codigoInterno} — ${n.nome}` },
        {
          title: 'Consumo',
          key: 'quantidade',
          align: 'right',
          render: (_, n) => `${n.quantidade} ${n.unidade}`,
        },
        { title: 'Perda %', dataIndex: 'perdaPercentual', align: 'right' },
        { title: 'Custo unitário', dataIndex: 'custoUnitario', align: 'right', render: moeda },
        { title: 'Custo total', dataIndex: 'custoTotal', align: 'right', render: moeda },
        {
          title: 'Origem do custo',
          dataIndex: 'origem',
          render: (_, n) => (
            <Tag color={n.completo ? undefined : 'error'}>
              {ORIGEM_CUSTO_LABEL[n.origem]}
              {!n.completo && n.origem === 'FICHA' ? ' (parcial)' : ''}
            </Tag>
          ),
        },
      ]}
    />
  )
}
