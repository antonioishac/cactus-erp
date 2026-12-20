import { useEffect, useState } from 'react'
import { App, Button, Card, Col, ColorPicker, Empty, Flex, Form, Input, Row, Typography } from 'antd'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import SeletorLoja from '../SeletorLoja'
import LogoLoja from '../LogoLoja'
import { useTodasLojas } from '../queries'
import { salvarPersonalizacao, usePersonalizacao, type PersonalizacaoDados } from './painelApi'

const { Title, Text } = Typography

const PADRAO = { corPrimaria: '#1A8754', corSecundaria: '#0E3B2B', corDestaque: '#F59E0B' }

function CampoCor({ name, label }: { name: 'corPrimaria' | 'corSecundaria' | 'corDestaque'; label: string }) {
  return (
    <Form.Item
      name={name}
      label={label}
      getValueFromEvent={(c: { toHexString: () => string }) => c.toHexString().slice(0, 7)}
      rules={[{ pattern: /^#[0-9a-fA-F]{6}$/, message: 'Escolha uma cor' }]}
    >
      <ColorPicker showText disabledAlpha format="hex" />
    </Form.Item>
  )
}

export default function MarcaLojaPage() {
  const { message } = App.useApp()
  const queryClient = useQueryClient()
  const { authorities } = useAuth()
  const podeGerenciar = hasAuthority(authorities, 'LOJA_GERENCIAR')
  const [escolhida, setEscolhida] = useState<number | undefined>(undefined)
  const { data: lojas } = useTodasLojas()
  const lojaId = escolhida ?? (lojas?.length === 1 ? lojas[0]?.id : undefined)
  const { data, isLoading } = usePersonalizacao(lojaId)
  const [form] = Form.useForm<PersonalizacaoDados>()
  const previa = Form.useWatch([], form) as PersonalizacaoDados | undefined

  useEffect(() => {
    if (data) form.setFieldsValue({ ...PADRAO, ...Object.fromEntries(Object.entries(data).filter(([, v]) => v != null)) })
  }, [data, form, lojaId])

  const salvar = useMutation({
    mutationFn: (v: PersonalizacaoDados) => salvarPersonalizacao(lojaId!, v),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['personalizacao', lojaId] }),
  })

  async function enviar() {
    const v = await form.validateFields()
    try {
      await salvar.mutateAsync(v)
      message.success('Marca atualizada. A vitrine já mostra as mudanças.')
    } catch (e) {
      message.error(e instanceof Error ? e.message : 'Falha ao salvar.')
    }
  }

  const primaria = previa?.corPrimaria ?? PADRAO.corPrimaria
  const secundaria = previa?.corSecundaria ?? PADRAO.corSecundaria
  const destaque = previa?.corDestaque ?? PADRAO.corDestaque

  return (
    <Flex vertical gap={16}>
      <Flex justify="space-between" align="center" wrap gap={12}>
        <div>
          <Title level={3} style={{ margin: 0 }}>Marca e textos da loja</Title>
          <Text type="secondary">Cores, logo, slogan e contatos que aparecem na vitrine.</Text>
        </div>
        <SeletorLoja value={lojaId} onChange={setEscolhida} />
      </Flex>

      {lojaId === undefined ? (
        <Card><Empty description="Selecione uma loja" /></Card>
      ) : (
        <Row gutter={[16, 16]}>
          <Col xs={24} xl={14}>
            <Card loading={isLoading}>
              <Form form={form} name="marcaForm" layout="vertical" disabled={!podeGerenciar} initialValues={PADRAO}>
                <Form.Item label="Logo">
                  <LogoLoja lojaId={lojaId} />
                </Form.Item>
                <Flex gap={24} wrap>
                  <CampoCor name="corPrimaria" label="Cor principal (botões, links)" />
                  <CampoCor name="corSecundaria" label="Cor secundária (topo, rodapé)" />
                  <CampoCor name="corDestaque" label="Cor de destaque (ofertas)" />
                </Flex>
                <Form.Item name="slogan" label="Slogan" rules={[{ max: 120 }]}>
                  <Input placeholder="Ex.: Moda com atitude, do seu jeito" />
                </Form.Item>
                <Form.Item name="textoAnuncio" label="Barra de aviso no topo" rules={[{ max: 160 }]}>
                  <Input placeholder="Ex.: Frete grátis acima de R$ 199" />
                </Form.Item>
                <Form.Item name="sobre" label="Sobre a loja" rules={[{ max: 1000 }]}>
                  <Input.TextArea rows={3} showCount maxLength={1000} />
                </Form.Item>
                <Flex gap={12} wrap>
                  <Form.Item name="whatsapp" label="WhatsApp" rules={[{ max: 20 }]} style={{ flex: 1, minWidth: 160 }}>
                    <Input placeholder="11999990000" />
                  </Form.Item>
                  <Form.Item name="instagram" label="Instagram" rules={[{ max: 100 }]} style={{ flex: 1, minWidth: 160 }}>
                    <Input placeholder="@minhaloja" />
                  </Form.Item>
                  <Form.Item name="facebook" label="Facebook" rules={[{ max: 100 }]} style={{ flex: 1, minWidth: 160 }}>
                    <Input />
                  </Form.Item>
                </Flex>
                <Form.Item name="textoRodape" label="Texto do rodapé" rules={[{ max: 300 }]}>
                  <Input.TextArea rows={2} />
                </Form.Item>
                <Button type="primary" onClick={enviar} loading={salvar.isPending} disabled={!podeGerenciar}>
                  Salvar marca
                </Button>
              </Form>
            </Card>
          </Col>
          <Col xs={24} xl={10}>
            <Card title="Prévia">
              <div style={{ border: '1px solid #e5e8e2', borderRadius: 10, overflow: 'hidden' }}>
                {previa?.textoAnuncio && (
                  <div style={{ background: secundaria, color: '#fff', textAlign: 'center', padding: '6px 8px', fontSize: 12 }}>{previa.textoAnuncio}</div>
                )}
                <div style={{ padding: 16, background: '#fff' }}>
                  <Text strong style={{ color: primaria, fontSize: 18 }}>{lojas?.find((l) => l.id === lojaId)?.nome}</Text>
                  {previa?.slogan && <div><Text type="secondary">{previa.slogan}</Text></div>}
                  <Flex gap={8} style={{ marginTop: 12 }}>
                    <span style={{ background: primaria, color: '#fff', padding: '6px 14px', borderRadius: 6, fontSize: 13 }}>Comprar</span>
                    <span style={{ background: destaque, color: '#1a1a1a', padding: '6px 14px', borderRadius: 6, fontSize: 13 }}>Oferta</span>
                  </Flex>
                </div>
                <div style={{ background: secundaria, color: '#e9efe6', padding: 12, fontSize: 12 }}>{previa?.textoRodape || 'Rodapé da loja'}</div>
              </div>
            </Card>
          </Col>
        </Row>
      )}
    </Flex>
  )
}
