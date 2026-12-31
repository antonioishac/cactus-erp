import { moeda } from '@shared/format/moeda'
import { useState } from 'react'
import { App, Button, Card, Flex, Popconfirm, Table, Tag, Tooltip, Typography } from 'antd'
import { PlusOutlined } from '@ant-design/icons'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import SituacaoTag from '@shared/ui/SituacaoTag'
import AvisoFalhaLista from './AvisoFalhaLista'
import SeletorLoja from './SeletorLoja'
import { formatarValorCupom } from './cupomUtils'
import CupomModal from './modals/CupomModal'
import { useAlterarSituacaoCupom, useCupons } from './queries'
import { TIPO_CUPOM_LABEL } from './types'
import type { CupomResponse } from './types'

const { Title } = Typography
const TAMANHO_PAGINA = 10

export default function CuponsListPage() {
  const { message } = App.useApp()
  const { authorities } = useAuth()
  const podeGerenciar = hasAuthority(authorities, 'LOJA_GERENCIAR')
  const [lojaId, setLojaId] = useState<number | undefined>(undefined)
  const [pagina, setPagina] = useState(0)
  const [modalAberto, setModalAberto] = useState(false)

  const { data, isLoading, isPlaceholderData, error } = useCupons(lojaId, pagina, TAMANHO_PAGINA)
  const alterarSituacao = useAlterarSituacaoCupom()

  async function handleAlterarSituacao(cupom: CupomResponse) {
    const nova = cupom.situacao === 'ATIVO' ? 'INATIVO' : 'ATIVO'
    try {
      await alterarSituacao.mutateAsync({ id: cupom.id, situacao: nova })
      message.success(nova === 'ATIVO' ? 'Cupom ativado.' : 'Cupom inativado.')
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao alterar a situação do cupom.')
    }
  }

  return (
    <Flex vertical gap={16}>
      <Flex justify="space-between" align="center">
        <Title level={3} style={{ margin: 0 }}>
          Cupons
        </Title>
        <Tooltip
          title={
            !podeGerenciar
              ? 'Você não tem permissão para gerenciar cupons'
              : !lojaId
                ? 'Selecione uma loja primeiro'
                : undefined
          }
        >
          <Button type="primary" icon={<PlusOutlined />} disabled={!podeGerenciar || !lojaId} onClick={() => setModalAberto(true)}>
            Novo Cupom
          </Button>
        </Tooltip>
      </Flex>

      <Card>
        <AvisoFalhaLista erro={error} lojaId={lojaId} />
        <Flex style={{ marginBottom: 16 }}>
          <SeletorLoja
            value={lojaId}
            onChange={(v) => {
              setLojaId(v)
              setPagina(0)
            }}
            placeholder="Todas as lojas"
          />
        </Flex>

        <Table<CupomResponse>
          rowKey="id"
          loading={isLoading || isPlaceholderData}
          dataSource={data?.conteudo ?? []}
          locale={{ emptyText: 'Nenhum cupom' }}
          pagination={{
            current: pagina + 1,
            pageSize: TAMANHO_PAGINA,
            total: data?.totalRegistros ?? 0,
            onChange: (novaPagina) => setPagina(novaPagina - 1),
            showTotal: (total) => `${total} cupom(ns)`,
          }}
          columns={[
            {
              title: 'Código',
              key: 'codigo',
              render: (_: unknown, c: CupomResponse) => (
                <>
                  {c.codigo} {c.automatico && <Tag color="processing">Automática</Tag>}
                  {c.produtoLojaId ? <Tag>Produto</Tag> : c.categoriaLojaId ? <Tag>Categoria</Tag> : null}
                </>
              ),
            },
            { title: 'Tipo', dataIndex: 'tipo', render: (v: keyof typeof TIPO_CUPOM_LABEL) => TIPO_CUPOM_LABEL[v] },
            { title: 'Desconto', key: 'valor', align: 'right' as const, render: (_: unknown, c: CupomResponse) => formatarValorCupom(c) },
            {
              title: 'Mínimo',
              dataIndex: 'valorMinimo',
              align: 'right' as const,
              render: (v?: number) => (v == null ? '—' : moeda(v)),
            },
            {
              title: 'Válido até',
              dataIndex: 'validoAte',
              render: (v?: string) => (v ? dayjs(v).format('DD/MM/YYYY') : '—'),
            },
            {
              title: 'Usos',
              key: 'usos',
              align: 'right' as const,
              render: (_: unknown, c: CupomResponse) => `${c.usosRealizados}${c.usosMaximos != null ? ` / ${c.usosMaximos}` : ''}`,
            },
            { title: 'Situação', dataIndex: 'situacao', render: (v) => <SituacaoTag situacao={v} /> },
            ...(podeGerenciar
              ? [
                  {
                    title: 'Ações',
                    key: 'acoes',
                    width: 140,
                    render: (_: unknown, cupom: CupomResponse) => (
                      <Popconfirm
                        title={cupom.situacao === 'ATIVO' ? 'Inativar este cupom?' : 'Ativar este cupom?'}
                        onConfirm={() => handleAlterarSituacao(cupom)}
                      >
                        <Button size="small" danger={cupom.situacao === 'ATIVO'}>
                          {cupom.situacao === 'ATIVO' ? 'Inativar' : 'Ativar'}
                        </Button>
                      </Popconfirm>
                    ),
                  },
                ]
              : []),
          ]}
        />
      </Card>

      {lojaId && <CupomModal open={modalAberto} lojaId={lojaId} onClose={() => setModalAberto(false)} />}
    </Flex>
  )
}
