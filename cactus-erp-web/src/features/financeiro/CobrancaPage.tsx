import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Card, Flex, Form, Input, List, Modal, Select, Table, Tag, Typography } from 'antd'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { moeda } from '@shared/format/moeda'
import { buscarFilaCobranca, buscarHistoricoCobranca, registrarCobranca } from './api'
import { ClienteResumoCell } from './ResumoCells'
import type { CanalCobranca, ItemFilaCobranca, RegistroCobrancaRequest } from './types'

const { Title, Text } = Typography

const ETAPA: Record<ItemFilaCobranca['etapa'], { rotulo: string; cor: string }> = {
  LEMBRETE: { rotulo: 'Lembrete (1 a 7 dias)', cor: 'blue' },
  SEGUNDO_AVISO: { rotulo: '2º aviso (8 a 15)', cor: 'gold' },
  NOTIFICACAO: { rotulo: 'Notificação (16 a 30)', cor: 'orange' },
  NEGOCIACAO: { rotulo: 'Negociação (31+)', cor: 'red' },
}

const CANAIS: { value: CanalCobranca; label: string }[] = [
  { value: 'WHATSAPP', label: 'WhatsApp' },
  { value: 'TELEFONE', label: 'Telefone' },
  { value: 'EMAIL', label: 'E-mail' },
  { value: 'PRESENCIAL', label: 'Presencial' },
  { value: 'CARTA', label: 'Carta' },
]

const data = (v: string | null) => (v ? dayjs(v).format('DD/MM/YYYY') : '—')

/** Fila de títulos vencidos por etapa. Não envia mensagens: registra o contato feito. */
export default function CobrancaPage() {
  const { message } = App.useApp()
  const { empresaAtivaId, authorities } = useAuth()
  const podeRegistrar = hasAuthority(authorities, 'FINANCEIRO_LANCAR')
  const cliente = useQueryClient()
  const [titulo, setTitulo] = useState<ItemFilaCobranca>()
  const [form] = Form.useForm<RegistroCobrancaRequest>()

  const { data: fila, isLoading } = useQuery({
    queryKey: ['cobranca-fila', empresaAtivaId],
    queryFn: () => buscarFilaCobranca(empresaAtivaId as number),
    enabled: !!empresaAtivaId,
  })
  const historico = useQuery({
    queryKey: ['cobranca-historico', titulo?.contaReceberId],
    queryFn: () => buscarHistoricoCobranca(titulo!.contaReceberId),
    enabled: !!titulo,
  })
  const registrar = useMutation({
    mutationFn: (request: RegistroCobrancaRequest) => registrarCobranca(titulo!.contaReceberId, request),
    onSuccess: () => {
      cliente.invalidateQueries({ queryKey: ['cobranca-fila'] })
      cliente.invalidateQueries({ queryKey: ['cobranca-historico'] })
      message.success('Contato registrado')
      setTitulo(undefined)
    },
    onError: (erro) => message.error(erro.message),
  })

  return (
    <Flex vertical gap={16}>
      <Title level={3} style={{ margin: 0 }}>
        Régua de Cobrança
      </Title>

      <Card>
        <Table<ItemFilaCobranca>
          rowKey="contaReceberId"
          size="small"
          loading={isLoading}
          dataSource={fila ?? []}
          locale={{ emptyText: 'Nenhum título vencido' }}
          columns={[
            { title: 'Cliente', render: (_, i) => <ClienteResumoCell clienteId={i.clienteId} /> },
            { title: 'Documento', dataIndex: 'numeroDocumento', render: (v) => v || '—' },
            { title: 'Vencimento', dataIndex: 'dataVencimento', render: data },
            { title: 'Atraso', dataIndex: 'diasAtraso', render: (v: number) => `${v} dia(s)` },
            { title: 'Valor atualizado', dataIndex: 'valorAtualizado', align: 'right', render: moeda },
            {
              title: 'Etapa',
              dataIndex: 'etapa',
              filters: Object.entries(ETAPA).map(([value, e]) => ({ value, text: e.rotulo })),
              onFilter: (value, i) => i.etapa === value,
              render: (v: ItemFilaCobranca['etapa']) => <Tag color={ETAPA[v].cor}>{ETAPA[v].rotulo}</Tag>,
            },
            { title: 'Último contato', dataIndex: 'ultimoContato', render: data },
            { title: 'Promessa', dataIndex: 'promessaPara', render: data },
            {
              title: 'Situação',
              dataIndex: 'pendente',
              filters: [{ value: true, text: 'A cobrar' }],
              onFilter: (_, i) => i.pendente,
              render: (v: boolean) => (v ? <Tag color="error">A cobrar</Tag> : <Tag>Em acompanhamento</Tag>),
            },
            {
              title: '',
              render: (_, i) => (
                <Button
                  size="small"
                  onClick={() => {
                    form.resetFields()
                    setTitulo(i)
                  }}
                >
                  Contatos
                </Button>
              ),
            },
          ]}
        />
      </Card>

      <Modal
        title="Contatos de cobrança"
        open={!!titulo}
        onCancel={() => setTitulo(undefined)}
        onOk={() => form.submit()}
        okText="Registrar contato"
        cancelText="Fechar"
        okButtonProps={{ disabled: !podeRegistrar }}
        confirmLoading={registrar.isPending}
      >
        <Form form={form} name="cobrancaForm" layout="vertical" disabled={!podeRegistrar} onFinish={(v) => registrar.mutate(v)}>
          <Form.Item name="canal" label="Canal" rules={[{ required: true, message: 'Escolha o canal' }]}>
            <Select options={CANAIS} />
          </Form.Item>
          <Form.Item name="observacao" label="O que foi tratado" rules={[{ required: true, whitespace: true, message: 'Descreva o contato' }]}>
            <Input.TextArea rows={3} maxLength={500} />
          </Form.Item>
          <Form.Item name="promessaPara" label="Prometeu pagar em">
            <Input type="date" min={dayjs().format('YYYY-MM-DD')} />
          </Form.Item>
        </Form>
        <List
          size="small"
          loading={historico.isLoading && !!titulo}
          dataSource={historico.data ?? []}
          locale={{ emptyText: 'Sem contatos registrados' }}
          renderItem={(r) => (
            <List.Item>
              <Flex vertical>
                <Text type="secondary">
                  {data(r.dataContato)} · {CANAIS.find((c) => c.value === r.canal)?.label} · {r.registradoPor}
                  {r.promessaPara && ` · promessa para ${data(r.promessaPara)}`}
                </Text>
                <Text>{r.observacao}</Text>
              </Flex>
            </List.Item>
          )}
        />
      </Modal>
    </Flex>
  )
}
