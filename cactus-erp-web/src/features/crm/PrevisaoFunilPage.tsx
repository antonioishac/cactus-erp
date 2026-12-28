import { useState } from 'react'
import { Card, DatePicker, Flex, Table, Typography } from 'antd'
import type { Dayjs } from 'dayjs'
import dayjs from 'dayjs'
import { moeda } from '@shared/format/moeda'
import { useMotivosPerda, usePrevisaoFunil } from './queries'
import { CATEGORIA_PERDA_LABEL } from './types'

const { Title, Text } = Typography

export default function PrevisaoFunilPage() {
  const [periodo, setPeriodo] = useState<[Dayjs | null, Dayjs | null] | null>(null)
  const previsao = usePrevisaoFunil()
  const perdas = useMotivosPerda(periodo?.[0]?.format('YYYY-MM-DD'), periodo?.[1]?.format('YYYY-MM-DD'))

  return (
    <Flex vertical gap={16}>
      <Title level={3} style={{ margin: 0 }}>
        Previsão e Perdas
      </Title>

      <Card title="Previsão ponderada do funil">
        <Text type="secondary">Oportunidades abertas por mês previsto. Ponderado = valor × probabilidade.</Text>
        <Table
          rowKey={(l) => l.mes ?? 'sem-data'}
          loading={previsao.isLoading}
          dataSource={previsao.data}
          pagination={false}
          scroll={{ x: true }}
          columns={[
            { title: 'Mês', render: (_, l) => (l.mes ? dayjs(`${l.mes}-01`).format('MM/YYYY') : 'Sem previsão') },
            { title: 'Oportunidades', dataIndex: 'quantidade', align: 'right' },
            { title: 'Sem probabilidade', dataIndex: 'semProbabilidade', align: 'right' },
            { title: 'Valor total', dataIndex: 'valorTotal', align: 'right', render: (v: number) => moeda(v) },
            { title: 'Valor ponderado', dataIndex: 'valorPonderado', align: 'right', render: (v: number) => moeda(v) },
          ]}
        />
      </Card>

      <Card
        title="Motivos de perda"
        extra={<DatePicker.RangePicker format="DD/MM/YYYY" allowEmpty={[true, true]} value={periodo} onChange={setPeriodo} />}
      >
        <Table
          rowKey="categoria"
          loading={perdas.isLoading}
          dataSource={perdas.data}
          pagination={false}
          scroll={{ x: true }}
          columns={[
            { title: 'Motivo', render: (_, l) => CATEGORIA_PERDA_LABEL[l.categoria] },
            { title: 'Oportunidades perdidas', dataIndex: 'quantidade', align: 'right' },
            { title: 'Valor perdido', dataIndex: 'valorTotal', align: 'right', render: (v: number) => moeda(v) },
          ]}
        />
      </Card>
    </Flex>
  )
}
