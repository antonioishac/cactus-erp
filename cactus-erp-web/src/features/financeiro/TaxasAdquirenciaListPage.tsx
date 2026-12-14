import { duasCasas } from '@shared/format/moeda'
import { useState } from 'react'
import { Alert, App, Button, Card, Flex, Popconfirm, Space, Table, Tag, Tooltip, Typography } from 'antd'
import { PlusOutlined } from '@ant-design/icons'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import TaxaAdquirenciaModal from './modals/TaxaAdquirenciaModal'
import { useInativarTaxaAdquirencia, useTaxasAdquirencia } from './queries'
import { MODALIDADE_RECEBIVEL_LABEL } from './types'
import type { TaxaAdquirenciaResponse } from './types'

const { Title } = Typography
const TAMANHO_PAGINA = 20

/** Escopado pela empresa ativa da sessão. Inativar = `DELETE` (soft-delete no backend). */
export default function TaxasAdquirenciaListPage() {
  const { message } = App.useApp()
  const { empresaAtivaId, authorities } = useAuth()
  const podeGerenciar = hasAuthority(authorities, 'FINANCEIRO_GERENCIAR')
  const [pagina, setPagina] = useState(0)
  const [modalAberto, setModalAberto] = useState(false)
  const [emEdicao, setEmEdicao] = useState<TaxaAdquirenciaResponse | undefined>(undefined)

  const { data, isLoading, isPlaceholderData } = useTaxasAdquirencia(empresaAtivaId ?? undefined, pagina, TAMANHO_PAGINA)
  const inativar = useInativarTaxaAdquirencia()

  async function handleInativar(id: number) {
    try {
      await inativar.mutateAsync(id)
      message.success('Taxa inativada.')
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao inativar taxa.')
    }
  }

  return (
    <Flex vertical gap={16}>
      <Flex justify="space-between" align="center">
        <Title level={3} style={{ margin: 0 }}>
          Taxas de adquirência
        </Title>
        <Tooltip title={podeGerenciar ? undefined : 'Você não tem permissão para gerenciar taxas'}>
          <Button
            type="primary"
            icon={<PlusOutlined />}
            disabled={!podeGerenciar}
            onClick={() => {
              setEmEdicao(undefined)
              setModalAberto(true)
            }}
          >
            Nova Taxa
          </Button>
        </Tooltip>
      </Flex>

      <Alert
        type="info"
        showIcon
        title="Vale pra empresa ativa da sessão"
        description="Taxa (MDR) e prazo de repasse por bandeira e modalidade; bandeira em branco é a taxa padrão (TODAS). Alterações só valem para recebíveis gerados dali em diante."
      />

      <Card>
        <Table<TaxaAdquirenciaResponse>
          rowKey="id"
          loading={isLoading || isPlaceholderData}
          dataSource={data?.conteudo ?? []}
          pagination={{
            current: pagina + 1,
            pageSize: TAMANHO_PAGINA,
            total: data?.totalRegistros ?? 0,
            showSizeChanger: false,
            onChange: (novaPagina) => setPagina(novaPagina - 1),
            showTotal: (total) => `${total} taxa(s)`,
          }}
          columns={[
            { title: 'Bandeira', dataIndex: 'bandeira', render: (v?: string | null) => v || 'TODAS' },
            { title: 'Modalidade', dataIndex: 'modalidade', render: (m: keyof typeof MODALIDADE_RECEBIVEL_LABEL) => MODALIDADE_RECEBIVEL_LABEL[m] },
            { title: 'Taxa (MDR)', dataIndex: 'percentualTaxa', align: 'right', render: (v: number) => `${duasCasas(v)}%` },
            { title: 'Prazo de repasse', dataIndex: 'prazoDias', align: 'right', render: (v?: number | null) => (v == null ? '—' : `${v} dia(s)`) },
            { title: 'Situação', dataIndex: 'ativo', render: (ativo: boolean) => <Tag color={ativo ? 'success' : 'default'}>{ativo ? 'Ativa' : 'Inativa'}</Tag> },
            ...(podeGerenciar
              ? [
                  {
                    title: 'Ações',
                    key: 'acoes',
                    render: (_: unknown, taxa: TaxaAdquirenciaResponse) => (
                      <Space>
                        <Button
                          size="small"
                          onClick={() => {
                            setEmEdicao(taxa)
                            setModalAberto(true)
                          }}
                        >
                          Editar
                        </Button>
                        {taxa.ativo && (
                          <Popconfirm title="Inativar esta taxa?" onConfirm={() => handleInativar(taxa.id)}>
                            <Button size="small" danger>
                              Inativar
                            </Button>
                          </Popconfirm>
                        )}
                      </Space>
                    ),
                  },
                ]
              : []),
          ]}
        />
      </Card>

      <TaxaAdquirenciaModal open={modalAberto} empresaId={empresaAtivaId ?? -1} valorInicial={emEdicao} onClose={() => setModalAberto(false)} />
    </Flex>
  )
}
