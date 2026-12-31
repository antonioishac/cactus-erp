import { useState } from 'react'
import { App, Button, Card, DatePicker, Flex, Popconfirm, Select, Table, Tag, Typography } from 'antd'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { moeda } from '@shared/format/moeda'
import AvisoFalhaLista from './AvisoFalhaLista'
import SeletorLoja from './SeletorLoja'
import { useBaixarMensalidade, useCancelarMensalidade, useGerarMensalidades, useMensalidades } from './queries'
import { PLANO_ASSINATURA_LABEL, SITUACAO_MENSALIDADE_LABEL } from './types'
import type { MensalidadeResponse, SituacaoMensalidade } from './types'

const { Title } = Typography
const TAMANHO_PAGINA = 10

const COR_SITUACAO: Record<SituacaoMensalidade, string> = { ABERTA: 'gold', PAGA: 'green', CANCELADA: 'default' }

export default function MensalidadesListPage() {
  const { message } = App.useApp()
  const { authorities } = useAuth()
  const podeGerenciar = hasAuthority(authorities, 'LOJA_GERENCIAR')
  const [lojaId, setLojaId] = useState<number | undefined>(undefined)
  const [situacao, setSituacao] = useState<SituacaoMensalidade | undefined>(undefined)
  const [pagina, setPagina] = useState(0)
  const [competencia, setCompetencia] = useState(dayjs())

  const { data, isLoading, isPlaceholderData, error } = useMensalidades(lojaId, situacao, pagina, TAMANHO_PAGINA)
  const gerar = useGerarMensalidades()
  const baixar = useBaixarMensalidade()
  const cancelar = useCancelarMensalidade()

  async function handleGerar() {
    try {
      const r = await gerar.mutateAsync(competencia.format('YYYY-MM'))
      message.success(r.geradas === 0 ? `Nada a gerar em ${r.competencia}: já estavam todas criadas.` : `${r.geradas} mensalidade(s) gerada(s) em ${r.competencia}.`)
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao gerar as mensalidades.')
    }
  }

  async function handleAcao(id: number, acao: 'baixar' | 'cancelar') {
    try {
      await (acao === 'baixar' ? baixar : cancelar).mutateAsync(id)
      message.success(acao === 'baixar' ? 'Baixa registrada.' : 'Mensalidade cancelada.')
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao atualizar a mensalidade.')
    }
  }

  const hoje = dayjs().startOf('day')

  return (
    <Flex vertical gap={16}>
      <Flex justify="space-between" align="center" wrap gap={8}>
        <Title level={3} style={{ margin: 0 }}>
          Mensalidades
        </Title>
        {podeGerenciar && (
          <Flex gap={8}>
            <DatePicker
              picker="month"
              allowClear={false}
              value={competencia}
              onChange={(v) => v && setCompetencia(v)}
              format="MM/YYYY"
              // o servidor só aceita o mês atual ou o próximo
              disabledDate={(d) => d.isBefore(dayjs().startOf('month')) || d.isAfter(dayjs().add(1, 'month').endOf('month'))}
            />
            <Button type="primary" loading={gerar.isPending} onClick={handleGerar}>
              Gerar mensalidades
            </Button>
          </Flex>
        )}
      </Flex>

      <Card>
        <AvisoFalhaLista erro={error} lojaId={lojaId} />
        <Flex gap={8} style={{ marginBottom: 16 }} wrap>
          <SeletorLoja
            value={lojaId}
            onChange={(v) => {
              setLojaId(v)
              setPagina(0)
            }}
            placeholder="Todas as lojas"
          />
          <Select<SituacaoMensalidade>
            allowClear
            placeholder="Todas as situações"
            style={{ minWidth: 180 }}
            value={situacao}
            onChange={(v) => {
              setSituacao(v)
              setPagina(0)
            }}
            options={(Object.keys(SITUACAO_MENSALIDADE_LABEL) as SituacaoMensalidade[]).map((v) => ({ value: v, label: SITUACAO_MENSALIDADE_LABEL[v] }))}
          />
        </Flex>

        <Table<MensalidadeResponse>
          rowKey="id"
          loading={isLoading || isPlaceholderData}
          dataSource={data?.conteudo ?? []}
          locale={{ emptyText: 'Nenhuma mensalidade' }}
          pagination={{
            current: pagina + 1,
            pageSize: TAMANHO_PAGINA,
            total: data?.totalRegistros ?? 0,
            onChange: (novaPagina) => setPagina(novaPagina - 1),
            showTotal: (total) => `${total} mensalidade(s)`,
          }}
          columns={[
            { title: 'Loja', dataIndex: 'lojaId', render: (v: number) => `#${v}` },
            { title: 'Competência', dataIndex: 'competencia', render: (v: string) => dayjs(v + '-01').format('MM/YYYY') },
            { title: 'Plano', dataIndex: 'plano', render: (v: keyof typeof PLANO_ASSINATURA_LABEL) => PLANO_ASSINATURA_LABEL[v] },
            { title: 'Valor', dataIndex: 'valor', align: 'right' as const, render: (v: number) => moeda(v) },
            {
              title: 'Vencimento',
              dataIndex: 'vencimento',
              render: (v: string, m: MensalidadeResponse) => (
                <>
                  {dayjs(v).format('DD/MM/YYYY')}{' '}
                  {m.situacaoCobranca === 'ABERTA' && dayjs(v).isBefore(hoje) && <Tag color="error">Vencida</Tag>}
                </>
              ),
            },
            {
              title: 'Situação',
              dataIndex: 'situacaoCobranca',
              render: (v: SituacaoMensalidade) => <Tag color={COR_SITUACAO[v]}>{SITUACAO_MENSALIDADE_LABEL[v]}</Tag>,
            },
            { title: 'Pago em', dataIndex: 'dataPagamento', render: (v?: string) => (v ? dayjs(v).format('DD/MM/YYYY') : '—') },
            ...(podeGerenciar
              ? [
                  {
                    title: 'Ações',
                    key: 'acoes',
                    width: 200,
                    render: (_: unknown, m: MensalidadeResponse) =>
                      m.situacaoCobranca === 'ABERTA' ? (
                        <Flex gap={8}>
                          <Popconfirm title="Registrar o pagamento desta mensalidade?" onConfirm={() => handleAcao(m.id, 'baixar')}>
                            <Button size="small" type="primary">
                              Dar baixa
                            </Button>
                          </Popconfirm>
                          <Popconfirm title="Cancelar esta mensalidade?" onConfirm={() => handleAcao(m.id, 'cancelar')}>
                            <Button size="small" danger>
                              Cancelar
                            </Button>
                          </Popconfirm>
                        </Flex>
                      ) : null,
                  },
                ]
              : []),
          ]}
        />
      </Card>
    </Flex>
  )
}
