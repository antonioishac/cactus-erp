import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Button, Card, Flex, Select, Table, Tag, Typography } from 'antd'
import { PlusOutlined } from '@ant-design/icons'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import ProdutoResumoCell from '@shared/ui/ProdutoResumoCell'
import NovaOrdemModal from './NovaOrdemModal'
import { SITUACAO_ORDEM, useOrdens, type Ordem, type SituacaoOrdem } from './ordens'

export default function OrdensListPage() {
  const navigate = useNavigate()
  const { empresaAtivaId, authorities } = useAuth()
  const [situacao, setSituacao] = useState<SituacaoOrdem>()
  const [pagina, setPagina] = useState(1)
  const [tamanho, setTamanho] = useState(20)
  const [criando, setCriando] = useState(false)
  const { data, isLoading } = useOrdens(empresaAtivaId, situacao, pagina - 1, tamanho)

  return (
    <Flex vertical gap={16}>
      <Flex justify="space-between" align="center">
        <Typography.Title level={3} style={{ margin: 0 }}>
          Ordens de produção
        </Typography.Title>
        {empresaAtivaId && hasAuthority(authorities, 'PRODUCAO_GERENCIAR') && (
          <Button type="primary" icon={<PlusOutlined />} onClick={() => setCriando(true)}>
            Nova ordem
          </Button>
        )}
      </Flex>

      <Card>
        <Select<SituacaoOrdem>
          allowClear
          placeholder="Situação"
          style={{ width: 180, marginBottom: 16 }}
          value={situacao}
          onChange={(v) => {
            setSituacao(v)
            setPagina(1)
          }}
          options={Object.entries(SITUACAO_ORDEM).map(([value, s]) => ({
            value: value as SituacaoOrdem,
            label: s.label,
          }))}
        />
        <Table<Ordem>
          rowKey="id"
          loading={isLoading}
          dataSource={data?.conteudo ?? []}
          scroll={{ x: 'max-content' }}
          pagination={{
            current: pagina,
            pageSize: tamanho,
            total: data?.totalRegistros ?? 0,
            onChange: (p, t) => {
              setPagina(p)
              setTamanho(t)
            },
          }}
          onRow={(ordem) => ({
            style: { cursor: 'pointer' },
            onClick: () => navigate(`/producao/ordens/${ordem.id}`),
          })}
          columns={[
            { title: 'Ordem', dataIndex: 'id', width: 90 },
            {
              title: 'Produto',
              key: 'produto',
              render: (_, o) => <ProdutoResumoCell produtoId={o.produtoId} />,
            },
            { title: 'Planejada', dataIndex: 'quantidadePlanejada', align: 'right' },
            { title: 'Produzida', dataIndex: 'quantidadeProduzida', align: 'right' },
            { title: 'Refugo', dataIndex: 'quantidadeRefugo', align: 'right' },
            {
              title: 'Prevista para',
              dataIndex: 'dataPrevista',
              render: (d: string | null) => d?.split('-').reverse().join('/'),
            },
            {
              title: 'Situação',
              dataIndex: 'situacao',
              render: (s: SituacaoOrdem) => (
                <Tag color={SITUACAO_ORDEM[s].cor}>{SITUACAO_ORDEM[s].label}</Tag>
              ),
            },
          ]}
        />
      </Card>

      {criando && empresaAtivaId && (
        <NovaOrdemModal
          empresaId={empresaAtivaId}
          onFechar={() => setCriando(false)}
          onCriada={(id) => navigate(`/producao/ordens/${id}`)}
        />
      )}
    </Flex>
  )
}
