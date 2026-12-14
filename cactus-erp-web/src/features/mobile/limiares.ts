export interface Limiares {
  /** Dias que o fornecedor leva para entregar. */
  prazoFornecedor: number
  /** Dias sem saída para considerar o produto parado. */
  diasParado: number
}

export const LIMIARES_PADRAO: Limiares = { prazoFornecedor: 7, diasParado: 60 }

const CHAVE = 'cactus.mobile.limiares'

/** Os limites aceitos são os mesmos da API; valor estranho ou armazenamento bloqueado volta ao padrão. */
export function validarLimiares(bruto: unknown): Limiares {
  const v = (bruto ?? {}) as Partial<Limiares>
  const entre = (n: unknown, min: number, max: number, padrao: number) =>
    typeof n === 'number' && Number.isInteger(n) && n >= min && n <= max ? n : padrao
  return {
    prazoFornecedor: entre(v.prazoFornecedor, 0, 180, LIMIARES_PADRAO.prazoFornecedor),
    diasParado: entre(v.diasParado, 7, 730, LIMIARES_PADRAO.diasParado),
  }
}

export function lerLimiares(): Limiares {
  try {
    return validarLimiares(JSON.parse(localStorage.getItem(CHAVE) ?? 'null'))
  } catch {
    return LIMIARES_PADRAO
  }
}

export function gravarLimiares(limiares: Limiares) {
  try {
    localStorage.setItem(CHAVE, JSON.stringify(limiares))
  } catch {
    // modo privado: vale só enquanto a tela estiver aberta
  }
}
