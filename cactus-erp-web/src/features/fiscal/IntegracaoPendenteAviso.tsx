import { Alert, Button, Tooltip } from 'antd'
import { ReloadOutlined } from '@ant-design/icons'

interface Props {
  erro?: string | null
  podeReprocessar: boolean
  carregando?: boolean
  onReprocessar: () => void
}

/** Falha de estoque/financeiro depois do retorno da SEFAZ; o reprocessamento é idempotente. */
export default function IntegracaoPendenteAviso({ erro, podeReprocessar, carregando, onReprocessar }: Props) {
  if (!erro) return null
  return (
    <Alert
      data-testid="integracao-pendente"
      style={{ marginTop: 16 }}
      type="warning"
      showIcon
      title="Estoque/financeiro pendentes"
      description={
        <>
          <div>{erro}</div>
          <div>Título já baixado ou renegociado exige acerto manual no financeiro.</div>
        </>
      }
      action={
        <Tooltip title={podeReprocessar ? undefined : 'Sem permissão (FISCAL_EMITIR)'}>
          <Button icon={<ReloadOutlined />} disabled={!podeReprocessar} loading={carregando} onClick={onReprocessar}>
            Reprocessar
          </Button>
        </Tooltip>
      }
    />
  )
}
