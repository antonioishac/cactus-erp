import { moeda } from '@shared/format/moeda'
import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Card, Flex, Select, Table, Tag, Typography } from 'antd'
import dayjs from 'dayjs'
import { ClienteResumoCell } from './ResumoCells'
import { useNotasFiscais } from './queries'
import { SITUACAO_NOTA_FISCAL_LABEL } from './types'
import type { NotaFiscalEletronicaResponse, SituacaoNotaFiscal } from './types'

const { Title } = Typography
const TAMANHO_PAGINA = 10

const COR_SITUACAO: Record<string, string> = {
  RASCUNHO: 'default',
  ENVIADA: 'processing',
  AUTORIZADA: 'success',
  REJEITADA: 'error',
  DENEGADA: 'error',
  ERRO: 'error',
  CANCELADA: 'default',
}

/** Sem `POST`/formulário de criação nesta tela — NF-e nasce a partir de uma Venda `CONFIRMADA` (botão "Gerar NF-e" na `VendaDetailPage`, `features/vendas`). */
export default function NotasFiscaisListPage() {
  const navigate = useNavigate()
  const [pagina, setPagina] = useState(0)
  const [situacao, setSituacao] = useState<SituacaoNotaFiscal | undefined>()
  const { data, isLoading, isPlaceholderData } = useNotasFiscais(pagina, TAMANHO_PAGINA, situacao)

  return (
    <Flex vertical gap={16}>
      <Title level={3} style={{ margin: 0 }}>
        Notas Fiscais Eletrônicas (NF-e)
      </Title>

      <Card>
        <Flex gap={12} style={{ marginBottom: 16 }}>
          <Select
            allowClear
            placeholder="Todas as situações"
            style={{ width: 220 }}
            value={situacao}
            onChange={(valor) => {
              setSituacao(valor)
              setPagina(0)
            }}
            options={Object.entries(SITUACAO_NOTA_FISCAL_LABEL).map(([value, label]) => ({ value, label }))}
          />
        </Flex>
        <Table<NotaFiscalEletronicaResponse>
          rowKey="id"
          locale={{ emptyText: situacao ? 'Nenhuma nota nesta situação.' : 'Nenhuma nota fiscal emitida ainda.' }}
          loading={isLoading || isPlaceholderData}
          dataSource={data?.conteudo ?? []}
          onRow={(nota) => ({
            style: { cursor: 'pointer' },
            onClick: () => navigate(`/fiscal/notas-fiscais/${nota.id}`),
          })}
          pagination={{
            current: pagina + 1,
            pageSize: TAMANHO_PAGINA,
            total: data?.totalRegistros ?? 0,
            onChange: (novaPagina) => setPagina(novaPagina - 1),
            showTotal: (total) => `${total} nota(s)`,
          }}
          columns={[
            { title: 'Venda', key: 'origem', render: (_, nota) => (nota.pedidoId ? `Pedido #${nota.pedidoId}` : `#${nota.vendaId}`) },
            { title: 'Cliente', key: 'cliente', render: (_, nota) => (nota.pedidoId ? 'Comprador da loja' : <ClienteResumoCell clienteId={nota.clienteId} />) },
            { title: 'Série/Número', key: 'numero', render: (_, nota) => (nota.numero ? `${nota.serie}/${nota.numero}` : '—') },
            { title: 'Emissão', dataIndex: 'dataEmissao', render: (v?: string) => (v ? dayjs(v).format('DD/MM/YYYY HH:mm') : '—') },
            { title: 'Total', dataIndex: 'valorTotal', align: 'right', render: (v: number) => moeda(v) },
            {
              title: 'Situação',
              dataIndex: 'situacao',
              render: (situacao: keyof typeof SITUACAO_NOTA_FISCAL_LABEL, nota) => (
                <>
                  <Tag color={COR_SITUACAO[situacao]}>{SITUACAO_NOTA_FISCAL_LABEL[situacao]}</Tag>
                  {nota.integracaoErro && <Tag color="warning">Pendência</Tag>}
                </>
              ),
            },
          ]}
        />
      </Card>
    </Flex>
  )
}
