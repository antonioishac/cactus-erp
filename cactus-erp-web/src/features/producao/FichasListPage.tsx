import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { App, Button, Card, Flex, Popconfirm, Input, Select, Table, Tag, Typography } from 'antd'
import { PlusOutlined, SyncOutlined } from '@ant-design/icons'
import { useMutation } from '@tanstack/react-query'
import { republicarMontagem } from './api'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import ProdutoResumoCell from '@shared/ui/ProdutoResumoCell'
import SituacaoTag from '@shared/ui/SituacaoTag'
import { useFichas } from './queries'
import OndeUsadoModal from './OndeUsadoModal'
import { TIPO_FICHA_LABEL, type Ficha, type SituacaoFicha, type TipoFicha } from './types'

const { Title } = Typography

export default function FichasListPage() {
  const navigate = useNavigate()
  const { empresaAtivaId, authorities } = useAuth()
  const { message } = App.useApp()
  const republicar = useMutation({
    mutationFn: republicarMontagem,
    onSuccess: (n) => message.success(`${n} produto(s) de montagem reenviados ao estoque`),
    onError: () => message.error('Não foi possível republicar. Tente novamente.'),
  })
  const [descricao, setDescricao] = useState<string>()
  const [tipo, setTipo] = useState<TipoFicha>()
  const [situacao, setSituacao] = useState<SituacaoFicha | undefined>('ATIVO')
  const [pagina, setPagina] = useState(1)
  const [tamanho, setTamanho] = useState(20)
  const filtro = empresaAtivaId
    ? { empresaId: empresaAtivaId, descricao, tipo, situacao }
    : undefined
  const { data, isLoading } = useFichas(filtro, pagina - 1, tamanho)

  return (
    <Flex vertical gap={16}>
      <Flex justify="space-between" align="center">
        <Title level={3} style={{ margin: 0 }}>
          Fichas técnicas
        </Title>
        {empresaAtivaId && <OndeUsadoModal empresaId={empresaAtivaId} />}
        {hasAuthority(authorities, 'PRODUCAO_GERENCIAR') && (
          <Flex gap={8}>
            <Popconfirm
              title="Reenviar ao estoque os insumos de todas as fichas de montagem na venda?"
              disabled={!empresaAtivaId}
              onConfirm={() => republicar.mutate(empresaAtivaId!)}
            >
              <Button icon={<SyncOutlined />} loading={republicar.isPending}>
                Republicar montagens
              </Button>
            </Popconfirm>
            <Button
              type="primary"
              icon={<PlusOutlined />}
              onClick={() => navigate('/producao/fichas/nova')}
            >
              Nova ficha
            </Button>
          </Flex>
        )}
      </Flex>

      <Card>
        <Flex gap={12} wrap="wrap" style={{ marginBottom: 16 }}>
          <Input.Search
            allowClear
            placeholder="Descrição"
            style={{ width: 280 }}
            onSearch={(v) => {
              setDescricao(v || undefined)
              setPagina(1)
            }}
          />
          <Select<TipoFicha>
            allowClear
            placeholder="Tipo"
            style={{ width: 200 }}
            value={tipo}
            onChange={(v) => {
              setTipo(v)
              setPagina(1)
            }}
            options={Object.entries(TIPO_FICHA_LABEL).map(([value, label]) => ({
              value: value as TipoFicha,
              label,
            }))}
          />
          <Select<SituacaoFicha>
            allowClear
            placeholder="Situação"
            style={{ width: 140 }}
            value={situacao}
            onChange={(v) => {
              setSituacao(v)
              setPagina(1)
            }}
            options={[
              { value: 'ATIVO', label: 'Ativas' },
              { value: 'INATIVO', label: 'Inativas' },
            ]}
          />
        </Flex>

        <Table<Ficha>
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
          onRow={(ficha) => ({
            style: { cursor: 'pointer' },
            onClick: () => navigate(`/producao/fichas/${ficha.id}`),
          })}
          columns={[
            { title: 'Descrição', dataIndex: 'descricao' },
            {
              title: 'Produto',
              key: 'produto',
              render: (_, f) => <ProdutoResumoCell produtoId={f.produtoId} />,
            },
            { title: 'Versão', dataIndex: 'versao', width: 90 },
            {
              title: 'Tipo',
              dataIndex: 'tipo',
              render: (t: TipoFicha) => <Tag>{TIPO_FICHA_LABEL[t]}</Tag>,
            },
            {
              title: 'Rendimento',
              key: 'rendimento',
              render: (_, f) => `${f.rendimento} ${f.unidade}`,
            },
            {
              title: 'Situação',
              dataIndex: 'situacao',
              render: (s) => <SituacaoTag situacao={s} />,
            },
          ]}
        />
      </Card>
    </Flex>
  )
}
