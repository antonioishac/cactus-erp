import { Card, Table } from 'antd'
import { useQuery } from '@tanstack/react-query'
import { moeda } from '@shared/format/moeda'
import { useEmpresa } from '@features/empresas/queries'
import { listarSaldoFiliais, type SaldoFilial } from './api'

export function NomeEmpresa({ id }: { id: number }) {
  const { data } = useEmpresa(id)
  return <>{data?.nomeFantasia || data?.razaoSocial || `Empresa ${id}`}</>
}

const colunas = [
  ['Físico', 'quantidade'],
  ['Reservado', 'quantidadeReservada'],
  ['Bloqueado', 'quantidadeBloqueada'],
  ['Disponível', 'quantidadeDisponivel'],
] as const

/** Saldo do produto em cada filial a que o usuário tem acesso. */
export default function SaldoFiliais({ produtoId }: { produtoId: number }) {
  const { data, isLoading, isError } = useQuery({
    queryKey: ['estoque', 'saldo-filiais', produtoId],
    queryFn: () => listarSaldoFiliais(produtoId),
  })
  const linhas = data ?? []
  const soma = (campo: (typeof colunas)[number][1]) =>
    Math.round(linhas.reduce((total, l) => total + Number(l[campo]), 0) * 1e6) / 1e6
  const comCusto = linhas.some((l) => l.custoMedioPonderado != null)

  return (
    <Card title="Todas as filiais" size="small">
      <Table<SaldoFilial>
        size="small"
        rowKey="depositoId"
        loading={isLoading}
        dataSource={linhas}
        pagination={false}
        locale={isError ? { emptyText: 'Não foi possível consultar as filiais' } : undefined}
        columns={[
          { title: 'Filial', dataIndex: 'empresaId', render: (id: number) => <NomeEmpresa id={id} /> },
          { title: 'Depósito', dataIndex: 'depositoNome' },
          ...colunas.map(([title, dataIndex]) => ({ title, dataIndex, align: 'right' as const })),
          ...(comCusto
            ? [{ title: 'Custo médio', dataIndex: 'custoMedioPonderado', align: 'right' as const,
                render: (v?: number) => (v == null ? '—' : moeda(v)) }]
            : []),
        ]}
        summary={() =>
          linhas.length > 0 && (
            <Table.Summary.Row>
              <Table.Summary.Cell index={0} colSpan={2}>Total</Table.Summary.Cell>
              {colunas.map(([, campo], i) => (
                <Table.Summary.Cell key={campo} index={i + 2} align="right">{soma(campo)}</Table.Summary.Cell>
              ))}
              {comCusto && <Table.Summary.Cell index={6} />}
            </Table.Summary.Row>
          )
        }
      />
    </Card>
  )
}
