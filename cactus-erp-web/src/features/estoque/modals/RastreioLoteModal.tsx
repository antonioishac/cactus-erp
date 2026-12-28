import { useState } from 'react'
import { Alert, Button, Flex, Modal, Table, Typography } from 'antd'
import dayjs from 'dayjs'
import ProdutoResumoCell from '@shared/ui/ProdutoResumoCell'
import { useRastreioLote } from '../queries'

const { Title, Text } = Typography

/** Rastreio do lote: saldo, insumos consumidos na produção e saídas até a venda. */
export default function RastreioLoteModal({ loteId, onClose }: { loteId: number; onClose: () => void }) {
  const [id, setId] = useState(loteId)
  const { data, isLoading, isError } = useRastreioLote(id)

  return (
    <Modal open width={900} title={`Rastreio do lote ${data?.codigo ?? ''}`} footer={null} onCancel={onClose} loading={isLoading}>
      {isError && <Alert type="error" message="Não foi possível consultar o rastreio." />}
      {data && (
        <Flex vertical gap={12}>
          {id !== loteId && (
            <Button type="link" style={{ alignSelf: 'start', padding: 0 }} onClick={() => setId(loteId)}>
              Voltar ao lote inicial
            </Button>
          )}
          <ProdutoResumoCell produtoId={data.produtoId} />
          <Text>
            Saldo:{' '}
            {data.saldos.length ? data.saldos.map((s) => `${s.deposito}: ${s.quantidade}`).join(' · ') : 'sem saldo'}
          </Text>
          {data.insumos.length > 0 && (
            <>
              <Title level={5}>Insumos consumidos nas ordens de produção</Title>
              <Table
                size="small"
                rowKey={(i) => `${i.ordem}-${i.produtoId}-${i.loteId}`}
                dataSource={data.insumos}
                pagination={false}
                columns={[
                  { title: 'Ordem', dataIndex: 'ordem' },
                  { title: 'Insumo', key: 'produto', render: (_, i) => <ProdutoResumoCell produtoId={i.produtoId} /> },
                  {
                    title: 'Lote',
                    key: 'lote',
                    render: (_, i) =>
                      i.loteId ? (
                        <Button type="link" style={{ padding: 0 }} onClick={() => setId(i.loteId!)}>
                          {i.loteCodigo}
                        </Button>
                      ) : (
                        '—'
                      ),
                  },
                  { title: 'Quantidade', dataIndex: 'quantidade', align: 'right' },
                ]}
              />
            </>
          )}
          <Title level={5}>Movimentos do lote</Title>
          <Table
            size="small"
            rowKey={(m) => `${m.data}-${m.origem}-${m.origemId}-${m.deposito}`}
            dataSource={data.movimentos}
            pagination={{ pageSize: 10, hideOnSinglePage: true }}
            columns={[
              { title: 'Data', dataIndex: 'data', render: (v: string) => dayjs(v).format('DD/MM/YYYY HH:mm') },
              { title: 'Tipo', dataIndex: 'tipo' },
              { title: 'Origem', key: 'origem', render: (_, m) => `${m.origem}${m.origemId ? ` #${m.origemId}` : ''}` },
              { title: 'Depósito', dataIndex: 'deposito' },
              { title: 'Quantidade', dataIndex: 'quantidade', align: 'right' },
              { title: 'Observação', dataIndex: 'observacao' },
            ]}
          />
        </Flex>
      )}
    </Modal>
  )
}
