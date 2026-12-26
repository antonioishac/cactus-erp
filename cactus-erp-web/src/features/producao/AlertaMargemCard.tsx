import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Alert, Card, Select, Table, Typography } from 'antd'
import type { AppError } from '@shared/api/problemDetail'
import { duasCasas, moeda } from '@shared/format/moeda'
import { useAlertasMargem } from './queries'
import type { AlertaMargem, PerfilPreco } from './types'

export default function AlertaMargemCard({ perfis }: { perfis: PerfilPreco[] }) {
  const [perfilId, setPerfilId] = useState<number>()
  const { data, error, isFetching } = useAlertasMargem(perfilId)

  return (
    <Card title="Alerta de margem">
      <Select<number>
        placeholder="Perfil de preço"
        aria-label="Perfil de preço do alerta"
        style={{ width: 280, marginBottom: 16 }}
        value={perfilId}
        onChange={setPerfilId}
        options={perfis
          .filter((p) => p.situacao === 'ATIVO')
          .map((p) => ({ value: p.id, label: p.nome }))}
      />
      {error && <Alert type="error" showIcon title={(error as unknown as AppError).message} />}
      {data && (
        <Typography.Paragraph type="secondary">
          {data.itens.length} abaixo do lucro alvo, de {data.avaliadas} avaliadas.
          {data.naoAvaliadas > 0 &&
            ` ${data.naoAvaliadas} sem avaliação (sem preço, custo incompleto ou erro).`}
          {data.truncado && ' Só as 200 primeiras fichas foram verificadas.'}
        </Typography.Paragraph>
      )}
      {perfilId !== undefined && (
        <Table<AlertaMargem['itens'][number]>
          rowKey="fichaId"
          loading={isFetching}
          dataSource={data?.itens ?? []}
          scroll={{ x: 'max-content' }}
          columns={[
            {
              title: 'Ficha',
              dataIndex: 'descricao',
              render: (d: string, i) => <Link to={`/producao/fichas/${i.fichaId}`}>{d}</Link>,
            },
            { title: 'Custo', dataIndex: 'custoUnitario', align: 'right', render: moeda },
            { title: 'Preço atual', dataIndex: 'precoAtual', align: 'right', render: moeda },
            { title: 'Preço sugerido', dataIndex: 'precoSugerido', align: 'right', render: moeda },
            {
              title: 'Lucro atual %',
              dataIndex: 'margemAtualPercentual',
              align: 'right',
              render: duasCasas,
            },
          ]}
        />
      )}
    </Card>
  )
}
