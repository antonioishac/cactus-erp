import { useState } from 'react'
import { Alert, App, Button, Flex, Modal, Select, Table, Typography } from 'antd'
import { useAuth } from '@features/auth/useAuth'
import { useDepositosAtivos } from '@features/estoque/queries'
import { useBuscaClientesParaSelecao, useClienteResumo } from '@features/financeiro/queries'
import { useSincronizarErp, useSituacaoErp, useVincularClienteErp, useVincularDepositoErp, useVincularEmLoteErp } from '../queries'
import type { LojaResponse, SituacaoErpResponse } from '../types'
import ImportarDoErp from './ImportarDoErp'
import VendaErpCampos, { type VinculoVenda } from './VendaErpCampos'

const { Paragraph, Text } = Typography

const LANCAMENTO: Record<string, string> = {
  SAIDA: 'Saída de estoque',
  ENTRADA: 'Estorno de estoque',
  TITULO: 'Conta a receber',
  CANCELAMENTO_TITULO: 'Cancelar título',
  VENDA: 'Venda no ERP',
  CANCELAMENTO_VENDA: 'Cancelar venda',
  RECEBIMENTO: 'Baixar título',
  TAXA_ENTREGADOR: 'Taxa do entregador',
}

interface Props {
  loja: LojaResponse
  onClose: () => void
}

export default function ModoCanalModal({ loja, onClose }: Props) {
  const { message } = App.useApp()
  const { lojaId } = useAuth()
  const ehStaff = lojaId == null
  const { data: situacao, isLoading } = useSituacaoErp(loja.id)
  const { data: depositos } = useDepositosAtivos(ehStaff ? loja.empresaId : undefined)
  const vincular = useVincularDepositoErp(loja.id)
  const sincronizar = useSincronizarErp(loja.id)
  const vincularCliente = useVincularClienteErp(loja.id)
  const vincularLote = useVincularEmLoteErp(loja.id)
  const [termoCliente, setTermoCliente] = useState<string | undefined>(undefined)
  const { data: clientes } = useBuscaClientesParaSelecao(termoCliente)
  const { data: clienteAtual } = useClienteResumo(ehStaff ? situacao?.clienteErpId : undefined)

  const opcoesCliente = clientes?.map((c) => ({ value: c.id, label: c.nome })) ?? []
  if (clienteAtual && !opcoesCliente.some((o) => o.value === clienteAtual.id)) {
    opcoesCliente.unshift({ value: clienteAtual.id, label: clienteAtual.nome })
  }

  async function executar(acao: () => Promise<unknown>, sucesso: string) {
    try {
      await acao()
      message.success(sucesso)
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha na integração com o ERP.')
    }
  }

  return (
    <Modal title={`Integração com o ERP — ${loja.nome}`} open onCancel={onClose} footer={null} width={720}>
      <Paragraph type="secondary">
        Com um depósito definido, preço e estoque das variantes vinculadas vêm do ERP e cada venda paga dá baixa nele. Com um
        cliente definido, cada venda paga gera uma conta a receber em nome dele.
      </Paragraph>

      {ehStaff &&
        (loja.empresaId ? (
          <Select
            allowClear
            style={{ width: '100%', marginBottom: 16 }}
            placeholder="Sem integração (loja independente)"
            value={situacao?.depositoErpId}
            loading={isLoading || vincular.isPending}
            onChange={(v) => executar(() => vincular.mutateAsync(v), 'Integração atualizada.')}
            options={depositos?.map((d) => ({ value: d.id, label: d.nome }))}
          />
        ) : (
          <Alert type="info" showIcon style={{ marginBottom: 16 }} title="Defina a empresa da loja antes de escolher o depósito." />
        ))}

      {ehStaff && loja.empresaId && (
        <Select
          allowClear
          showSearch
          filterOption={false}
          style={{ width: '100%', marginBottom: 16 }}
          placeholder="Cliente das vendas online (ex.: Consumidor da loja virtual) — sem título se vazio"
          value={situacao?.clienteErpId}
          loading={vincularCliente.isPending}
          onSearch={setTermoCliente}
          onChange={(v) => executar(() => vincularCliente.mutateAsync(v), 'Integração atualizada.')}
          options={opcoesCliente}
        />
      )}

      {ehStaff && loja.empresaId && (
        <VendaErpCampos lojaId={loja.id} atual={(situacao as { venda?: VinculoVenda } | undefined)?.venda} />
      )}

      {ehStaff && (
        <Flex vertical gap={8} style={{ marginBottom: 16 }}>
          <Button loading={vincularLote.isPending} onClick={() => executar(() => vincularLote.mutateAsync(true), 'Prévia pronta.')}>
            Ver prévia do vínculo pelo GTIN ou SKU
          </Button>
          {vincularLote.variables && (vincularLote.data?.vinculos?.length ?? 0) > 0 && (
            <Button
              type="primary"
              loading={vincularLote.isPending}
              onClick={() => executar(() => vincularLote.mutateAsync(false), 'Vínculo em lote concluído.')}
            >
              Confirmar vínculo de {vincularLote.data?.vinculos.length} variante(s)
            </Button>
          )}
          {vincularLote.data && (
            <Alert
              type={vincularLote.data.semVinculo.length ? 'warning' : 'success'}
              showIcon
              title={`${vincularLote.variables ? `${vincularLote.data.vinculos.length} variante(s) a vincular` : `${vincularLote.data.vinculadas} variante(s) vinculada(s)`}, ${vincularLote.data.semVinculo.length} sem vínculo`}
              description={vincularLote.data.semVinculo.slice(0, 10).map((s) => (
                <div key={s.sku}>
                  {s.sku}: {s.motivo}
                </div>
              ))}
            />
          )}
        </Flex>
      )}

      {ehStaff && loja.empresaId && (
        <div style={{ marginBottom: 16 }}>
          <ImportarDoErp lojaId={loja.id} />
        </div>
      )}

      <Flex justify="space-between" align="center" style={{ marginBottom: 8 }}>
        <Text>
          {situacao?.variantesVinculadas ?? 0} variante(s) vinculada(s) · {situacao?.lancamentosPendentes ?? 0} lançamento(s)
          pendente(s)
        </Text>
        <Button
          type="primary"
          disabled={!situacao?.depositoErpId && !situacao?.clienteErpId}
          loading={sincronizar.isPending}
          onClick={() => executar(() => sincronizar.mutateAsync(), 'Sincronização concluída.')}
        >
          Sincronizar agora
        </Button>
      </Flex>

      <Table<SituacaoErpResponse['pendencias'][number]>
        size="small"
        rowKey={(p) => `${p.pedidoId}-${p.tipo}-${p.quantidade}-${p.tentativas}`}
        dataSource={situacao?.pendencias ?? []}
        pagination={false}
        locale={{ emptyText: 'Nada pendente no ERP' }}
        columns={[
          { title: 'Pedido', dataIndex: 'pedidoId', render: (v: number) => `#${v}` },
          { title: 'Lançamento', dataIndex: 'tipo', render: (v: string) => LANCAMENTO[v] ?? v },
          { title: 'Qtde / valor', dataIndex: 'quantidade', align: 'right' },
          { title: 'Situação', dataIndex: 'situacao', render: (v) => (v === 'REJEITADO' ? 'Recusado pelo ERP' : 'Aguardando') },
          { title: 'Último erro', dataIndex: 'ultimoErro', ellipsis: true },
        ]}
      />
    </Modal>
  )
}
