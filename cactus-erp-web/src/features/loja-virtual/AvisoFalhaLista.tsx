import { Alert } from 'antd'
import { mensagemErro } from '@shared/api/mensagemErro'
import type { AppError } from '@shared/api/problemDetail'

/** Sem loja escolhida, o usuário sem acesso a todas as lojas recebe 403: diz o que fazer em vez de "nada encontrado". */
export default function AvisoFalhaLista({ erro, lojaId }: { erro: unknown; lojaId?: number }) {
  if (!erro) return null
  const escolherLoja = !lojaId && (erro as AppError).kind === 'forbidden'
  return (
    <Alert
      type="warning"
      showIcon
      style={{ marginBottom: 16 }}
      title={escolherLoja ? 'Selecione uma loja no filtro para ver os registros.' : mensagemErro(erro, 'Não foi possível carregar os registros.')}
    />
  )
}
