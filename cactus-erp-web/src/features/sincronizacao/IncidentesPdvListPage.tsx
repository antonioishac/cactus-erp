import { useState } from 'react'
import { Button, Card, Flex, Input, InputNumber, Table, Tag, Typography } from 'antd'
import dayjs from 'dayjs'
import { useIncidentesPdv } from './queries'
import type { IncidentePdvResponse, IncidentesFiltro } from './types'

const { Title, Paragraph } = Typography
const TAMANHO_PAGINA = 10

/** Erros e alertas dos terminais do PDV. O cliente informa o protocolo (PDV-AAAAMMDD-XXXXXX) e o suporte acha a ocorrência aqui,
 * com caixa, operador, versão e a pilha — sem ir até a loja. Só consulta; os textos já chegam mascarados do PDV. */
export default function IncidentesPdvListPage() {
  const [filtro, setFiltro] = useState<IncidentesFiltro>({})
  const [busca, setBusca] = useState('')
  const [pagina, setPagina] = useState(0)
  const { data, isLoading, isPlaceholderData, refetch, isFetching } = useIncidentesPdv(filtro, pagina, TAMANHO_PAGINA)

  const termo = busca.trim().toUpperCase()
  const linhas = (data?.conteudo ?? []).filter((i) => !termo || i.codigo?.toUpperCase().includes(termo))

  return (
    <Flex vertical gap={16}>
      <Title level={3} style={{ margin: 0 }}>
        Incidentes dos PDVs
      </Title>

      <Card>
        <Flex gap={12} wrap="wrap" style={{ marginBottom: 16 }}>
          <Input.Search
            allowClear
            style={{ width: 300 }}
            placeholder="Protocolo (ex.: PDV-20261218-7F3A2C)"
            onSearch={setBusca}
            onChange={(e) => !e.target.value && setBusca('')}
          />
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

        <Table<IncidentePdvResponse>
          rowKey="id"
          size="middle"
          loading={isLoading || isPlaceholderData}
          dataSource={linhas}
          pagination={{
            current: pagina + 1,
            pageSize: TAMANHO_PAGINA,
            total: data?.totalRegistros ?? 0,
            onChange: (p) => setPagina(p - 1),
            showTotal: (total) => `${total} incidente(s)`,
          }}
          expandable={{
            expandedRowRender: (i) => (
              <div>
                <Paragraph style={{ marginBottom: 8 }}>
                  <strong>Mensagem:</strong> {i.mensagem}
                </Paragraph>
                {i.detalhe ? (
                  <pre style={{ maxHeight: 320, overflow: 'auto', fontSize: 12, margin: 0, whiteSpace: 'pre-wrap' }}>{i.detalhe}</pre>
                ) : (
                  <Paragraph type="secondary">Sem pilha de erro.</Paragraph>
                )}
              </div>
            ),
          }}
          columns={[
            { title: 'Data', dataIndex: 'dataHora', render: (v: string) => (v ? dayjs(v).format('DD/MM/YYYY HH:mm:ss') : '—') },
            { title: 'Protocolo', dataIndex: 'codigo', render: (v: string) => <Typography.Text copyable>{v}</Typography.Text> },
            {
              title: 'Nível',
              dataIndex: 'nivel',
              render: (v: string) => <Tag color={v === 'ERRO' ? 'error' : 'warning'}>{v}</Tag>,
            },
            { title: 'Módulo', dataIndex: 'modulo' },
            { title: 'Loja', dataIndex: 'lojaId', render: (v: number) => `#${v}` },
            { title: 'Dispositivo', dataIndex: 'dispositivoId' },
            { title: 'Caixa', dataIndex: 'caixa', render: (v?: string | null) => v || '—' },
            { title: 'Operador', dataIndex: 'operador', render: (v?: string | null) => v || '—' },
            { title: 'Versão', dataIndex: 'versao', render: (v?: string | null) => v || '—' },
            { title: 'Mensagem', dataIndex: 'mensagem', ellipsis: true },
          ]}
        />
      </Card>
    </Flex>
  )
}
