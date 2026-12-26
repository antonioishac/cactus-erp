import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { Alert, App, Button, Card, Flex, Select, Table, Tag, Typography } from 'antd'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { criarRequisicao } from '@features/compras/api'
import { useBuscaColaboradoresParaSelecao } from '@features/compras/queries'
import { listarDepositosAtivos } from '@features/estoque/api'
import { producaoApi } from '@shared/api/httpClients'
import type { AppError } from '@shared/api/problemDetail'
import AsyncSelect from '@shared/ui/AsyncSelect'
import ProdutoResumoCell from '@shared/ui/ProdutoResumoCell'
import { criarOrdem } from './ordens'

interface Linha {
  produtoId: number
  fichaId: number | null
  demanda: number
  minimo: number
  disponivel: number
  ordensAbertas: number
  comprasPendentes: number
  necessidade: number
}

export default function MrpPage() {
  const navigate = useNavigate()
  const { message } = App.useApp()
  const { empresaAtivaId, authorities } = useAuth()
  const podeProduzir = hasAuthority(authorities, 'PRODUCAO_GERENCIAR')
  const podeRequisitar = hasAuthority(authorities, 'COMPRAS_REQUISITAR')
  const [marcadas, setMarcadas] = useState<number[]>([])
  const [depositoInsumo, setDepositoInsumo] = useState<number>()
  const [depositoAcabado, setDepositoAcabado] = useState<number>()
  const [colaborador, setColaborador] = useState<number>()
  const [termo, setTermo] = useState<string>()
  const [gerando, setGerando] = useState(false)

  const { data, isFetching, error, refetch } = useQuery({
    queryKey: ['producao', 'mrp', empresaAtivaId],
    queryFn: async () =>
      (
        await producaoApi.get<{ sugestoes: Linha[]; avisos: string[] }>('/api/v1/mrp', {
          params: { empresaId: empresaAtivaId },
        })
      ).data,
    enabled: false,
    gcTime: 0,
  })
  const { data: depositos } = useQuery({
    queryKey: ['producao', 'depositos', empresaAtivaId],
    queryFn: () => listarDepositosAtivos(empresaAtivaId!),
    enabled: empresaAtivaId !== null,
  })
  const colaboradores = useBuscaColaboradoresParaSelecao(termo)

  const escolhidas = data?.sugestoes.filter((l) => marcadas.includes(l.produtoId)) ?? []
  const producoes = escolhidas.filter((l) => l.fichaId !== null)
  const compras = escolhidas.filter((l) => l.fichaId === null)
  const pronto =
    escolhidas.length > 0 &&
    (producoes.length === 0 || (!!depositoInsumo && !!depositoAcabado)) &&
    (compras.length === 0 || !!colaborador)
  const opcoes = depositos?.map((d) => ({ value: d.id, label: `${d.codigo} — ${d.nome}` }))

  async function calcular() {
    setMarcadas([])
    await refetch()
  }

  async function aprovar() {
    setGerando(true)
    try {
      for (const linha of producoes) {
        await criarOrdem({
          fichaId: linha.fichaId!,
          quantidade: linha.necessidade,
          depositoInsumoId: depositoInsumo!,
          depositoAcabadoId: depositoAcabado!,
          observacao: 'Sugerida pelo MRP',
        })
      }
      if (compras.length > 0) {
        await criarRequisicao({
          empresaId: empresaAtivaId ?? undefined,
          colaboradorId: colaborador!,
          tipo: 'INTERNA',
          descricao: 'Sugerida pelo MRP',
          itens: compras.map((l) => ({ produtoId: l.produtoId, quantidade: l.necessidade })),
        })
      }
      message.success('Sugestões aprovadas.')
    } catch (erro) {
      message.error((erro as AppError).message)
    }
    // recalcula para o que já foi gerado sair da lista, mesmo em falha parcial
    await calcular()
    setGerando(false)
  }

  return (
    <Flex vertical gap={16}>
      <Flex justify="space-between" align="center">
        <Typography.Title level={3} style={{ margin: 0 }}>
          Planejamento de necessidades (MRP)
        </Typography.Title>
        <Button
          type="primary"
          loading={isFetching}
          disabled={!empresaAtivaId || gerando}
          onClick={calcular}
        >
          Calcular
        </Button>
      </Flex>
      {error && <Alert type="error" showIcon message={(error as unknown as AppError).message} />}
      {data?.avisos.map((aviso) => (
        <Alert key={aviso} type="warning" showIcon message={aviso} />
      ))}

      <Card>
        <Flex gap={8} wrap style={{ marginBottom: 16 }}>
          <Select
            placeholder="Depósito dos insumos"
            style={{ width: 220 }}
            options={opcoes}
            value={depositoInsumo}
            onChange={setDepositoInsumo}
          />
          <Select
            placeholder="Depósito do acabado"
            style={{ width: 220 }}
            options={opcoes}
            value={depositoAcabado}
            onChange={setDepositoAcabado}
          />
          {podeRequisitar && (
            <div style={{ width: 260 }}>
              <AsyncSelect
                placeholder="Solicitante da requisição"
                style={{ width: '100%' }}
                value={colaborador}
                onChange={setColaborador}
                opcoes={colaboradores.data}
                carregando={colaboradores.isLoading}
                termo={termo}
                onTermoChange={setTermo}
                toOption={(c) => ({ value: c.id, label: c.nome })}
              />
            </div>
          )}
          <Button disabled={!pronto || isFetching} loading={gerando} onClick={aprovar}>
            Aprovar selecionadas ({escolhidas.length})
          </Button>
          <Button type="link" onClick={() => navigate('/producao/ordens')}>
            Ver ordens
          </Button>
        </Flex>
        <Table<Linha>
          rowKey="produtoId"
          loading={isFetching}
          dataSource={data?.sugestoes ?? []}
          scroll={{ x: 'max-content' }}
          locale={{ emptyText: data ? 'Nada a produzir ou comprar.' : 'Clique em Calcular.' }}
          rowSelection={{
            selectedRowKeys: marcadas,
            preserveSelectedRowKeys: true,
            onChange: (chaves) => setMarcadas(chaves as number[]),
            getCheckboxProps: (l) => ({
              disabled: l.fichaId !== null ? !podeProduzir : !podeRequisitar,
            }),
          }}
          columns={[
            {
              title: 'Produto',
              key: 'produto',
              render: (_, l) => <ProdutoResumoCell produtoId={l.produtoId} />,
            },
            {
              title: 'Ação',
              key: 'acao',
              render: (_, l) =>
                l.fichaId !== null ? <Tag color="blue">Produzir</Tag> : <Tag>Comprar</Tag>,
            },
            { title: 'Demanda', dataIndex: 'demanda', align: 'right' },
            { title: 'Mínimo', dataIndex: 'minimo', align: 'right' },
            { title: 'Disponível', dataIndex: 'disponivel', align: 'right' },
            { title: 'Em OP', dataIndex: 'ordensAbertas', align: 'right' },
            { title: 'Em compra', dataIndex: 'comprasPendentes', align: 'right' },
            { title: 'Sugerido', dataIndex: 'necessidade', align: 'right' },
          ]}
        />
      </Card>
    </Flex>
  )
}
