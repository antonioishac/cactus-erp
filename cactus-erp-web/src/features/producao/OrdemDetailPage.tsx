import { useState } from 'react'
import { useParams } from 'react-router-dom'
import {
  App,
  Button,
  Card,
  Flex,
  Popconfirm,
  Spin,
  Statistic,
  Table,
  Tag,
  Typography,
  Space,
} from 'antd'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import type { AppError } from '@shared/api/problemDetail'
import { moeda } from '@shared/format/moeda'
import ProdutoResumoCell from '@shared/ui/ProdutoResumoCell'
import ApontamentoModal from './ApontamentoModal'
import {
  SITUACAO_APONTAMENTO,
  SITUACAO_ORDEM,
  acaoApontamento,
  mudarOrdem,
  useDisponibilidade,
  useOrdem,
  type AcaoOrdem,
  type Apontamento,
  type Material,
} from './ordens'
import { useAcao } from './queries'
import RegistroIndisponivel from '@shared/ui/RegistroIndisponivel'

const COMPONENTES = {
  MATERIAL: 'Material',
  MAO_DE_OBRA: 'Mão de obra',
  MAQUINA: 'Máquina',
  INDIRETOS: 'Indiretos',
}

export default function OrdemDetailPage() {
  const id = Number(useParams().id)
  const { message } = App.useApp()
  const { authorities } = useAuth()
  const podeGerenciar = hasAuthority(authorities, 'PRODUCAO_GERENCIAR')
  const { data: ordem, error } = useOrdem(id)
  const mudar = useAcao(mudarOrdem)
  const agir = useAcao(acaoApontamento)
  const [apontando, setApontando] = useState(false)
  const disponibilidade = useDisponibilidade(id, ordem?.situacao === 'PLANEJADA')
  const faltas = disponibilidade.data?.filter((d) => d.falta > 0).length ?? 0

  async function executar(acao: () => Promise<unknown>) {
    try {
      await acao()
    } catch (erro) {
      message.error((erro as AppError).message)
    }
  }

  if (error && !ordem) return <RegistroIndisponivel erro={error} voltarPara="/producao/ordens" />

  if (!ordem) return <Spin />

  const { situacao, custo } = ordem
  const aberta = situacao === 'LIBERADA' || situacao === 'EM_PRODUCAO'
  const botao = (acao: AcaoOrdem, rotulo: string, primario = false) => (
    <Popconfirm
      title={
        acao === 'liberar' && faltas > 0
          ? `Falta material em ${faltas} item(ns). Liberar mesmo assim?`
          : `${rotulo} a ordem ${id}?`
      }
      onConfirm={() => executar(() => mudar.mutateAsync({ id, acao }))}
    >
      <Button type={primario ? 'primary' : 'default'} danger={acao === 'cancelar'}>
        {rotulo}
      </Button>
    </Popconfirm>
  )

  return (
    <Flex vertical gap={16}>
      <Flex justify="space-between" align="center" wrap="wrap" gap={12}>
        <Typography.Title level={3} style={{ margin: 0 }}>
          Ordem {ordem.id}{' '}
          <Tag color={SITUACAO_ORDEM[situacao].cor}>{SITUACAO_ORDEM[situacao].label}</Tag>
        </Typography.Title>
        {podeGerenciar && (
          <Flex gap={8}>
            {(situacao === 'PLANEJADA' || aberta) && botao('cancelar', 'Cancelar')}
            {situacao === 'PLANEJADA' && botao('liberar', 'Liberar', true)}
            {situacao === 'EM_PRODUCAO' && botao('concluir', 'Concluir')}
            {aberta && (
              <Button type="primary" onClick={() => setApontando(true)}>
                Apontar produção
              </Button>
            )}
          </Flex>
        )}
      </Flex>

      <Card title={<ProdutoResumoCell produtoId={ordem.produtoId} />}>
        <Flex gap={32} wrap="wrap">
          <Statistic title="Planejada" value={ordem.quantidadePlanejada} />
          <Statistic title="Produzida" value={ordem.quantidadeProduzida} />
          <Statistic title="Refugo" value={ordem.quantidadeRefugo} />
          <Statistic
            title="Custo previsto/un."
            value={custo?.previstoUnitario != null ? moeda(custo.previstoUnitario) : '—'}
          />
          <Statistic
            title={custo?.completo === false ? 'Custo real/un. (parcial)' : 'Custo real/un.'}
            value={custo?.unitarioReal != null ? moeda(custo.unitarioReal) : '—'}
          />
          <Statistic title="Material consumido" value={moeda(custo?.materialReal ?? 0)} />
          {!!custo?.operacaoReal && (
            <Statistic title="Mão de obra, máquina e indiretos" value={moeda(custo.operacaoReal)} />
          )}
          {custo?.variacaoPercentual != null && (
            <Statistic title="Desvio" value={custo.variacaoPercentual} suffix="%" />
          )}
        </Flex>
        {ordem.observacao && <p>{ordem.observacao}</p>}
      </Card>

      {!!custo?.componentes?.length && (
        <Card title="Custo previsto x real">
          <Table
            rowKey="componente"
            size="small"
            pagination={false}
            scroll={{ x: 'max-content' }}
            dataSource={custo.componentes}
            columns={[
              {
                title: 'Componente',
                dataIndex: 'componente',
                render: (c: keyof typeof COMPONENTES) => COMPONENTES[c],
              },
              {
                title: 'Previsto/un.',
                dataIndex: 'previstoUnitario',
                align: 'right',
                render: (v: number | null) => (v != null ? moeda(v) : '—'),
              },
              {
                title: 'Real/un.',
                dataIndex: 'realUnitario',
                align: 'right',
                render: (v: number | null) => (v != null ? moeda(v) : '—'),
              },
              { title: 'Real total', dataIndex: 'realTotal', align: 'right', render: moeda },
              {
                title: 'Desvio',
                dataIndex: 'variacaoPercentual',
                align: 'right',
                render: (v: number | null) => (v != null ? `${v.toLocaleString('pt-BR')}%` : '—'),
              },
            ]}
          />
        </Card>
      )}

      {situacao === 'PLANEJADA' && (
        <Card title="Material disponível para liberar">
          {disponibilidade.error && <p>Não foi possível consultar o estoque agora.</p>}
          <Table
            rowKey="produtoId"
            size="small"
            pagination={false}
            loading={disponibilidade.isLoading}
            scroll={{ x: 'max-content' }}
            dataSource={disponibilidade.data ?? []}
            columns={[
              {
                title: 'Insumo',
                key: 'produto',
                render: (_, d) => <ProdutoResumoCell produtoId={d.produtoId} />,
              },
              { title: 'Necessário', dataIndex: 'necessario', align: 'right' },
              { title: 'Disponível', dataIndex: 'disponivel', align: 'right' },
              {
                title: 'Falta',
                dataIndex: 'falta',
                align: 'right',
                render: (v: number) => (v > 0 ? <Tag color="red">{v}</Tag> : '—'),
              },
            ]}
          />
        </Card>
      )}

      <Card title="Insumos">
        <Table<Material>
          rowKey="produtoId"
          size="small"
          pagination={false}
          scroll={{ x: 'max-content' }}
          dataSource={ordem.materiais ?? []}
          columns={[
            {
              title: 'Insumo',
              key: 'produto',
              render: (_, m) => <ProdutoResumoCell produtoId={m.produtoId} />,
            },
            { title: 'Previsto', dataIndex: 'quantidadePrevista', align: 'right' },
            { title: 'Consumido', dataIndex: 'quantidadeConsumida', align: 'right' },
            { title: 'Custo', dataIndex: 'custoConsumido', align: 'right', render: moeda },
            { title: 'Empenhado (todas as ordens)', dataIndex: 'empenhado', align: 'right' },
          ]}
        />
      </Card>

      {!!ordem.operacoes?.length && (
        <Card title="Horas por centro de trabalho">
          <Table
            rowKey="centroId"
            size="small"
            pagination={false}
            scroll={{ x: 'max-content' }}
            dataSource={ordem.operacoes}
            columns={[
              { title: 'Centro', dataIndex: 'centro' },
              { title: 'Previsto (min)', dataIndex: 'minutosPrevistos', align: 'right' },
              { title: 'Apontado (min)', dataIndex: 'minutosApontados', align: 'right' },
            ]}
          />
        </Card>
      )}

      <Card title="Apontamentos">
        <Table<Apontamento>
          rowKey="id"
          size="small"
          pagination={false}
          scroll={{ x: 'max-content' }}
          dataSource={ordem.apontamentos ?? []}
          columns={[
            {
              title: 'Data',
              dataIndex: 'dataCriacao',
              render: (d: string) => new Date(d).toLocaleString('pt-BR'),
            },
            { title: 'Boa', dataIndex: 'quantidadeBoa', align: 'right' },
            { title: 'Refugo', dataIndex: 'quantidadeRefugo', align: 'right' },
            { title: 'Motivo', dataIndex: 'motivoRefugo' },
            {
              title: 'Lote',
              key: 'lote',
              render: (_, a) => (
                <>
                  {a.lote}
                  {a.validade && <div>val. {a.validade.split('-').reverse().join('/')}</div>}
                  {a.coprodutos?.map((c) => (
                    <div key={c.produtoId}>
                      Saiu junto: <ProdutoResumoCell produtoId={c.produtoId} /> ({c.quantidade},{' '}
                      {c.percentualCusto}% do custo)
                    </div>
                  ))}
                  {a.consumos
                    ?.filter((c) => c.lotes)
                    .map((c) => (
                      <div key={c.produtoId}>
                        <ProdutoResumoCell produtoId={c.produtoId} />: {c.lotes}
                      </div>
                    ))}
                </>
              ),
            },
            { title: 'Material', dataIndex: 'custoMaterial', align: 'right', render: moeda },
            {
              title: 'Situação',
              key: 'situacao',
              render: (_, a) => (
                <>
                  <Tag color={SITUACAO_APONTAMENTO[a.situacao].cor}>
                    {SITUACAO_APONTAMENTO[a.situacao].label}
                  </Tag>
                  {a.mensagem}
                  {a.avisoContabil && <div>{a.avisoContabil}</div>}
                </>
              ),
            },
            {
              title: '',
              key: 'acao',
              render: (_, a) => {
                if (!podeGerenciar) return null
                const acao =
                  a.situacao === 'CONCLUIDO'
                    ? 'estornar'
                    : a.situacao === 'PENDENTE' || a.situacao === 'ESTORNANDO'
                      ? 'reprocessar'
                      : null
                if (a.avisoContabil && (a.situacao === 'CONCLUIDO' || a.situacao === 'ESTORNADO'))
                  return (
                    <Space>
                      <Button
                        size="small"
                        onClick={() =>
                          executar(() =>
                            agir.mutateAsync({ id, apontamentoId: a.id, acao: 'reprocessar' }),
                          )
                        }
                      >
                        Contabilizar
                      </Button>
                      {acao && (
                        <Popconfirm
                          title="Estornar no estoque?"
                          onConfirm={() =>
                            executar(() => agir.mutateAsync({ id, apontamentoId: a.id, acao }))
                          }
                        >
                          <Button size="small">Estornar</Button>
                        </Popconfirm>
                      )}
                    </Space>
                  )
                return (
                  acao && (
                    <Popconfirm
                      title={acao === 'estornar' ? 'Estornar no estoque?' : 'Tentar novamente?'}
                      onConfirm={() =>
                        executar(() => agir.mutateAsync({ id, apontamentoId: a.id, acao }))
                      }
                    >
                      <Button size="small">
                        {acao === 'estornar' ? 'Estornar' : 'Reprocessar'}
                      </Button>
                    </Popconfirm>
                  )
                )
              },
            },
          ]}
        />
      </Card>

      {apontando && <ApontamentoModal ordem={ordem} onFechar={() => setApontando(false)} />}
    </Flex>
  )
}
