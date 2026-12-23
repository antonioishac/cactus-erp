import type { OrientacaoSefaz } from './types'

/** Mensagem amigável + ação sugerida do catálogo de cStat; só ajuda, o retorno original da SEFAZ continua visível. */
export default function OrientacaoSefazAviso({ orientacao }: { orientacao?: OrientacaoSefaz | null }) {
  if (!orientacao?.mensagemAmigavel) return null
  return (
    <div data-testid="orientacao-sefaz" style={{ marginTop: 8 }}>
      <strong>{orientacao.mensagemAmigavel}</strong> {orientacao.acaoSugerida}
    </div>
  )
}
