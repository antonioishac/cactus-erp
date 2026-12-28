import { useEffect, useState } from 'react'
import { Alert, Card } from 'antd'
import dayjs from 'dayjs'
import { consultarCertificado, type ValidadeCertificado } from './api'

const AVISOS: Record<ValidadeCertificado['situacao'], { type: 'success' | 'warning' | 'error' | 'info'; texto: string }> = {
  VALIDO: { type: 'success', texto: 'Certificado válido' },
  VENCE_EM_BREVE: { type: 'warning', texto: 'Certificado perto de vencer: providencie a renovação' },
  VENCIDO: { type: 'error', texto: 'Certificado vencido' },
  A3_NAO_VERIFICADO: { type: 'info', texto: 'Certificado A3: a validade não é consultada (exigiria o token e o PIN)' },
  NAO_CONFIGURADO: { type: 'info', texto: 'Empresa sem certificado configurado' },
  ILEGIVEL: { type: 'error', texto: 'Não foi possível abrir o certificado: avise o suporte' },
}

export default function CertificadoCard({ empresaId }: { empresaId?: number }) {
  const [dados, setDados] = useState<{ empresaId: number; validade: ValidadeCertificado }>()

  useEffect(() => {
    if (!empresaId) return
    // Espera a digitação do id terminar.
    const timer = setTimeout(() => {
      consultarCertificado(empresaId).then(
        (validade) => setDados({ empresaId, validade }),
        () => setDados(undefined),
      )
    }, 500)
    return () => clearTimeout(timer)
  }, [empresaId])

  const validade = dados && dados.empresaId === empresaId ? dados.validade : undefined
  if (!validade) return null
  const aviso = AVISOS[validade.situacao]
  const detalhe = validade.validoAte
    ? ` — validade ${dayjs(validade.validoAte).format('DD/MM/YYYY')} (${validade.diasRestantes} dias)`
    : ''
  return (
    <Card title="Certificado digital">
      <Alert showIcon type={aviso.type} message={aviso.texto + detalhe} />
    </Card>
  )
}
