import { useNavigate, useParams } from 'react-router-dom'
import {
  App,
  Button,
  Card,
  Col,
  Flex,
  Form,
  Input,
  InputNumber,
  Row,
  Select,
  Spin,
  Typography,
} from 'antd'
import { DeleteOutlined, PlusOutlined } from '@ant-design/icons'
import { useAuth } from '@features/auth/useAuth'
import type { AppError } from '@shared/api/problemDetail'
import * as api from './api'
import ProdutoSelect from './ProdutoSelect'
import { useAcao, useCentros, useFicha } from './queries'
import { TIPO_FICHA_LABEL, type FichaRequest, type TipoFicha } from './types'
import RegistroIndisponivel from '@shared/ui/RegistroIndisponivel'

const { Title, Text } = Typography

type Valores = Omit<FichaRequest, 'empresaId'>

export default function FichaFormPage() {
  const id = Number(useParams().id) || undefined
  const navigate = useNavigate()
  const { message } = App.useApp()
  const { empresaAtivaId } = useAuth()
  const { data: ficha, isLoading, error: erroRegistro } = useFicha(id)
  const { data: centros } = useCentros(ficha?.empresaId ?? empresaAtivaId)
  const salvar = useAcao((request: FichaRequest) => api.salvarFicha(id, request))

  if (erroRegistro && !ficha) return <RegistroIndisponivel erro={erroRegistro} voltarPara="/producao/fichas" />

  if (id && (isLoading || !ficha)) return <Spin />

  async function enviar(valores: Valores) {
    const empresaId = ficha?.empresaId ?? empresaAtivaId
    if (!empresaId) return
    try {
      const salva = await salvar.mutateAsync({
        ...valores,
        empresaId,
        vigenciaInicio: valores.vigenciaInicio || null,
        vigenciaFim: valores.vigenciaFim || null,
      })
      message.success('Ficha técnica salva.')
      navigate(`/producao/fichas/${salva.id}`)
    } catch (erro) {
      message.error((erro as AppError).message)
    }
  }

  return (
    <Flex vertical gap={16}>
      <Title level={3} style={{ margin: 0 }}>
        {id ? 'Editar ficha técnica' : 'Nova ficha técnica'}
      </Title>
      <Form<Valores>
        name="fichaForm"
        layout="vertical"
        onFinish={enviar}
        initialValues={
          ficha
            ? { ...ficha, itens: ficha.itens ?? [], operacoes: ficha.operacoes ?? [] }
            : { tipo: 'PRODUCAO', situacao: 'ATIVO', rendimento: 1, itens: [{}] }
        }
      >
        <Card>
          <Row gutter={12}>
            <Col xs={24} md={12}>
              <Form.Item
                name="produtoId"
                label="Produto fabricado"
                rules={[{ required: true, message: 'Selecione o produto' }]}
              >
                <ProdutoSelect disabled={!!id} />
              </Form.Item>
            </Col>
            <Col xs={24} md={12}>
              <Form.Item
                name="descricao"
                label="Descrição"
                rules={[{ required: true, message: 'Informe a descrição' }]}
              >
                <Input maxLength={150} />
              </Form.Item>
            </Col>
            <Col xs={12} md={6}>
              <Form.Item name="tipo" label="Tipo">
                <Select
                  options={Object.entries(TIPO_FICHA_LABEL).map(([value, label]) => ({
                    value: value as TipoFicha,
                    label,
                  }))}
                />
              </Form.Item>
            </Col>
            <Col xs={12} md={6}>
              <Form.Item
                name="rendimento"
                label="Rendimento"
                tooltip="Quantidade produzida por receita, na unidade de estoque do produto"
                rules={[{ required: true, message: 'Informe o rendimento' }]}
              >
                <InputNumber style={{ width: '100%' }} min={0.000001} decimalSeparator="," />
              </Form.Item>
            </Col>
            <Col xs={12} md={4}>
              <Form.Item name="vigenciaInicio" label="Vigente desde">
                <Input type="date" />
              </Form.Item>
            </Col>
            <Col xs={12} md={4}>
              <Form.Item name="vigenciaFim" label="Até">
                <Input type="date" />
              </Form.Item>
            </Col>
            <Col xs={12} md={4}>
              <Form.Item name="situacao" label="Situação">
                <Select
                  options={[
                    { value: 'ATIVO', label: 'Ativa' },
                    { value: 'INATIVO', label: 'Inativa' },
                  ]}
                />
              </Form.Item>
            </Col>
            <Col xs={24}>
              <Form.Item name="observacao" label="Modo de preparo / observações">
                <Input.TextArea rows={3} maxLength={1000} />
              </Form.Item>
            </Col>
          </Row>
        </Card>

        <Card title="Insumos" style={{ marginTop: 16 }}>
          <Text type="secondary">
            Quantidade líquida por receita. Unidade em branco usa a de estoque do insumo; para
            caixa, pacote etc. informe o fator (quantas unidades de estoque há em 1).
          </Text>
          <Form.List name="itens">
            {(campos, { add, remove }) => (
              <div style={{ marginTop: 12 }}>
                {campos.map((campo) => (
                  <Row gutter={8} key={campo.key} align="bottom">
                    <Col xs={24} md={11}>
                      <Form.Item
                        name={[campo.name, 'produtoId']}
                        label="Insumo"
                        rules={[{ required: true, message: 'Selecione' }]}
                      >
                        <ProdutoSelect />
                      </Form.Item>
                    </Col>
                    <Col xs={12} md={4}>
                      <Form.Item
                        name={[campo.name, 'quantidade']}
                        label="Quantidade"
                        rules={[{ required: true, message: 'Informe' }]}
                      >
                        <InputNumber
                          style={{ width: '100%' }}
                          min={0.000001}
                          decimalSeparator=","
                        />
                      </Form.Item>
                    </Col>
                    <Col xs={12} md={2}>
                      <Form.Item name={[campo.name, 'unidade']} label="Unidade">
                        <Input maxLength={10} />
                      </Form.Item>
                    </Col>
                    <Col xs={10} md={3}>
                      <Form.Item name={[campo.name, 'fatorConversao']} label="Fator">
                        <InputNumber
                          style={{ width: '100%' }}
                          min={0.000000001}
                          decimalSeparator=","
                        />
                      </Form.Item>
                    </Col>
                    <Col xs={10} md={3}>
                      <Form.Item name={[campo.name, 'perdaPercentual']} label="Perda %">
                        <InputNumber
                          style={{ width: '100%' }}
                          min={0}
                          max={99.9999}
                          decimalSeparator=","
                        />
                      </Form.Item>
                    </Col>
                    <Col xs={4} md={1}>
                      <Form.Item>
                        <Button
                          danger
                          aria-label="Remover insumo"
                          icon={<DeleteOutlined />}
                          onClick={() => remove(campo.name)}
                        />
                      </Form.Item>
                    </Col>
                  </Row>
                ))}
                <Button icon={<PlusOutlined />} onClick={() => add({})}>
                  Adicionar insumo
                </Button>
              </div>
            )}
          </Form.List>
        </Card>

        <Card title="Roteiro de operações" style={{ marginTop: 16 }}>
          <Text type="secondary">
            Tempos em minutos: a preparação conta uma vez por ordem; a execução, por receita.
          </Text>
          <Form.List name="operacoes">
            {(campos, { add, remove }) => (
              <div style={{ marginTop: 12 }}>
                {campos.map((campo) => (
                  <Row gutter={8} key={campo.key} align="bottom">
                    <Col xs={24} md={7}>
                      <Form.Item
                        name={[campo.name, 'centroId']}
                        label="Centro de trabalho"
                        rules={[{ required: true, message: 'Selecione' }]}
                      >
                        <Select
                          options={(centros ?? []).map((c) => ({
                            value: c.id,
                            label: c.nome,
                            disabled: c.situacao === 'INATIVO',
                          }))}
                        />
                      </Form.Item>
                    </Col>
                    <Col xs={24} md={8}>
                      <Form.Item
                        name={[campo.name, 'descricao']}
                        label="Operação"
                        rules={[{ required: true, message: 'Informe' }]}
                      >
                        <Input maxLength={150} />
                      </Form.Item>
                    </Col>
                    <Col xs={11} md={4}>
                      <Form.Item name={[campo.name, 'tempoPreparacaoMin']} label="Preparação (min)">
                        <InputNumber style={{ width: '100%' }} min={0} decimalSeparator="," />
                      </Form.Item>
                    </Col>
                    <Col xs={11} md={4}>
                      <Form.Item
                        name={[campo.name, 'tempoExecucaoMin']}
                        label="Execução (min)"
                        rules={[{ required: true, message: 'Informe' }]}
                      >
                        <InputNumber style={{ width: '100%' }} min={0} decimalSeparator="," />
                      </Form.Item>
                    </Col>
                    <Col xs={4} md={1}>
                      <Form.Item>
                        <Button
                          danger
                          aria-label="Remover operação"
                          icon={<DeleteOutlined />}
                          onClick={() => remove(campo.name)}
                        />
                      </Form.Item>
                    </Col>
                  </Row>
                ))}
                <Button icon={<PlusOutlined />} onClick={() => add({})}>
                  Adicionar operação
                </Button>
              </div>
            )}
          </Form.List>
        </Card>

        <Flex justify="flex-end" gap={12} style={{ marginTop: 16 }}>
          <Button onClick={() => navigate(-1)}>Cancelar</Button>
          <Button type="primary" htmlType="submit" loading={salvar.isPending}>
            Salvar
          </Button>
        </Flex>
      </Form>
    </Flex>
  )
}
