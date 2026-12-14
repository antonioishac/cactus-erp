import { Alert, App, Button, Flex, Modal, Select, Table, Typography } from 'antd'
import { useAuth } from '@features/auth/useAuth'
import { useDepositosAtivos } from '@features/estoque/queries'
import { useSincronizarErp, useSituacaoErp, useVincularDepositoErp } from '../queries'
import type { LojaResponse, SituacaoErpResponse } from '../types'

const { Paragraph, Text } = Typography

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
        Com um depósito definido, preço e estoque das variantes vinculadas vêm do ERP e cada venda paga dá baixa nele.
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

      <Flex justify="space-between" align="center" style={{ marginBottom: 8 }}>
        <Text>
          {situacao?.variantesVinculadas ?? 0} variante(s) vinculada(s) · {situacao?.lancamentosPendentes ?? 0} lançamento(s)
          pendente(s)
        </Text>
        <Button
          type="primary"
          disabled={!situacao?.depositoErpId}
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
          { title: 'Lançamento', dataIndex: 'tipo', render: (v) => (v === 'SAIDA' ? 'Saída' : 'Estorno') },
          { title: 'Qtde', dataIndex: 'quantidade', align: 'right' },
          { title: 'Situação', dataIndex: 'situacao', render: (v) => (v === 'REJEITADO' ? 'Recusado pelo ERP' : 'Aguardando') },
          { title: 'Último erro', dataIndex: 'ultimoErro', ellipsis: true },
        ]}
      />
    </Modal>
  )
}
