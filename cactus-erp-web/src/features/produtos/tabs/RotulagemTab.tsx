import { useEffect, useState, type ReactNode } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Space, Alert, App, Button, Checkbox, Col, ConfigProvider, DatePicker, Divider, Flex, Form, Input, InputNumber, Row, Select, Skeleton } from 'antd'
import { PrinterOutlined, SaveOutlined } from '@ant-design/icons'
import type { Dayjs } from 'dayjs'
import { cadastroBaseApi } from '@shared/api/httpClients'
import { imprimirHtml } from '@shared/etiquetas/impressao'
import { htmlRotulo, NUTRIENTES, type Rotulagem } from '@shared/etiquetas/rotulo'

const ALERGENICOS = [
  'trigo', 'centeio', 'cevada', 'aveia', 'crustáceos', 'ovos', 'peixes', 'amendoim', 'soja', 'leite', 'amêndoa', 'avelã',
  'castanha-de-caju', 'castanha-do-pará', 'macadâmia', 'nozes', 'pecã', 'pistache', 'pinoli', 'castanhas', 'látex natural',
].map((value) => ({ value, label: value }))

type FormRotulagem = Omit<Rotulagem, 'alergenicos' | 'podeConter'> & { alergenicos?: string[]; podeConter?: string[] }

interface Impressao {
  lote?: string
  validade?: Dayjs
  quantidade: number
  larguraMm: number
  alturaMm: number
}

const separar = (texto?: string | null) => (texto ? texto.split(', ') : [])

export default function RotulagemTab({
  produtoId,
  nome,
  codigo,
  somenteLeitura,
}: {
  produtoId?: number
  nome?: string
  codigo?: string
  somenteLeitura: boolean
}) {
  const { message } = App.useApp()
  const queryClient = useQueryClient()
  const [form] = Form.useForm<FormRotulagem>()
  const [impressao, setImpressao] = useState<Impressao>({ quantidade: 1, larguraMm: 80, alturaMm: 120 })
  const url = `/api/v1/produtos/${produtoId}/rotulagem`
  const chave = ['produtos', produtoId, 'rotulagem']
  const { data, isLoading, isError } = useQuery({
    queryKey: chave,
    enabled: produtoId !== undefined,
    queryFn: async () => (await cadastroBaseApi.get<Rotulagem | ''>(url)).data || null,
  })
  const salvar = useMutation({
    mutationFn: async (request: Rotulagem) => (await cadastroBaseApi.put<Rotulagem>(url, request)).data,
    onSuccess: (salvo) => {
      queryClient.setQueryData(chave, salvo)
      message.success('Rotulagem salva.')
    },
    onError: (e) => message.error(e instanceof Error ? e.message : 'Falha ao salvar rotulagem.'),
  })

  useEffect(() => {
    if (data) form.setFieldsValue({ ...data, alergenicos: separar(data.alergenicos), podeConter: separar(data.podeConter) })
  }, [data, form])

  if (produtoId === undefined) return <Alert type="info" showIcon title="Salve o produto antes de cadastrar a rotulagem." />
  if (isLoading) return <Skeleton active />
  if (isError) return <Alert type="error" showIcon title="Não foi possível carregar a rotulagem." />

  async function handleSalvar() {
    const v = await form.validateFields()
    salvar.mutate({ ...v, alergenicos: v.alergenicos?.join(', '), podeConter: v.podeConter?.join(', ') })
  }

  const imprimir = () =>
    data && imprimirHtml(htmlRotulo(data, { ...impressao, nome: nome ?? '', codigo, validade: impressao.validade?.format('YYYY-MM-DD') }))
  const ajustar = (parte: Partial<Impressao>) => setImpressao((i) => ({ ...i, ...parte }))
  const campo = (name: keyof FormRotulagem, label: string, filho: ReactNode, md = 6, obrigatorio = false) => (
    <Col xs={24} md={md}>
      <Form.Item name={name} label={label} rules={obrigatorio ? [{ required: true, message: 'Obrigatório' }] : undefined}>
        {filho}
      </Form.Item>
    </Col>
  )
  const numerico = <InputNumber min={0} decimalSeparator="," style={{ width: '100%' }} />

  return (
    <>
      <Form
        form={form}
        component={false}
        layout="vertical"
        disabled={somenteLeitura}
        initialValues={{ unidadeBase: 'G', altoAcucar: false, altoGorduraSaturada: false, altoSodio: false }}
      >
        <Row gutter={12}>
          {campo('unidadeBase', 'Base', <Select options={[{ value: 'G', label: 'Sólido (100 g)' }, { value: 'ML', label: 'Líquido (100 ml)' }]} />)}
          {campo('porcao', 'Porção (g/ml)', numerico, 6, true)}
          {campo('medidaCaseira', 'Medida caseira', <Input maxLength={60} />)}
          {campo('porcoesEmbalagem', 'Porções por embalagem', <Input maxLength={30} />)}
        </Row>
        <Divider plain>Nutrientes por 100 g/ml</Divider>
        <Row gutter={12}>
          {NUTRIENTES.map((n) => (
            <Col key={n.campo} xs={12} md={6}>
              <Form.Item name={n.campo} label={n.rotulo}>
                {numerico}
              </Form.Item>
            </Col>
          ))}
        </Row>
        <Divider plain>Ingredientes e alergênicos</Divider>
        <Row gutter={12}>
          {campo('ingredientes', 'Lista de ingredientes', <Input.TextArea rows={3} maxLength={2000} />, 24)}
          {campo('alergenicos', 'Contém', <Select mode="tags" options={ALERGENICOS} />, 12)}
          {campo('podeConter', 'Pode conter', <Select mode="tags" options={ALERGENICOS} />, 12)}
          {campo('contemGluten', 'Glúten', <Select allowClear options={[{ value: true, label: 'Contém glúten' }, { value: false, label: 'Não contém glúten' }]} />)}
          {campo('conservacao', 'Conservação', <Input maxLength={300} />, 18)}
        </Row>
        <Form.Item name="contemLactose" valuePropName="checked">
          <Checkbox>Contém lactose</Checkbox>
        </Form.Item>
        <Divider plain>Rotulagem frontal (“alto em”)</Divider>
        <Alert type="warning" showIcon title="Marque conforme os critérios da IN 75/2020, confirmados pelo responsável técnico. O sistema não decide automaticamente." />
        <Flex gap={16} wrap="wrap" style={{ marginTop: 8 }}>
          <Form.Item name="altoAcucar" valuePropName="checked">
            <Checkbox>Açúcar adicionado</Checkbox>
          </Form.Item>
          <Form.Item name="altoGorduraSaturada" valuePropName="checked">
            <Checkbox>Gordura saturada</Checkbox>
          </Form.Item>
          <Form.Item name="altoSodio" valuePropName="checked">
            <Checkbox>Sódio</Checkbox>
          </Form.Item>
        </Flex>
        <Button type="primary" icon={<SaveOutlined />} loading={salvar.isPending} onClick={handleSalvar}>
          Salvar rotulagem
        </Button>
      </Form>

      {/* imprimir é permitido mesmo sem permissão de edição (o Form do produto desabilita os filhos) */}
      <ConfigProvider componentDisabled={false}>
        <Divider plain>Imprimir etiqueta (dados salvos)</Divider>
        <Flex gap={8} wrap="wrap" align="center">
          <Input style={{ width: 140 }} placeholder="Lote" onChange={(e) => ajustar({ lote: e.target.value })} />
          <DatePicker format="DD/MM/YYYY" placeholder="Validade" onChange={(v) => ajustar({ validade: v ?? undefined })} />
          <Space.Compact>
            <Space.Addon>Qtd</Space.Addon>
            <InputNumber min={1} max={999} precision={0} value={impressao.quantidade} onChange={(v) => ajustar({ quantidade: v ?? 1 })} />
          </Space.Compact>
          <Space.Compact>
            <Space.Addon>Largura mm</Space.Addon>
            <InputNumber min={40} max={210} value={impressao.larguraMm} onChange={(v) => ajustar({ larguraMm: v ?? 80 })} />
          </Space.Compact>
          <Space.Compact>
            <Space.Addon>Altura mm</Space.Addon>
            <InputNumber min={40} max={297} value={impressao.alturaMm} onChange={(v) => ajustar({ alturaMm: v ?? 120 })} />
          </Space.Compact>
          <Button disabled={!data} icon={<PrinterOutlined />} onClick={imprimir}>
            Imprimir
          </Button>
        </Flex>
      </ConfigProvider>
    </>
  )
}
