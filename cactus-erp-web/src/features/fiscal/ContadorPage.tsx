import { useState } from 'react'
import { App, Button, Card, Checkbox, Flex, Input, InputNumber, Table, Typography } from 'antd'
import { useAuth } from '@features/auth/useAuth'
import CertificadoCard from './CertificadoCard'
import { baixarPacoteContador, baixarResumoCfop, conferirNumeracao, type NumeracaoSerie } from './api'

const { Title, Text } = Typography

/** ZIP mensal para a contabilidade: XML, DANFE (opcional) e índice CSV das notas do período. */
export default function ContadorPage() {
  const { message } = App.useApp()
  const { empresaAtivaId } = useAuth()
  const [empresaDigitada, setEmpresaId] = useState<number | undefined>(undefined)
  const empresaId = empresaDigitada ?? empresaAtivaId ?? undefined
  const [dataInicio, setDataInicio] = useState('')
  const [dataFim, setDataFim] = useState('')
  const [danfe, setDanfe] = useState(false)
  const [baixando, setBaixando] = useState(false)

  const [series, setSeries] = useState<NumeracaoSerie[]>()
  const [conferindo, setConferindo] = useState(false)

  async function conferir() {
    if (!empresaId) return
    setConferindo(true)
    try {
      setSeries(await conferirNumeracao(empresaId))
    } catch {
      message.error('Não foi possível conferir a numeração.')
    } finally {
      setConferindo(false)
    }
  }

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

      <CertificadoCard empresaId={empresaId} />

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
          {(['pdf', 'xlsx'] as const).map((formato) => (
            <Button
              key={formato}
              disabled={!empresaId || !dataInicio || !dataFim}
              onClick={() =>
                baixarResumoCfop(empresaId!, dataInicio, dataFim, formato).catch(() =>
                  message.error('Não foi possível gerar o resumo. Confira o período (até um ano).'),
                )
              }
            >
              Resumo CFOP/CST ({formato.toUpperCase()})
            </Button>
          ))}
        </Flex>
        <Text type="secondary">
          XML das NF-e (autorização e cancelamento), inutilizações e índice CSV das NF-e e NFC-e. Os XML das NFC-e do PDV ficam no caixa.
        </Text>
      </Card>

      <Card
        title="Numeração de NF-e e NFC-e"
        extra={
          <Button loading={conferindo} disabled={!empresaId} onClick={conferir}>
            Conferir
          </Button>
        }
      >
        <Table<NumeracaoSerie>
          rowKey={(s) => `${s.modelo}-${s.serie}`}
          dataSource={series}
          pagination={false}
          scroll={{ x: true }}
          locale={{ emptyText: series ? 'Nenhuma nota numerada' : 'Informe a empresa e clique em Conferir' }}
          columns={[
            { title: 'Modelo', dataIndex: 'modelo', render: (v: string) => (v === '65' ? 'NFC-e' : 'NF-e') },
            { title: 'Série', dataIndex: 'serie' },
            { title: 'Usados', render: (_, s) => `${s.primeiro} a ${s.ultimo}` },
            {
              title: 'Pulados (inutilizar)',
              render: (_, s) =>
                s.buracos.map((b) => (b.inicial === b.ultimo ? `${b.inicial}` : `${b.inicial}–${b.ultimo}`)).join(', ') || '—',
            },
            {
              title: 'Parados',
              render: (_, s) => s.pendentes.map((n) => `${n.numero} (${n.situacao.toLowerCase()})`).join(', ') || '—',
            },
          ]}
        />
      </Card>
    </Flex>
  )
}
