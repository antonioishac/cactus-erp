import { useEffect, useState } from 'react'
import { App, Checkbox, Col, Flex, Form, Image, Input, InputNumber, Modal, Row, Select, Upload } from 'antd'
import { InboxOutlined } from '@ant-design/icons'
import { enviarImagemProduto } from '../api'
import type { ProdutoImagemDTO } from '../types'

interface ImagemModalProps {
  open: boolean
  valorInicial?: ProdutoImagemDTO
  onCancel: () => void
  onSalvar: (imagem: ProdutoImagemDTO) => void
}

const VALORES_PADRAO: ProdutoImagemDTO = { url: '', principal: false, situacao: 'ATIVO' }

/** Foto por upload (JPEG/PNG/WebP até 5 MB) ou por URL já hospedada. O upload só preenche a URL: quem grava é o Salvar do produto. */
export default function ImagemModal({ open, valorInicial, onCancel, onSalvar }: ImagemModalProps) {
  const [form] = Form.useForm<ProdutoImagemDTO>()
  const { message } = App.useApp()
  const [enviando, setEnviando] = useState(false)
  const url = Form.useWatch('url', form)

  useEffect(() => {
    if (open) {
      form.setFieldsValue(valorInicial ?? VALORES_PADRAO)
    }
  }, [open, valorInicial, form])

  const handleOk = () => {
    form.validateFields().then((valores) => {
      onSalvar(valores)
      form.resetFields()
    })
  }

  return (
    <Modal
      title={valorInicial ? 'Editar imagem' : 'Adicionar imagem'}
      open={open}
      onCancel={onCancel}
      onOk={handleOk}
      okText="Salvar"
      cancelText="Cancelar"
      destroyOnHidden
    >
      <Form form={form} layout="vertical" initialValues={VALORES_PADRAO}>
        <Upload.Dragger
          accept="image/jpeg,image/png,image/webp"
          showUploadList={false}
          disabled={enviando}
          style={{ marginBottom: 16 }}
          beforeUpload={(arquivo) => {
            if (arquivo.size > 5 * 1024 * 1024) {
              message.error('A imagem tem mais de 5 MB.')
              return Upload.LIST_IGNORE
            }
            setEnviando(true)
            enviarImagemProduto(arquivo)
              .then((enviada) => {
                form.setFieldValue('url', enviada)
                message.success('Imagem enviada.')
              })
              .catch(() => message.error('Não foi possível enviar a imagem. Use JPEG, PNG ou WebP de até 5 MB.'))
              .finally(() => setEnviando(false))
            return false
          }}
        >
          <p className="ant-upload-drag-icon">
            <InboxOutlined />
          </p>
          <p className="ant-upload-text">{enviando ? 'Enviando…' : 'Clique ou arraste a foto aqui'}</p>
          <p className="ant-upload-hint">JPEG, PNG ou WebP, até 5 MB</p>
        </Upload.Dragger>
        {url && (
          <Flex justify="center" style={{ marginBottom: 16 }}>
            <Image src={url} height={96} style={{ objectFit: 'contain', borderRadius: 8 }} />
          </Flex>
        )}
        <Form.Item name="url" label="URL da imagem (preenchida pelo envio, ou cole uma URL)" rules={[{ required: true, message: 'Informe a URL' }, { max: 500 }]}>
          <Input placeholder="https://..." />
        </Form.Item>
        <Row gutter={12}>
          <Col span={8}>
            <Form.Item name="ordem" label="Ordem de exibição">
              <InputNumber style={{ width: '100%' }} min={0} />
            </Form.Item>
          </Col>
          <Col span={8}>
            <Form.Item name="principal" valuePropName="checked" label=" " colon={false}>
              <Checkbox>Imagem principal</Checkbox>
            </Form.Item>
          </Col>
          <Col span={8}>
            <Form.Item name="situacao" label="Situação">
              <Select options={[{ value: 'ATIVO', label: 'Ativo' }, { value: 'INATIVO', label: 'Inativo' }]} />
            </Form.Item>
          </Col>
        </Row>
      </Form>
    </Modal>
  )
}
