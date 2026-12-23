import { useState } from 'react'
import { Alert, App, Button, Card, Flex, Input, Select, Space, Table, Tooltip, Typography } from 'antd'
import { CloudDownloadOutlined, DownloadOutlined } from '@ant-design/icons'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import ManifestarDfeModal from './modals/ManifestarDfeModal'
import { ControleConsultaInfo, SituacaoManifestacaoTag } from './DfeComponentes'
import { baixarXmlDfe } from './dfeApi'
import { useConsultarDfeNovos, useDfeControle, useDfeDocumentos } from './dfeQueries'
import {
  SITUACAO_MANIFESTACAO_LABEL,
  TIPO_MANIFESTACAO_LABEL,
  consultaLiberada,
  formatarChave,
  manifestacoesDisponiveis,
} from './dfeTypes'
import type { DfeDocumentoResponse, SituacaoManifestacaoDfe, TipoManifestacao } from './dfeTypes'

const { Title } = Typography
const TAMANHO_PAGINA = 10
const BOTAO_CURTO: Record<TipoManifestacao, string> = {
  CIENCIA: 'Ciência',
  CONFIRMACAO: 'Confirmar',
  DESCONHECIMENTO: 'Desconhecer',
  NAO_REALIZADA: 'Não realizada',
}

/**
 * NF-e emitidas contra o CNPJ da empresa ativa (distribuição DF-e) e a manifestação do destinatário. Produção com
 * certificado A3 é recusada pelo backend (422): o certificado de teste só vale em homologação.
 */
export default function DfeDocumentosListPage() {
  const { message } = App.useApp()
  const { empresaAtivaId, authorities } = useAuth()
  const podeGerenciar = hasAuthority(authorities, 'FISCAL_GERENCIAR')
  const [pagina, setPagina] = useState(0)
  const [situacao, setSituacao] = useState<SituacaoManifestacaoDfe | undefined>()
  const [busca, setBusca] = useState('')
  const [alvo, setAlvo] = useState<{ documento: DfeDocumentoResponse; tipo: TipoManifestacao } | null>(null)

  const empresaId = empresaAtivaId ?? undefined
  const { data, isLoading, isPlaceholderData } = useDfeDocumentos(empresaId, pagina, TAMANHO_PAGINA, situacao, busca || undefined)
  const { data: controle } = useDfeControle(empresaId)
  const consultar = useConsultarDfeNovos()
  const liberada = consultaLiberada(controle?.proximaConsultaApos)

  async function handleConsultar() {
    if (empresaId == null) {
      return
    }
    try {
      const r = await consultar.mutateAsync(empresaId)
      message.info(`SEFAZ ${r.codigoStatus}: ${r.documentosNovos} documento(s) novo(s).`)
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao consultar a SEFAZ.')
    }
  }

  async function handleBaixarXml(id: number) {
    try {
      await baixarXmlDfe(id)
    } catch {
      message.error('Não foi possível baixar o XML.')
    }
  }

  return (
    <Flex vertical gap={16}>
      <Flex justify="space-between" align="center">
        <Title level={3} style={{ margin: 0 }}>
          NF-e Recebidas (DF-e)
        </Title>
        <Tooltip title={!podeGerenciar ? 'Sem permissão (FISCAL_GERENCIAR)' : !liberada ? 'Aguardando o intervalo mínimo da SEFAZ' : undefined}>
          <Button
            type="primary"
            icon={<CloudDownloadOutlined />}
            loading={consultar.isPending}
            disabled={!podeGerenciar || empresaId == null || !liberada}
            onClick={handleConsultar}
          >
            Consultar SEFAZ
          </Button>
        </Tooltip>
      </Flex>

      <Alert
        type="info"
        showIcon
        title="Uso restrito a homologação"
        description="A consulta e a manifestação com certificado A3 só são aceitas em homologação. A SEFAZ bloqueia consultas repetidas (consumo indevido): depois de uma consulta sem novidades, a próxima só é liberada após 1 hora."
      />
      <ControleConsultaInfo controle={controle} />

      <Card>
        <Flex gap={12} style={{ marginBottom: 16 }} wrap>
          <Select
            allowClear
            placeholder="Situação da manifestação"
            style={{ width: 220 }}
            value={situacao}
            onChange={(v) => {
              setSituacao(v)
              setPagina(0)
            }}
            options={(Object.keys(SITUACAO_MANIFESTACAO_LABEL) as SituacaoManifestacaoDfe[]).map((valor) => ({
              value: valor,
              label: SITUACAO_MANIFESTACAO_LABEL[valor],
            }))}
          />
          <Input.Search
            allowClear
            placeholder="Chave, CNPJ ou nome do emitente"
            style={{ width: 320 }}
            onSearch={(v) => {
              setBusca(v.trim())
              setPagina(0)
            }}
          />
        </Flex>
        <Table<DfeDocumentoResponse>
          rowKey="id"
          loading={isLoading || isPlaceholderData}
          dataSource={data?.conteudo ?? []}
          scroll={{ x: 'max-content' }}
          pagination={{
            current: pagina + 1,
            pageSize: TAMANHO_PAGINA,
            total: data?.totalRegistros ?? 0,
            onChange: (novaPagina) => setPagina(novaPagina - 1),
            showTotal: (total) => `${total} documento(s)`,
          }}
          columns={[
            { title: 'Chave de acesso', dataIndex: 'chaveAcesso', render: (v: string) => formatarChave(v) },
            { title: 'Emitente', dataIndex: 'nomeEmitente', render: (v: string | null) => v || '—' },
            { title: 'CNPJ', dataIndex: 'cnpjEmitente', render: (v: string | null) => v || '—' },
            {
              title: 'Emissão',
              dataIndex: 'dataEmissao',
              render: (v: string | null) => (v ? dayjs(v).format('DD/MM/YYYY HH:mm') : '—'),
            },
            {
              title: 'Valor',
              dataIndex: 'valorTotal',
              align: 'right',
              render: (v: number | null) => (v != null ? v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' }) : '—'),
            },
            {
              title: 'Manifestação',
              dataIndex: 'situacaoManifestacao',
              render: (v: SituacaoManifestacaoDfe) => <SituacaoManifestacaoTag situacao={v} />,
            },
            {
              title: 'Ações',
              key: 'acoes',
              render: (_, item) => (
                <Space wrap>
                  {manifestacoesDisponiveis(item.situacaoManifestacao).map((tipo) => (
                    <Tooltip key={tipo} title={podeGerenciar ? TIPO_MANIFESTACAO_LABEL[tipo] : 'Sem permissão (FISCAL_GERENCIAR)'}>
                      <Button size="small" disabled={!podeGerenciar} onClick={() => setAlvo({ documento: item, tipo })}>
                        {BOTAO_CURTO[tipo]}
                      </Button>
                    </Tooltip>
                  ))}
                  <Button size="small" icon={<DownloadOutlined />} aria-label="Baixar XML" onClick={() => handleBaixarXml(item.id)} />
                </Space>
              ),
            },
          ]}
        />
      </Card>

      <ManifestarDfeModal documento={alvo?.documento ?? null} tipo={alvo?.tipo ?? null} onClose={() => setAlvo(null)} />
    </Flex>
  )
}
