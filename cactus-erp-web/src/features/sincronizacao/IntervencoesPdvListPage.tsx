import { useState } from 'react'
import { Button, Card, Flex, Input, InputNumber, Table, Tag, Typography } from 'antd'
import dayjs from 'dayjs'
import { useIntervencoesPdv } from './queries'
import { TIPO_INTERVENCAO_LABEL, type IncidentesFiltro, type IntervencaoPdvResponse } from './types'

const { Title } = Typography
const TAMANHO_PAGINA = 10

/** Liberações pedidas ao atendente nos quiosques de autoatendimento: quando, por quê, quem liberou e quanto o cliente esperou.
 * Só consulta — alimentada pelo PDV (`PDV_INTERVENCAO`) pela sincronização. */
export default function IntervencoesPdvListPage() {
  const [filtro, setFiltro] = useState<IncidentesFiltro>({})
  const [pagina, setPagina] = useState(0)
  const { data, isLoading, isPlaceholderData, refetch, isFetching } = useIntervencoesPdv(filtro, pagina, TAMANHO_PAGINA)

  return (
    <Flex vertical gap={16}>
      <Title level={3} style={{ margin: 0 }}>
        Intervenções dos quiosques
      </Title>
      <Card>
        <Flex gap={12} wrap="wrap" style={{ marginBottom: 16 }}>
          <InputNumber
            placeholder="Loja (id)"
            min={1}
            onChange={(v) => {
              setFiltro((f) => ({ ...f, lojaId: v ?? undefined }))
              setPagina(0)
            }}
          />
          <Input
            allowClear
            style={{ width: 200 }}
            placeholder="Dispositivo"
            onChange={(e) => {
              setFiltro((f) => ({ ...f, dispositivoId: e.target.value || undefined }))
              setPagina(0)
            }}
          />
          <Button loading={isFetching} onClick={() => refetch()}>
            Atualizar
          </Button>
        </Flex>
        <Table<IntervencaoPdvResponse>
          rowKey="id"
          size="middle"
          loading={isLoading || isPlaceholderData}
          dataSource={data?.conteudo ?? []}
          pagination={{
            current: pagina + 1,
            pageSize: TAMANHO_PAGINA,
            total: data?.totalRegistros ?? 0,
            onChange: (p) => setPagina(p - 1),
            showTotal: (total) => `${total} intervenção(ões)`,
          }}
          columns={[
            {
              title: 'Data',
              dataIndex: 'dataSolicitacao',
              render: (v: string) => (v ? dayjs(v).format('DD/MM/YYYY HH:mm:ss') : '—'),
            },
            { title: 'Tipo', dataIndex: 'tipo', render: (v: string) => TIPO_INTERVENCAO_LABEL[v] ?? v },
            {
              title: 'Resultado',
              dataIndex: 'resultado',
              render: (v: string) => (v === 'L' ? <Tag color="success">Liberada</Tag> : <Tag color="default">Negada</Tag>),
            },
            { title: 'Liberado por', dataIndex: 'operadorLiberador', render: (v?: string | null) => v || '—' },
            {
              title: 'Espera',
              dataIndex: 'tempoEsperaMs',
              render: (v?: number | null) => (v == null ? '—' : `${(v / 1000).toFixed(1)} s`),
            },
            { title: 'Loja', dataIndex: 'lojaId', render: (v: number) => `#${v}` },
            { title: 'Dispositivo', dataIndex: 'dispositivoId' },
            { title: 'Caixa', dataIndex: 'caixa', render: (v?: string | null) => v || '—' },
            { title: 'Motivo', dataIndex: 'motivo', ellipsis: true },
          ]}
        />
      </Card>
    </Flex>
  )
}
