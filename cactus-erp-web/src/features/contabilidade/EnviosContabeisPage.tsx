import { useState } from 'react'
import { Alert, App, Button, Card, Flex, Segmented, Select, Table, Tag, Typography } from 'antd'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { useEnvios, useReenviarEnvio } from './queries'
import { EVENTO_CONTABIL_LABEL } from './types'
import type { EnvioContabilResponse, OrigemEnvio, SituacaoEnvio } from './types'

const { Title, Paragraph } = Typography
const TAMANHO_PAGINA = 10

const SITUACAO: Record<SituacaoEnvio, [string, string]> = {
  PENDENTE: ['Pendente', 'gold'],
  RECUSADO: ['Recusado', 'error'],
  ENVIADO: ['Enviado', 'success'],
}

const OPERACAO: Record<EnvioContabilResponse['operacao'], string> = {
  CONTABILIZAR: 'Lançar',
  ESTORNAR: 'Estornar',
  AJUSTAR: 'Ajustar',
}

/** O serviço guarda "HTTP 422 {problem+json}": mostra só a mensagem ao usuário. */
function mensagemErro(erro?: string | null): string {
  if (!erro) return ''
  const detalhe = /"detail":"((?:[^"\\]|\\.)*)"/.exec(erro)?.[1]
  return detalhe ?? erro
}

const dataHora = (v?: string | null) => (v ? dayjs(v).format('DD/MM/YYYY HH:mm') : '—')

export default function EnviosContabeisPage() {
  const { message } = App.useApp()
  const { empresaAtivaId, authorities } = useAuth()
  const podeLancar = hasAuthority(authorities, 'CONTABIL_LANCAR')
  const [origem, setOrigem] = useState<OrigemEnvio>('vendas')
  const [situacao, setSituacao] = useState<SituacaoEnvio | undefined>(undefined)
  const [pagina, setPagina] = useState(0)

  const { data, isLoading, error } = useEnvios(
    origem,
    empresaAtivaId ?? -1,
    situacao,
    pagina,
    TAMANHO_PAGINA,
  )
  const reenviar = useReenviarEnvio(origem)

  async function executarReenvio(id: number) {
    try {
      const envio = await reenviar.mutateAsync(id)
      if (envio.situacao === 'ENVIADO') message.success('Enviado à contabilidade.')
      else
        message.warning(
          mensagemErro(envio.ultimoErro) ||
            'Continua pendente; o envio será repetido automaticamente.',
        )
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao reenviar.')
    }
  }

  return (
    <Flex vertical gap={16}>
      <Title level={3} style={{ margin: 0 }}>
        Envios à Contabilidade
      </Title>
      <Paragraph type="secondary" style={{ margin: 0 }}>
        Fila de entrega de cada módulo. Pendentes são repetidos automaticamente; recusados precisam
        de correção antes do reenvio.
      </Paragraph>

      <Card>
        <Flex gap={12} wrap style={{ marginBottom: 16 }}>
          <Segmented<OrigemEnvio>
            value={origem}
            onChange={(valor) => {
              setOrigem(valor)
              setPagina(0)
            }}
            options={[
              { value: 'vendas', label: 'Vendas' },
              { value: 'financeiro', label: 'Financeiro' },
              { value: 'compras', label: 'Compras' },
            ]}
          />
          <Select<SituacaoEnvio>
            allowClear
            placeholder="Situação"
            style={{ width: 200 }}
            value={situacao}
            onChange={(valor) => {
              setSituacao(valor)
              setPagina(0)
            }}
            options={Object.entries(SITUACAO).map(([value, [label]]) => ({
              value: value as SituacaoEnvio,
              label,
            }))}
          />
        </Flex>
        {error && (
          <Alert type="error" showIcon title={error.message} style={{ marginBottom: 16 }} />
        )}
        <Table<EnvioContabilResponse>
          rowKey="id"
          scroll={{ x: true }}
          loading={isLoading}
          dataSource={data?.conteudo ?? []}
          pagination={{
            current: pagina + 1,
            pageSize: TAMANHO_PAGINA,
            total: data?.totalRegistros ?? 0,
            showSizeChanger: false,
            onChange: (novaPagina) => setPagina(novaPagina - 1),
            showTotal: (total) => `${total} envio(s)`,
          }}
          columns={[
            { title: 'Criado em', dataIndex: 'criadoEm', render: dataHora },
            {
              title: 'Operação',
              dataIndex: 'operacao',
              render: (v: EnvioContabilResponse['operacao']) => OPERACAO[v],
            },
            { title: 'Evento', render: (_, e) => EVENTO_CONTABIL_LABEL[e.evento] ?? e.evento },
            { title: 'Origem', dataIndex: 'origemId', render: (v: number) => `#${v}` },
            {
              title: 'Situação',
              dataIndex: 'situacao',
              render: (v: SituacaoEnvio) => <Tag color={SITUACAO[v][1]}>{SITUACAO[v][0]}</Tag>,
            },
            { title: 'Tentativas', dataIndex: 'tentativas', align: 'center' },
            {
              title: 'Enviado / próxima tentativa',
              render: (_, e) =>
                dataHora(e.situacao === 'PENDENTE' ? e.proximaTentativa : e.enviadoEm),
            },
            { title: 'Último erro', width: 320, render: (_, e) => mensagemErro(e.ultimoErro) },
            {
              title: '',
              align: 'right',
              render: (_, e) =>
                podeLancar &&
                e.situacao !== 'ENVIADO' && (
                  <Button
                    size="small"
                    loading={reenviar.isPending && reenviar.variables === e.id}
                    onClick={() => executarReenvio(e.id)}
                  >
                    Reenviar
                  </Button>
                ),
            },
          ]}
        />
      </Card>
    </Flex>
  )
}
