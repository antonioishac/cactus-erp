import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { App, Button, Card, Flex, Segmented, Table, Tag, Typography } from 'antd'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import AsyncSelect from '@shared/ui/AsyncSelect'
import { UsuarioResumoCell } from './ResumoCells'
import { useAgendaAtividades, useBuscaUsuariosParaSelecao, useConcluirAtividadeAgenda } from './queries'
import { TIPO_ATIVIDADE_LABEL } from './types'
import type { AtividadeResponse } from './types'

const { Title } = Typography
const TAMANHO_PAGINA = 20

type Visao = 'PENDENTES' | 'ATRASADAS' | 'CONCLUIDAS' | 'TODAS'

export default function AgendaAtividadesPage() {
  const navigate = useNavigate()
  const { message } = App.useApp()
  const { authorities } = useAuth()
  const podeProspectar = hasAuthority(authorities, 'CRM_PROSPECTAR')
  const [pagina, setPagina] = useState(0)
  const [visao, setVisao] = useState<Visao>('PENDENTES')
  const [responsavelId, setResponsavelId] = useState<number | undefined>(undefined)
  const [termo, setTermo] = useState<string | undefined>(undefined)
  const { data: usuarios, isLoading: carregandoUsuarios } = useBuscaUsuariosParaSelecao(termo)
  const concluir = useConcluirAtividadeAgenda()

  const { data, isLoading, isPlaceholderData } = useAgendaAtividades(
    {
      responsavelId,
      concluida: visao === 'PENDENTES' ? false : visao === 'CONCLUIDAS' ? true : undefined,
      atrasadas: visao === 'ATRASADAS' || undefined,
    },
    pagina,
    TAMANHO_PAGINA,
  )

  async function handleConcluir(id: number) {
    try {
      await concluir.mutateAsync(id)
      message.success('Atividade concluída.')
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao concluir atividade.')
    }
  }

  return (
    <Flex vertical gap={16}>
      <Title level={3} style={{ margin: 0 }}>
        Agenda de Atividades
      </Title>

      <Card>
        <Flex gap={12} align="center" wrap="wrap" style={{ marginBottom: 16 }}>
          <Segmented
            value={visao}
            onChange={(v) => {
              setVisao(v as Visao)
              setPagina(0)
            }}
            options={[
              { label: 'Pendentes', value: 'PENDENTES' },
              { label: 'Atrasadas', value: 'ATRASADAS' },
              { label: 'Concluídas', value: 'CONCLUIDAS' },
              { label: 'Todas', value: 'TODAS' },
            ]}
          />
          <AsyncSelect
            style={{ width: 280 }}
            allowClear
            placeholder="Todos os responsáveis"
            opcoes={usuarios}
            carregando={carregandoUsuarios}
            termo={termo}
            onTermoChange={setTermo}
            toOption={(u) => ({ value: u.id, label: `${u.nome} (${u.login})` })}
            value={responsavelId}
            onChange={(v) => {
              setResponsavelId(v as number | undefined)
              setPagina(0)
            }}
          />
        </Flex>

        <Table<AtividadeResponse>
          rowKey="id"
          loading={isLoading || isPlaceholderData}
          dataSource={data?.conteudo ?? []}
          locale={{ emptyText: 'Nenhuma atividade com os filtros selecionados' }}
          onRow={(a) => ({
            style: { cursor: 'pointer' },
            onClick: () => navigate(a.oportunidadeId ? `/crm/oportunidades/${a.oportunidadeId}` : `/crm/leads/${a.leadId}`),
          })}
          pagination={{
            current: pagina + 1,
            pageSize: TAMANHO_PAGINA,
            total: data?.totalRegistros ?? 0,
            onChange: (p) => setPagina(p - 1),
            showTotal: (total) => `${total} atividade(s)`,
          }}
          columns={[
            {
              title: 'Data/hora',
              dataIndex: 'dataHora',
              render: (v: string, a) => (
                <Flex gap={4}>
                  {dayjs(v).format('DD/MM/YYYY HH:mm')}
                  {!a.concluida && dayjs(v).isBefore(dayjs()) && <Tag color="volcano">Atrasada</Tag>}
                </Flex>
              ),
            },
            { title: 'Tipo', dataIndex: 'tipo', render: (v: AtividadeResponse['tipo']) => TIPO_ATIVIDADE_LABEL[v] },
            { title: 'Vínculo', key: 'vinculo', render: (_, a) => (a.oportunidadeId ? `Oportunidade #${a.oportunidadeId}` : `Lead #${a.leadId}`) },
            { title: 'Responsável', dataIndex: 'responsavelId', render: (v?: number) => (v ? <UsuarioResumoCell usuarioId={v} /> : '—') },
            { title: 'Descrição', dataIndex: 'descricao', render: (v?: string) => v || '—' },
            {
              title: 'Situação',
              key: 'situacao',
              render: (_, a) =>
                a.concluida ? (
                  <Tag color="success">Concluída</Tag>
                ) : (
                  <Button
                    size="small"
                    disabled={!podeProspectar}
                    onClick={(e) => {
                      e.stopPropagation()
                      handleConcluir(a.id)
                    }}
                  >
                    Concluir
                  </Button>
                ),
            },
          ]}
        />
      </Card>
    </Flex>
  )
}
