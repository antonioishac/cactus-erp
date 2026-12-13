import { useEffect, useState } from 'react'
import { Alert, App, Button, Flex, Form, Input, InputNumber, Modal, Segmented, Select } from 'antd'
import { DeleteOutlined, PlusOutlined } from '@ant-design/icons'
import { useAtualizarRegra, useCriarRegra, useTodasContas, useTodosCentrosCusto } from '../queries'
import { BASE_VALOR_PARTIDA_LABEL, EVENTO_CONTABIL_LABEL, MARCADORES_HISTORICO, TIPO_PARTIDA_LABEL, marcadoresInvalidos } from '../types'
import type { EventoContabil, RegraContabilizacaoRequest, RegraContabilizacaoResponse } from '../types'
import { paraRequest, validarPartidas } from '../regraPartidas'
import type { PartidaForm } from '../regraPartidas'

interface Props {
  open: boolean
  empresaId: number
  valorInicial?: RegraContabilizacaoResponse
  onClose: () => void
}

type Modo = 'PAR' | 'PARTIDAS'

interface FormValues extends Omit<RegraContabilizacaoRequest, 'partidas'> {
  partidas?: PartidaForm[]
}

const PARTIDAS_INICIAIS: PartidaForm[] = [
  { tipoPartida: 'DEBITO', baseValor: 'TOTAL', percentual: 100 },
  { tipoPartida: 'CREDITO', baseValor: 'TOTAL', percentual: 100 },
]

export default function RegraContabilizacaoModal({ open, empresaId, valorInicial, onClose }: Props) {
  const { message } = App.useApp()
  const [form] = Form.useForm<FormValues>()
  const [modo, setModo] = useState<Modo>('PAR')
  const criar = useCriarRegra()
  const atualizar = useAtualizarRegra()
  const salvando = criar.isPending || atualizar.isPending

  const { data: contas, isLoading: carregandoContas } = useTodasContas(empresaId)
  const { data: centros } = useTodosCentrosCusto(empresaId)
  const contasAnaliticas = contas?.filter((c) => c.contaAnalitica)

  const partidasWatch = Form.useWatch('partidas', form)
  const errosPartidas = modo === 'PARTIDAS' ? validarPartidas(partidasWatch ?? []) : []

  // Ajusta o modo durante a renderização quando o modal abre/troca de regra (evita setState em effect).
  const chaveAbertura = open ? (valorInicial?.id ?? 'nova') : null
  const [chaveAnterior, setChaveAnterior] = useState<number | 'nova' | null>(null)
  if (chaveAbertura !== chaveAnterior) {
    setChaveAnterior(chaveAbertura)
    if (chaveAbertura !== null) {
      setModo(valorInicial?.partidas && valorInicial.partidas.length > 0 ? 'PARTIDAS' : 'PAR')
    }
  }

  useEffect(() => {
    if (!open) return
    const temPartidas = !!valorInicial?.partidas && valorInicial.partidas.length > 0
    if (valorInicial) {
      form.setFieldsValue({
        ...valorInicial,
        partidas: temPartidas
          ? [...valorInicial.partidas!]
              .sort((a, b) => a.ordem - b.ordem)
              .map((p) => ({
                tipoPartida: p.tipoPartida,
                contaId: p.contaId,
                centroCustoId: p.centroCustoId,
                baseValor: p.baseValor,
                percentual: Number(p.percentual),
              }))
          : PARTIDAS_INICIAIS,
      })
    } else {
      form.setFieldsValue({
        empresaId,
        situacao: 'ATIVO',
        historicoModelo: '{evento} {origemId}',
        partidas: PARTIDAS_INICIAIS,
      })
    }
  }, [open, valorInicial, empresaId, form])

  const handleOk = () => {
    form.validateFields().then(async (valores) => {
      const { partidas, contaDebitoId, contaCreditoId, centroCustoId, ...resto } = valores
      let request: RegraContabilizacaoRequest
      if (modo === 'PARTIDAS') {
        const erros = validarPartidas(partidas ?? [])
        if (erros.length > 0) {
          message.error(erros[0])
          return
        }
        request = { ...resto, empresaId, partidas: paraRequest(partidas ?? []) }
      } else {
        request = { ...resto, empresaId, contaDebitoId, contaCreditoId, centroCustoId }
      }
      try {
        if (valorInicial) {
          await atualizar.mutateAsync({ id: valorInicial.id, request })
          message.success('Regra atualizada.')
        } else {
          await criar.mutateAsync(request)
          message.success('Regra criada.')
        }
        form.resetFields()
        onClose()
      } catch (erro) {
        message.error(erro instanceof Error ? erro.message : 'Falha ao salvar regra.')
      }
    })
  }

  const opcoesConta = contasAnaliticas?.map((c) => ({ value: c.id, label: `${c.codigo} — ${c.nome}` }))
  const opcoesCentro = centros?.map((c) => ({ value: c.id, label: `${c.codigo} — ${c.nome}` }))
  const obrigatorioNoPar = modo === 'PAR'

  return (
    <Modal
      title={valorInicial ? 'Editar regra de contabilização' : 'Nova regra de contabilização'}
      open={open}
      onCancel={onClose}
      onOk={handleOk}
      okText="Salvar"
      cancelText="Cancelar"
      confirmLoading={salvando}
      okButtonProps={{ disabled: errosPartidas.length > 0 }}
      destroyOnHidden
      width={modo === 'PARTIDAS' ? 900 : 600}
    >
      <Form form={form} name="regraContabilizacaoForm" layout="vertical">
        <Form.Item name="evento" label="Evento" rules={[{ required: true, message: 'Informe o evento' }]}>
          <Select
            disabled={!!valorInicial}
            placeholder="Evento de negócio"
            options={Object.entries(EVENTO_CONTABIL_LABEL).map(([value, label]) => ({ value, label }))}
          />
        </Form.Item>
        <Form.Item name="descricao" label="Descrição" rules={[{ max: 150 }]}>
          <Input />
        </Form.Item>

        <Form.Item label="Modo da regra">
          <Segmented<Modo>
            value={modo}
            onChange={setModo}
            options={[
              { value: 'PAR', label: 'Par simples' },
              { value: 'PARTIDAS', label: 'Várias partidas/rateio' },
            ]}
          />
        </Form.Item>

        {modo === 'PAR' && (
          <>
            <Form.Item
              name="contaDebitoId"
              label="Conta de débito"
              rules={[{ required: obrigatorioNoPar, message: 'Informe a conta de débito' }]}
            >
              <Select showSearch loading={carregandoContas} optionFilterProp="label" options={opcoesConta} placeholder="Conta analítica" />
            </Form.Item>
            <Form.Item
              name="contaCreditoId"
              label="Conta de crédito"
              dependencies={['contaDebitoId']}
              rules={[
                { required: obrigatorioNoPar, message: 'Informe a conta de crédito' },
                ({ getFieldValue }) => ({
                  validator: (_, valor) =>
                    valor && valor === getFieldValue('contaDebitoId')
                      ? Promise.reject(new Error('Débito e crédito devem ser contas diferentes'))
                      : Promise.resolve(),
                }),
              ]}
            >
              <Select showSearch loading={carregandoContas} optionFilterProp="label" options={opcoesConta} placeholder="Conta analítica" />
            </Form.Item>
            <Form.Item name="centroCustoId" label="Centro de custo (opcional)">
              <Select allowClear showSearch optionFilterProp="label" options={opcoesCentro} />
            </Form.Item>
          </>
        )}

        {modo === 'PARTIDAS' && (
          <>
            <Alert
              type="info"
              showIcon
              style={{ marginBottom: 12 }}
              title="Cada grupo (tipo + base do valor) deve somar 100%."
              description="Débitos e créditos precisam cobrir os mesmos componentes do valor (Total, Principal, Juros, Multa, Desconto) para a partida dobrada fechar."
            />
            <Form.List name="partidas">
              {(campos, { add, remove }) => (
                <>
                  {campos.map(({ key, name, ...resto }) => (
                    <Flex key={key} gap={8} align="start" wrap>
                      <Form.Item {...resto} name={[name, 'tipoPartida']} rules={[{ required: true, message: 'Tipo' }]} style={{ width: 110 }}>
                        <Select options={Object.entries(TIPO_PARTIDA_LABEL).map(([value, label]) => ({ value, label }))} placeholder="Tipo" />
                      </Form.Item>
                      <Form.Item {...resto} name={[name, 'contaId']} rules={[{ required: true, message: 'Informe a conta' }]} style={{ width: 250 }}>
                        <Select showSearch loading={carregandoContas} optionFilterProp="label" options={opcoesConta} placeholder="Conta analítica" />
                      </Form.Item>
                      <Form.Item {...resto} name={[name, 'centroCustoId']} style={{ width: 170 }}>
                        <Select allowClear showSearch optionFilterProp="label" options={opcoesCentro} placeholder="Centro de custo" />
                      </Form.Item>
                      <Form.Item {...resto} name={[name, 'baseValor']} style={{ width: 120 }}>
                        <Select options={Object.entries(BASE_VALOR_PARTIDA_LABEL).map(([value, label]) => ({ value, label }))} />
                      </Form.Item>
                      <Form.Item
                        {...resto}
                        name={[name, 'percentual']}
                        rules={[{ type: 'number', min: 0.000001, max: 100, message: '0 a 100' }]}
                        style={{ width: 90 }}
                      >
                        <InputNumber min={0} max={100} precision={6} placeholder="%" style={{ width: '100%' }} aria-label="Percentual" />
                      </Form.Item>
                      <Button
                        type="text"
                        danger
                        icon={<DeleteOutlined />}
                        aria-label="Remover partida"
                        disabled={campos.length <= 2}
                        onClick={() => remove(name)}
                      />
                    </Flex>
                  ))}
                  <Button
                    type="dashed"
                    icon={<PlusOutlined />}
                    onClick={() => add({ tipoPartida: 'DEBITO', baseValor: 'TOTAL', percentual: 100 })}
                    style={{ marginBottom: 12 }}
                  >
                    Adicionar partida
                  </Button>
                </>
              )}
            </Form.List>
            {errosPartidas.length > 0 && (
              <Alert
                type="error"
                showIcon
                style={{ marginBottom: 12 }}
                title="Ajuste as partidas antes de salvar"
                description={
                  <ul style={{ margin: 0, paddingLeft: 18 }}>
                    {errosPartidas.map((e) => (
                      <li key={e}>{e}</li>
                    ))}
                  </ul>
                }
              />
            )}
          </>
        )}

        <Alert
          type="info"
          showIcon
          style={{ marginBottom: 12 }}
          title={`Marcadores disponíveis no histórico: ${MARCADORES_HISTORICO.join('  ')}`}
          description="{evento}: nome do evento; {origemId}: número da venda/compra/título de origem; {documento}: número do documento."
        />
        <Form.Item
          name="historicoModelo"
          label="Modelo de histórico"
          rules={[
            { required: true, message: 'Informe o modelo de histórico' },
            { max: 250 },
            {
              validator: (_, valor?: string) => {
                const invalidos = valor ? marcadoresInvalidos(valor) : []
                return invalidos.length > 0
                  ? Promise.reject(new Error(`Marcador(es) inválido(s): ${invalidos.join(', ')}`))
                  : Promise.resolve()
              },
            },
          ]}
        >
          <Input.TextArea rows={2} showCount maxLength={250} />
        </Form.Item>
      </Form>
    </Modal>
  )
}

export type { EventoContabil }
