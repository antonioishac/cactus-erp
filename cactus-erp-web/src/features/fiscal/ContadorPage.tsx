import { useState } from 'react'
import { App, Button, Card, Checkbox, Flex, Input, InputNumber, Typography } from 'antd'
import { baixarPacoteContador } from './api'

const { Title, Text } = Typography

/** ZIP mensal para a contabilidade: XML, DANFE (opcional) e índice CSV das notas do período. */
export default function ContadorPage() {
  const { message } = App.useApp()
  const [empresaId, setEmpresaId] = useState<number | undefined>(undefined)
  const [dataInicio, setDataInicio] = useState('')
  const [dataFim, setDataFim] = useState('')
  const [danfe, setDanfe] = useState(false)
  const [baixando, setBaixando] = useState(false)

  async function baixar() {
    if (!empresaId) return
    setBaixando(true)
    try {
      await baixarPacoteContador(empresaId, dataInicio, dataFim, danfe)
    } catch {
      message.error('Não foi possível gerar o pacote. Confira o período (até um ano; com DANFE, até 500 notas).')
    } finally {
      setBaixando(false)
    }
  }

  return (
    <Flex vertical gap={16}>
      <Title level={3} style={{ margin: 0 }}>
        Contador
      </Title>

      <Card title="Pacote de documentos fiscais">
        <Flex gap={12} align="center" wrap="wrap">
          <InputNumber placeholder="Empresa (id)" min={1} value={empresaId} onChange={(v) => setEmpresaId(v ?? undefined)} />
          <Input type="date" value={dataInicio} onChange={(e) => setDataInicio(e.target.value)} style={{ width: 160 }} />
          <span>até</span>
          <Input type="date" value={dataFim} onChange={(e) => setDataFim(e.target.value)} style={{ width: 160 }} />
          <Checkbox checked={danfe} onChange={(e) => setDanfe(e.target.checked)}>
            Incluir DANFE em PDF
          </Checkbox>
          <Button type="primary" loading={baixando} disabled={!empresaId || !dataInicio || !dataFim} onClick={baixar}>
            Baixar ZIP
          </Button>
        </Flex>
        <Text type="secondary">
          XML das NF-e (autorização e cancelamento), inutilizações e índice CSV das NF-e e NFC-e. Os XML das NFC-e do PDV ficam no caixa.
        </Text>
      </Card>
    </Flex>
  )
}
