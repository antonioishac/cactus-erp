import { useEffect } from 'react'
import { App, Button, Card, Checkbox, Form, Input, InputNumber, Select, Space } from 'antd'
import { MinusCircleOutlined, PlusOutlined } from '@ant-design/icons'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { lojaApi } from '@shared/api/httpClients'

interface Grupo {
  id?: number
  nome: string
  minEscolhas: number
  maxEscolhas: number
  regraPreco: 'SOMA' | 'MAIOR'
  opcoes: { id?: number; nome: string; preco: number; ativa: boolean }[]
}

const obrigatorio = [{ required: true, message: 'Obrigatório' }]

export default function OpcoesProduto({ produtoId, podeGerenciar }: { produtoId: number; podeGerenciar: boolean }) {
  const { message } = App.useApp()
  const queryClient = useQueryClient()
  const url = `/api/v1/produtos-loja/${produtoId}/opcoes`
  const chave = ['loja-opcoes', produtoId]
  const { data, isLoading } = useQuery({ queryKey: chave, queryFn: async () => (await lojaApi.get<Grupo[]>(url)).data })
  const [form] = Form.useForm<{ grupos: Grupo[] }>()
  useEffect(() => {
    if (data) form.setFieldsValue({ grupos: data })
  }, [data, form])
  const salvar = useMutation({
    mutationFn: async (grupos: Grupo[]) => (await lojaApi.put<Grupo[]>(url, grupos)).data,
    onSuccess: (grupos) => queryClient.setQueryData(chave, grupos),
  })

  async function enviar() {
    await form.validateFields()
    try {
      // getFieldsValue(true) preserva os ids, que não têm campo na tela
      await salvar.mutateAsync(form.getFieldsValue(true).grupos ?? [])
      message.success('Opções salvas.')
    } catch (e) {
      message.error(e instanceof Error ? e.message : 'Falha ao salvar.')
    }
  }

  return (
    <Card
      title="Complementos / opções"
      loading={isLoading}
      extra={
        <Button type="primary" onClick={enviar} loading={salvar.isPending} disabled={!podeGerenciar}>
          Salvar opções
        </Button>
      }
    >
      <Form form={form} name="opcoesProdutoForm" disabled={!podeGerenciar}>
        <Form.List name="grupos">
          {(grupos, { add, remove }) => (
            <>
              {grupos.map((g) => (
                <Card
                  key={g.key}
                  size="small"
                  style={{ marginBottom: 12 }}
                  extra={
                    <Button type="link" danger onClick={() => remove(g.name)}>
                      Remover grupo
                    </Button>
                  }
                  title={
                    <Space wrap>
                      <Form.Item name={[g.name, 'nome']} rules={obrigatorio} noStyle>
                        <Input placeholder="Grupo (ex.: Borda)" maxLength={80} />
                      </Form.Item>
                      <Space.Compact>
                        <Space.Addon>Mín.</Space.Addon>
                        <Form.Item name={[g.name, 'minEscolhas']} rules={obrigatorio} noStyle>
                          <InputNumber min={0} precision={0} style={{ width: 120 }} />
                        </Form.Item>
                      </Space.Compact>
                      <Space.Compact>
                        <Space.Addon>Máx.</Space.Addon>
                        <Form.Item name={[g.name, 'maxEscolhas']} rules={obrigatorio} noStyle>
                          <InputNumber min={1} precision={0} style={{ width: 120 }} />
                        </Form.Item>
                      </Space.Compact>
                      <Form.Item name={[g.name, 'regraPreco']} noStyle>
                        <Select
                          style={{ width: 210 }}
                          options={[
                            { value: 'SOMA', label: 'Somar os preços' },
                            { value: 'MAIOR', label: 'Cobrar só o mais caro' },
                          ]}
                        />
                      </Form.Item>
                    </Space>
                  }
                >
                  <Form.List name={[g.name, 'opcoes']}>
                    {(opcoes, ops) => (
                      <>
                        {opcoes.map((o) => (
                          <Space key={o.key} style={{ display: 'flex', marginBottom: 8 }} align="center">
                            <Form.Item name={[o.name, 'nome']} rules={obrigatorio} noStyle>
                              <Input placeholder="Opção" maxLength={80} />
                            </Form.Item>
                            <Space.Compact>
                              <Space.Addon>+ R$</Space.Addon>
                              <Form.Item name={[o.name, 'preco']} rules={obrigatorio} noStyle>
                                <InputNumber min={0} precision={2} />
                              </Form.Item>
                            </Space.Compact>
                            <Form.Item name={[o.name, 'ativa']} valuePropName="checked" noStyle>
                              <Checkbox>Disponível</Checkbox>
                            </Form.Item>
                            <MinusCircleOutlined onClick={() => podeGerenciar && ops.remove(o.name)} />
                          </Space>
                        ))}
                        <Button type="dashed" icon={<PlusOutlined />} onClick={() => ops.add({ preco: 0, ativa: true })}>
                          Opção
                        </Button>
                      </>
                    )}
                  </Form.List>
                </Card>
              ))}
              <Button
                type="dashed"
                block
                icon={<PlusOutlined />}
                onClick={() => add({ minEscolhas: 0, maxEscolhas: 1, regraPreco: 'SOMA', opcoes: [{ preco: 0, ativa: true }] })}
              >
                Novo grupo de opções
              </Button>
            </>
          )}
        </Form.List>
      </Form>
    </Card>
  )
}
