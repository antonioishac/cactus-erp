import { Button, Card, Result } from 'antd'
import { useNavigate } from 'react-router-dom'
import { ApiError } from '@shared/api/problemDetail'

/** Estado de tela de detalhe/edição quando o registro não pôde ser carregado (inexistente ou falha). */
export default function RegistroIndisponivel({ erro, voltarPara }: { erro: unknown; voltarPara: string }) {
  const navigate = useNavigate()
  const naoEncontrado = erro instanceof ApiError && erro.kind === 'notFound'

  return (
    <Card>
      <Result
        status={naoEncontrado ? '404' : 'error'}
        title={naoEncontrado ? 'Registro não encontrado' : 'Não foi possível carregar o registro'}
        subTitle={
          naoEncontrado
            ? 'Ele não existe ou não está disponível para a empresa ativa.'
            : erro instanceof Error
              ? erro.message
              : undefined
        }
        extra={
          <Button type="primary" onClick={() => navigate(voltarPara)}>
            Voltar
          </Button>
        }
      />
    </Card>
  )
}
