import { useState } from 'react'
import { App, Button, Card, Flex, Input, Table, Typography } from 'antd'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { estoqueApi } from '@shared/api/httpClients'
import type { AppError } from '@shared/api/problemDetail'

interface Fechamento {
  id: number
  dataLimite: string | null
  observacao: string | null
  dataCriacao: string
  criadoPor: string | null
}

const data = (iso: string) => iso.split('-').reverse().join('/')

export default function FechamentoEstoqueCard({
  empresaId,
  podeGerenciar,
}: {
  empresaId: number
  podeGerenciar: boolean
}) {
  const { message } = App.useApp()
  const cache = useQueryClient()
  const chave = ['estoque', 'fechamentos', empresaId]
  const [limite, setLimite] = useState('')
  const [observacao, setObservacao] = useState('')
  const historico = useQuery({
    queryKey: chave,
    queryFn: async () =>
      (await estoqueApi.get<Fechamento[]>('/api/v1/fechamentos', { params: { empresaId } })).data,
  })
  const fechar = useMutation({
    mutationFn: (dataLimite: string | null) =>
      estoqueApi.post('/api/v1/fechamentos', { empresaId, dataLimite, observacao }),
    onSuccess: () => {
      setLimite('')
      setObservacao('')
      return cache.invalidateQueries({ queryKey: chave })
    },
    onError: (erro) => message.error((erro as unknown as AppError).message),
  })
  const atual = historico.data?.[0]?.dataLimite

  return (
    <Card title="Fechamento de período">
      <Typography.Paragraph>
        {atual ? `Fechado até ${data(atual)}.` : 'Nenhum período fechado.'} Até a data fechada não se
        estorna lançamento nem se aplica inventário.
      </Typography.Paragraph>
      {podeGerenciar && (
        <Flex gap={8} wrap="wrap" style={{ marginBottom: 16 }}>
          <Input
            type="date"
            aria-label="Fechar até"
            value={limite}
            onChange={(e) => setLimite(e.target.value)}
            style={{ width: 180 }}
          />
          <Input
            placeholder="Observação"
            maxLength={200}
            value={observacao}
            onChange={(e) => setObservacao(e.target.value)}
            style={{ width: 240 }}
          />
          <Button
            type="primary"
            disabled={!limite}
            loading={fechar.isPending}
            onClick={() => fechar.mutate(limite)}
          >
            Fechar período
          </Button>
          {atual && <Button onClick={() => fechar.mutate(null)}>Reabrir</Button>}
        </Flex>
      )}
      <Table<Fechamento>
        rowKey="id"
        size="small"
        pagination={false}
        loading={historico.isLoading}
        scroll={{ x: 'max-content' }}
        dataSource={historico.data ?? []}
        columns={[
          {
            title: 'Registrado em',
            dataIndex: 'dataCriacao',
            render: (d: string) => new Date(d).toLocaleString('pt-BR'),
          },
          { title: 'Por', dataIndex: 'criadoPor' },
          {
            title: 'Fechado até',
            dataIndex: 'dataLimite',
            render: (d: string | null) => (d ? data(d) : 'Reaberto'),
          },
          { title: 'Observação', dataIndex: 'observacao' },
        ]}
      />
    </Card>
  )
}
