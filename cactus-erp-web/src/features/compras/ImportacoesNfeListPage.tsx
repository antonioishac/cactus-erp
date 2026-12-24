import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { App, Button, Card, Flex, Input, Modal, Select, Table, Tag, Typography, Upload } from 'antd'
import { CloudDownloadOutlined, UploadOutlined } from '@ant-design/icons'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { useDfeDocumentos } from '@features/fiscal/dfeQueries'
import { moeda } from '@shared/format/moeda'
import AsyncSelect from '@shared/ui/AsyncSelect'
import { useBuscaEmpresasParaSelecao } from './queries'
import {
  COR_SITUACAO_IMPORTACAO,
  SITUACAO_IMPORTACAO_LABEL,
  useEnviarXml,
  useImportacoesNfe,
  useImportarDoDfe,
  type FiltroImportacoes,
  type ImportacaoNfeResumo,
  type SituacaoImportacaoNfe,
} from './importacaoNfe'

const { Title, Text } = Typography
const TAMANHO_PAGINA = 10

function dataBr(iso: string | null) {
  return iso ? iso.slice(0, 10).split('-').reverse().join('/') : '—'
}

function ModalDfe({ empresaId, onClose }: { empresaId: number; onClose: () => void }) {
  const navigate = useNavigate()
  const { message } = App.useApp()
  const [pagina, setPagina] = useState(0)
  const [busca, setBusca] = useState<string>()
  const { data, isLoading, error } = useDfeDocumentos(empresaId, pagina, TAMANHO_PAGINA, undefined, busca)
  const importar = useImportarDoDfe()

  async function handleImportar(documentoId: number) {
    try {
      const importacao = await importar.mutateAsync(documentoId)
      if (importacao) navigate(`/compras/entradas-nfe/${importacao.id}`)
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao importar a nota.')
    }
  }

  return (
    <Modal open title="Notas recebidas pela SEFAZ (DF-e)" width={860} footer={null} onCancel={onClose}>
      <Input.Search
        allowClear
        placeholder="Chave, CNPJ ou nome do emitente"
        onSearch={(v) => {
          setBusca(v)
          setPagina(0)
        }}
        style={{ marginBottom: 12 }}
      />
      {error && <Text type="danger">{error.message}</Text>}
      <Table
        rowKey="id"
        size="small"
        loading={isLoading}
        dataSource={data?.conteudo}
        pagination={{ current: pagina + 1, pageSize: TAMANHO_PAGINA, total: data?.totalRegistros, onChange: (p) => setPagina(p - 1) }}
        columns={[
          { title: 'Emitente', dataIndex: 'nomeEmitente' },
          { title: 'Emissão', dataIndex: 'dataEmissao', render: dataBr },
          { title: 'Valor', dataIndex: 'valorTotal', align: 'right', render: (v: number | null) => moeda(v ?? 0) },
          {
            title: '',
            align: 'right',
            render: (_, d) =>
              d.tipoConteudo === 'COMPLETO' && d.situacaoNfe !== 'CANCELADA' && d.situacaoNfe !== 'DENEGADA' ? (
                <Button size="small" type="primary" loading={importar.isPending} onClick={() => handleImportar(d.id)}>
                  Dar entrada
                </Button>
              ) : (
                <Tag>{d.tipoConteudo === 'RESUMO' ? 'Só resumo: manifeste a ciência' : d.situacaoNfe}</Tag>
              ),
          },
        ]}
      />
    </Modal>
  )
}

export default function ImportacoesNfeListPage() {
  const navigate = useNavigate()
  const { message } = App.useApp()
  const { authorities } = useAuth()
  const podeReceber = hasAuthority(authorities, 'COMPRAS_RECEBER')
  const [filtro, setFiltro] = useState<FiltroImportacoes>({})
  const [pagina, setPagina] = useState(0)
  const [empresaId, setEmpresaId] = useState<number>()
  const [termoEmpresa, setTermoEmpresa] = useState<string>()
  const [dfeAberto, setDfeAberto] = useState(false)
  const { data: empresas, isLoading: carregandoEmpresas } = useBuscaEmpresasParaSelecao(termoEmpresa)
  const { data, isLoading } = useImportacoesNfe(filtro, pagina, TAMANHO_PAGINA)
  const enviar = useEnviarXml()

  async function handleArquivo(arquivo: File) {
    if (!empresaId) return
    try {
      const importacao = await enviar.mutateAsync({ empresaId, arquivo })
      if (importacao) navigate(`/compras/entradas-nfe/${importacao.id}`)
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao importar o XML.')
    }
  }

  return (
    <Flex vertical gap={16}>
      <Title level={3} style={{ margin: 0 }}>
        Entrada por NF-e
      </Title>

      {podeReceber && (
        <Card title="Nova entrada">
          <Flex gap={12} wrap="wrap" align="center">
            <AsyncSelect
              style={{ width: 320 }}
              placeholder="Empresa que recebeu a mercadoria"
              opcoes={empresas}
              carregando={carregandoEmpresas}
              termo={termoEmpresa}
              onTermoChange={setTermoEmpresa}
              toOption={(e) => ({ value: e.id, label: e.nomeFantasia || e.razaoSocial })}
              value={empresaId}
              onChange={setEmpresaId}
            />
            <Upload
              accept=".xml"
              showUploadList={false}
              disabled={!empresaId}
              beforeUpload={(arquivo) => {
                void handleArquivo(arquivo)
                return false
              }}
            >
              <Button type="primary" icon={<UploadOutlined />} disabled={!empresaId} loading={enviar.isPending}>
                Enviar XML
              </Button>
            </Upload>
            <Button icon={<CloudDownloadOutlined />} disabled={!empresaId} onClick={() => setDfeAberto(true)}>
              Buscar no DF-e
            </Button>
          </Flex>
        </Card>
      )}
      {dfeAberto && empresaId && <ModalDfe empresaId={empresaId} onClose={() => setDfeAberto(false)} />}

      <Card title="Histórico">
        <Flex gap={12} wrap="wrap" style={{ marginBottom: 16 }}>
          <Select<SituacaoImportacaoNfe>
            allowClear
            style={{ width: 220 }}
            placeholder="Situação"
            options={Object.entries(SITUACAO_IMPORTACAO_LABEL).map(([value, label]) => ({ value: value as SituacaoImportacaoNfe, label }))}
            onChange={(situacao) => {
              setFiltro((f) => ({ ...f, situacao }))
              setPagina(0)
            }}
          />
          <Input.Search
            allowClear
            style={{ width: 320 }}
            placeholder="Número, chave, CNPJ ou emitente"
            onSearch={(busca) => {
              setFiltro((f) => ({ ...f, busca }))
              setPagina(0)
            }}
          />
        </Flex>
        <Table<ImportacaoNfeResumo>
          rowKey="id"
          loading={isLoading}
          dataSource={data?.conteudo}
          pagination={{ current: pagina + 1, pageSize: TAMANHO_PAGINA, total: data?.totalRegistros, onChange: (p) => setPagina(p - 1) }}
          onRow={(i) => ({ onClick: () => navigate(`/compras/entradas-nfe/${i.id}`), style: { cursor: 'pointer' } })}
          columns={[
            { title: 'Nota', render: (_, i) => `${i.numero}${i.serie ? `/${i.serie}` : ''}` },
            { title: 'Emitente', dataIndex: 'emitenteNome' },
            { title: 'Emissão', dataIndex: 'dataEmissao', render: dataBr },
            { title: 'Valor', dataIndex: 'valorTotal', align: 'right', render: (v: number) => moeda(v) },
            { title: 'Pedido', dataIndex: 'pedidoId', render: (v: number | null) => (v ? `#${v}` : '—') },
            {
              title: 'Situação',
              dataIndex: 'situacao',
              render: (s: SituacaoImportacaoNfe) => <Tag color={COR_SITUACAO_IMPORTACAO[s]}>{SITUACAO_IMPORTACAO_LABEL[s]}</Tag>,
            },
          ]}
        />
      </Card>
    </Flex>
  )
}
