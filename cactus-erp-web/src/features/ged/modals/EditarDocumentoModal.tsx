import { useQuery, useQueryClient } from '@tanstack/react-query'
import { App, DatePicker, Form, Input, Modal, Select, Switch } from 'antd'
import dayjs from 'dayjs'
import { atualizarDocumento, listarTodasPastas, listarTodosTiposDocumento } from '../api'
import type { DocumentoRequest, DocumentoResponse } from '../types'

type Valores = Omit<DocumentoRequest, 'dataFimVigencia'> & { dataFimVigencia?: dayjs.Dayjs | null }

export default function EditarDocumentoModal({ documento, onClose }: { documento: DocumentoResponse; onClose: () => void }) {
  const { message } = App.useApp()
  const queryClient = useQueryClient()
  const [form] = Form.useForm<Valores>()
  const tipos = useQuery({ queryKey: ['tipos-documento-todos'], queryFn: listarTodosTiposDocumento })
  const pastas = useQuery({ queryKey: ['pastas-todas'], queryFn: listarTodasPastas })

  async function salvar() {
    const v = await form.validateFields()
    try {
      await atualizarDocumento(documento.id, { ...v, dataFimVigencia: v.dataFimVigencia?.format('YYYY-MM-DD') })
      await queryClient.invalidateQueries()
      message.success('Documento atualizado.')
      onClose()
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao atualizar documento.')
    }
  }

  return (
    <Modal open title="Editar documento" okText="Salvar" onOk={salvar} onCancel={onClose}>
      <Form
        form={form}
        layout="vertical"
        initialValues={{
          ...documento,
          dataFimVigencia: documento.dataFimVigencia ? dayjs(documento.dataFimVigencia) : null,
        }}
      >
        <Form.Item name="nome" label="Nome" rules={[{ required: true, max: 150 }]}>
          <Input />
        </Form.Item>
        <Form.Item name="tipoDocumentoId" label="Tipo de documento" rules={[{ required: true }]}>
          <Select options={tipos.data?.map((t) => ({ value: t.id, label: t.nome }))} />
        </Form.Item>
        <Form.Item name="pastaId" label="Pasta">
          <Select allowClear options={pastas.data?.map((p) => ({ value: p.id, label: p.nome }))} />
        </Form.Item>
        <Form.Item name="descricao" label="Descrição" rules={[{ max: 250 }]}>
          <Input />
        </Form.Item>
        <Form.Item name="palavrasChave" label="Palavras-chave" rules={[{ max: 250 }]}>
          <Input />
        </Form.Item>
        <Form.Item name="dataFimVigencia" label="Fim de vigência">
          <DatePicker format="DD/MM/YYYY" style={{ width: '100%' }} />
        </Form.Item>
        <Form.Item name="assinado" label="Assinado" valuePropName="checked">
          <Switch />
        </Form.Item>
      </Form>
    </Modal>
  )
}
