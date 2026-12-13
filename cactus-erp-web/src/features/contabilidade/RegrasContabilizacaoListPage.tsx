import { useState } from 'react'
import { App, Button, Card, Flex, Popconfirm, Select, Space, Table, Tag, Tooltip, Typography } from 'antd'
import { PlusOutlined } from '@ant-design/icons'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import SituacaoTag from '@shared/ui/SituacaoTag'
import { SITUACAO_LABEL } from '@shared/domain/situacao'
import RegraContabilizacaoModal from './modals/RegraContabilizacaoModal'
import { useAtualizarRegra, useExcluirRegra, useRegras } from './queries'
import { EVENTO_CONTABIL_LABEL } from './types'
import type { RegraContabilizacaoResponse, RegrasFiltro } from './types'

const { Title } = Typography
const TAMANHO_PAGINA = 10

export default function RegrasContabilizacaoListPage() {
  const { message } = App.useApp()
  const { empresaAtivaId, authorities } = useAuth()
  const podeGerenciar = hasAuthority(authorities, 'CONTABIL_GERENCIAR')
  const [pagina, setPagina] = useState(0)
  const [filtro, setFiltro] = useState<RegrasFiltro>({})
  const [modalAberto, setModalAberto] = useState(false)
  const [emEdicao, setEmEdicao] = useState<RegraContabilizacaoResponse | undefined>(undefined)

  const { data, isLoading, isPlaceholderData } = useRegras(empresaAtivaId ?? -1, filtro, pagina, TAMANHO_PAGINA)
  const excluir = useExcluirRegra()
  const atualizar = useAtualizarRegra()

  function alterarFiltro(novo: RegrasFiltro) {
    setFiltro(novo)
    setPagina(0)
  }

  async function handleExcluir(id: number) {
    try {
      await excluir.mutateAsync(id)
      message.success('Regra excluída.')
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao excluir regra.')
    }
  }

  async function handleAlternarSituacao(regra: RegraContabilizacaoResponse) {
    const situacao = regra.situacao === 'ATIVO' ? 'INATIVO' : 'ATIVO'
    try {
      await atualizar.mutateAsync({
        id: regra.id,
        request: {
          empresaId: regra.empresaId,
          evento: regra.evento,
          descricao: regra.descricao,
          historicoModelo: regra.historicoModelo,
          situacao,
          ...(regra.partidas && regra.partidas.length > 0
            ? {
                partidas: [...regra.partidas]
                  .sort((a, b) => a.ordem - b.ordem)
                  .map((p) => ({
                    tipoPartida: p.tipoPartida,
                    contaId: p.contaId,
                    centroCustoId: p.centroCustoId,
                    baseValor: p.baseValor,
                    percentual: Number(p.percentual),
                  })),
              }
            : {
                contaDebitoId: regra.contaDebitoId,
                contaCreditoId: regra.contaCreditoId,
                centroCustoId: regra.centroCustoId,
              }),
        },
      })
      message.success(situacao === 'ATIVO' ? 'Regra ativada.' : 'Regra inativada.')
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao alterar situação da regra.')
    }
  }

  return (
    <Flex vertical gap={16}>
      <Flex justify="space-between" align="center">
        <Title level={3} style={{ margin: 0 }}>
          Regras de Contabilização
        </Title>
        <Tooltip title={podeGerenciar ? undefined : 'Você não tem permissão para gerenciar regras'}>
          <Button
            type="primary"
            icon={<PlusOutlined />}
            disabled={!podeGerenciar}
            onClick={() => {
              setEmEdicao(undefined)
              setModalAberto(true)
            }}
          >
            Nova Regra
          </Button>
        </Tooltip>
      </Flex>

      <Card>
        <Space style={{ marginBottom: 16 }} wrap>
          <Select
            allowClear
            placeholder="Evento"
            style={{ width: 240 }}
            value={filtro.evento}
            onChange={(evento) => alterarFiltro({ ...filtro, evento })}
            options={Object.entries(EVENTO_CONTABIL_LABEL).map(([value, label]) => ({ value, label }))}
          />
          <Select
            allowClear
            placeholder="Situação"
            style={{ width: 160 }}
            value={filtro.situacao}
            onChange={(situacao) => alterarFiltro({ ...filtro, situacao })}
            options={Object.entries(SITUACAO_LABEL).map(([value, label]) => ({ value, label }))}
          />
        </Space>
        <Table<RegraContabilizacaoResponse>
          rowKey="id"
          loading={isLoading || isPlaceholderData}
          dataSource={data?.conteudo ?? []}
          pagination={{
            current: pagina + 1,
            pageSize: TAMANHO_PAGINA,
            total: data?.totalRegistros ?? 0,
            onChange: (novaPagina) => setPagina(novaPagina - 1),
            showTotal: (total) => `${total} regra(s)`,
          }}
          columns={[
            { title: 'Evento', dataIndex: 'evento', render: (v: keyof typeof EVENTO_CONTABIL_LABEL) => EVENTO_CONTABIL_LABEL[v] ?? v },
            { title: 'Descrição', dataIndex: 'descricao', render: (v) => v || '—' },
            {
              title: 'Débito',
              render: (_, r) => (r.partidas?.length ? 'Várias partidas' : `${r.contaDebitoCodigo} — ${r.contaDebitoNome}`),
            },
            {
              title: 'Crédito',
              render: (_, r) => (r.partidas?.length ? 'Várias partidas' : `${r.contaCreditoCodigo} — ${r.contaCreditoNome}`),
            },
            {
              title: 'Partidas',
              align: 'center',
              render: (_, r) => (r.partidas?.length ? <Tag color="blue">{r.partidas.length}</Tag> : '2 (par)'),
            },
            { title: 'Centro de custo', dataIndex: 'centroCustoNome', render: (v) => v || '—' },
            { title: 'Situação', dataIndex: 'situacao', render: (v) => <SituacaoTag situacao={v} /> },
            ...(podeGerenciar
              ? [
                  {
                    title: 'Ações',
                    key: 'acoes',
                    width: 260,
                    render: (_: unknown, regra: RegraContabilizacaoResponse) => (
                      <Space>
                        <Button
                          size="small"
                          onClick={() => {
                            setEmEdicao(regra)
                            setModalAberto(true)
                          }}
                        >
                          Editar
                        </Button>
                        <Button size="small" loading={atualizar.isPending} onClick={() => handleAlternarSituacao(regra)}>
                          {regra.situacao === 'ATIVO' ? 'Inativar' : 'Ativar'}
                        </Button>
                        <Popconfirm title="Excluir esta regra?" onConfirm={() => handleExcluir(regra.id)}>
                          <Button size="small" danger>
                            Excluir
                          </Button>
                        </Popconfirm>
                      </Space>
                    ),
                  },
                ]
              : []),
          ]}
        />
      </Card>

      <RegraContabilizacaoModal
        open={modalAberto}
        empresaId={empresaAtivaId ?? -1}
        valorInicial={emEdicao}
        onClose={() => setModalAberto(false)}
      />
    </Flex>
  )
}
