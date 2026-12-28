import { Alert } from 'antd'

interface Props {
  pendente?: number
  alcada?: number
  podeAprovar: boolean
  aprovadoPor?: string
  aprovado?: number
}

const percentual = (v?: number) => `${(v ?? 0).toLocaleString('pt-BR')}%`

export default function AlertaAlcada({ pendente, alcada, podeAprovar, aprovadoPor, aprovado }: Props) {
  if (pendente !== undefined) {
    return (
      <Alert
        type="warning"
        showIcon
        style={{ marginTop: 16 }}
        title={`Desconto de ${percentual(pendente)} acima da alçada do vendedor (${percentual(alcada)}).`}
        description={podeAprovar ? 'Ao prosseguir, você aprova este desconto.' : 'Peça a quem tem permissão de aprovar descontos para prosseguir.'}
      />
    )
  }
  if (!aprovadoPor) return null
  return <Alert type="info" showIcon style={{ marginTop: 16 }} title={`Desconto de até ${percentual(aprovado)} aprovado por ${aprovadoPor}.`} />
}
