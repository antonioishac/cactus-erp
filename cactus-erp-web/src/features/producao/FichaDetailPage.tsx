import { useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import {
  Alert,
  App,
  Button,
  Card,
  Flex,
  InputNumber,
  Popconfirm,
  Spin,
  Statistic,
  Table,
  Tag,
  Typography,
} from 'antd'
import {
  CopyOutlined,
  DownloadOutlined,
  EditOutlined,
  PrinterOutlined,
  SaveOutlined,
} from '@ant-design/icons'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import type { AppError } from '@shared/api/problemDetail'
import { moeda } from '@shared/format/moeda'
import * as api from './api'
import ArvoreCusto from './ArvoreCusto'
import { baixarCsv, custoParaCsv } from './exportar'
import PrecoCard from './PrecoCard'
import { useAcao, useCusto, useFicha, useHistorico } from './queries'
import SimulacaoCard from './SimulacaoCard'
import { TIPO_FICHA_LABEL, type CustoHistorico } from './types'
import RegistroIndisponivel from '@shared/ui/RegistroIndisponivel'

const { Title, Paragraph } = Typography

export default function FichaDetailPage() {
  const id = Number(useParams().id)
  const navigate = useNavigate()
  const { message } = App.useApp()
  const { authorities } = useAuth()
  const podeGerenciar = hasAuthority(authorities, 'PRODUCAO_GERENCIAR')
  const [quantidade, setQuantidade] = useState<number>()
  const { data: ficha, error: erroRegistro } = useFicha(id)
  const { data: custo, error } = useCusto(id, quantidade)
  const { data: historico, isLoading: carregandoHistorico } = useHistorico(id)
  const copiar = useAcao(api.novaVersao)
  const excluir = useAcao(api.excluirFicha)
  const registrar = useAcao(api.registrarHistorico)
  const gravarCusto = useAcao((v: { produtoId: number; valor: number }) =>
    api.gravarCusto(v.produtoId, v.valor),
  )

  async function executar<T>(acao: () => Promise<T>, sucesso: string, depois?: (r: T) => void) {
    try {
      const resultado = await acao()
      message.success(sucesso)
      depois?.(resultado)
    } catch (erro) {
      message.error((erro as AppError).message)
    }
  }

  if (erroRegistro && !ficha) return <RegistroIndisponivel erro={erroRegistro} voltarPara="/producao/fichas" />

  if (!ficha) return <Spin />

  return (
    <Flex vertical gap={16}>
      <Flex justify="space-between" align="center" wrap="wrap" gap={12}>
        <Title level={3} style={{ margin: 0 }}>
          {ficha.descricao} <Tag>v{ficha.versao}</Tag>
          <Tag>{TIPO_FICHA_LABEL[ficha.tipo]}</Tag>
          {ficha.situacao === 'INATIVO' && <Tag color="warning">Inativa</Tag>}
        </Title>
        <Flex gap={8} wrap="wrap" className="nao-imprimir">
          <Button icon={<PrinterOutlined />} onClick={() => window.print()}>
            Imprimir
          </Button>
          <Button
            icon={<DownloadOutlined />}
            disabled={!custo}
            onClick={() => custo && baixarCsv(`ficha-${id}.csv`, custoParaCsv(custo))}
          >
            Exportar CSV
          </Button>
          {podeGerenciar && (
            <>
              <Button
                icon={<CopyOutlined />}
                loading={copiar.isPending}
                onClick={() =>
                  executar(
                    () => copiar.mutateAsync(id),
                    'Nova versão criada.',
                    (f) => navigate(`/producao/fichas/${f.id}/editar`),
                  )
                }
              >
                Nova versão
              </Button>
              <Popconfirm
                title="Excluir esta ficha e o histórico de custo dela?"
                onConfirm={() =>
                  executar(
                    () => excluir.mutateAsync(id),
                    'Ficha excluída.',
                    () => navigate('/producao/fichas'),
                  )
                }
              >
                <Button danger>Excluir</Button>
              </Popconfirm>
              <Button
                type="primary"
                icon={<EditOutlined />}
                onClick={() => navigate(`/producao/fichas/${id}/editar`)}
              >
                Editar
              </Button>
            </>
          )}
        </Flex>
      </Flex>

      {ficha.observacao && (
        <Paragraph style={{ whiteSpace: 'pre-wrap' }}>{ficha.observacao}</Paragraph>
      )}
      {error && <Alert type="error" showIcon title={(error as unknown as AppError).message} />}

      {custo && (
        <>
          <Card title={`${custo.codigoInterno} — ${custo.nome}`}>
            <Flex gap={32} wrap="wrap" align="flex-end" style={{ marginBottom: 16 }}>
              <div>
                <div>Quantidade ({custo.unidade})</div>
                <InputNumber<number>
                  min={0.000001}
                  value={quantidade ?? ficha.rendimento}
                  onChange={(v) => setQuantidade(v ?? undefined)}
                  decimalSeparator=","
                />
              </div>
              <Statistic
                title={custo.completo ? 'Custo total' : 'Custo total (parcial)'}
                value={moeda(custo.custoTotal)}
              />
              <Statistic
                title={custo.completo ? 'Custo por unidade' : 'Custo por unidade (parcial)'}
                value={moeda(custo.custoUnitario)}
              />
              {custo.completo &&
                custo.custoUnitario > 0 &&
                hasAuthority(authorities, 'CADASTRO_PRODUTO_EDITAR') && (
                  <Popconfirm
                    title={`Gravar ${moeda(custo.custoUnitario)} como custo do produto?`}
                    description={`Calculado para ${custo.quantidade.toLocaleString('pt-BR')} ${custo.unidade}. Substitui o custo atual do cadastro.`}
                    onConfirm={() =>
                      executar(
                        () =>
                          gravarCusto.mutateAsync({
                            produtoId: custo.produtoId,
                            valor: custo.custoUnitario,
                          }),
                        'Custo do produto atualizado.',
                      )
                    }
                  >
                    <Button loading={gravarCusto.isPending} className="nao-imprimir">
                      Gravar custo no produto
                    </Button>
                  </Popconfirm>
                )}
            </Flex>
            {!custo.completo && (
              <Alert
                type="warning"
                showIcon
                style={{ marginBottom: 16 }}
                title="Custo incompleto: há insumo nunca comprado e sem custo no cadastro."
                description={custo.semCusto.join(', ')}
              />
            )}
            <ArvoreCusto componentes={custo.componentes} />
            {!!custo.operacoes?.length && (
              <Table
                style={{ marginTop: 16 }}
                rowKey={(o) => `${o.centro}-${o.descricao}`}
                size="small"
                pagination={false}
                scroll={{ x: 'max-content' }}
                dataSource={custo.operacoes}
                columns={[
                  { title: 'Operação', dataIndex: 'descricao' },
                  { title: 'Centro', dataIndex: 'centro' },
                  { title: 'Minutos', dataIndex: 'minutos', align: 'right' },
                  { title: 'Custo/hora', dataIndex: 'custoHora', align: 'right', render: moeda },
                  {
                    title: 'Mão de obra/máquina',
                    dataIndex: 'custoTotal',
                    align: 'right',
                    render: moeda,
                  },
                ]}
              />
            )}
          </Card>
          <SimulacaoCard custo={custo} />
          <PrecoCard fichaId={id} empresaId={ficha.empresaId} />
        </>
      )}

      <Card
        title="Histórico de custo"
        extra={
          podeGerenciar && (
            <Button
              icon={<SaveOutlined />}
              className="nao-imprimir"
              loading={registrar.isPending}
              onClick={() => executar(() => registrar.mutateAsync(id), 'Custo de hoje registrado.')}
            >
              Registrar custo atual
            </Button>
          )
        }
      >
        <Table<CustoHistorico>
          rowKey="id"
          size="small"
          loading={carregandoHistorico}
          dataSource={historico ?? []}
          pagination={false}
          scroll={{ x: 'max-content' }}
          columns={[
            {
              title: 'Data',
              dataIndex: 'data',
              render: (d: string) => new Date(d).toLocaleString('pt-BR'),
            },
            { title: 'Quantidade', dataIndex: 'quantidade', align: 'right' },
            { title: 'Custo total', dataIndex: 'custoTotal', align: 'right', render: moeda },
            { title: 'Por unidade', dataIndex: 'custoUnitario', align: 'right', render: moeda },
            {
              title: '',
              dataIndex: 'completo',
              render: (c: boolean) => !c && <Tag color="warning">Parcial</Tag>,
            },
            { title: 'Registrado por', dataIndex: 'registradoPor' },
          ]}
        />
      </Card>
    </Flex>
  )
}
