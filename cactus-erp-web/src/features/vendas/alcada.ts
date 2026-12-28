interface DocumentoComDesconto {
  alcadaDesconto?: number | null
  descontoAprovado?: number | null
  itens: { taxaDesconto?: number | null }[]
}

/** Maior desconto de item que passa da alçada e ainda não foi aprovado; `undefined` quando não há. */
export function descontoPendente({ alcadaDesconto, descontoAprovado, itens }: DocumentoComDesconto) {
  if (alcadaDesconto == null) return undefined
  const maior = Math.max(0, ...itens.map((item) => item.taxaDesconto ?? 0))
  return maior > alcadaDesconto && maior > (descontoAprovado ?? 0) ? maior : undefined
}
