// Posições 7–18 aceitam letras (CNPJ alfanumérico).
const FORMATO = /^\d{6}[0-9A-Z]{12}\d{26}$/

function digitoConfere(chave: string) {
  let soma = 0
  for (let i = 0; i < 43; i++) soma += (chave.charCodeAt(42 - i) - 48) * ((i % 8) + 2)
  const resto = soma % 11
  return Number(chave[43]) === (resto < 2 ? 0 : 11 - resto)
}

/** Extrai a chave de acesso do texto digitado ou lido (código de barras ou URL do QR); null se inválida. */
export function chaveDeAcesso(texto: string): string | null {
  const limpo = texto.trim().toUpperCase()
  const daUrl = limpo.match(/[?&](?:P|CHNFE)=([0-9A-Z]{44})(?![0-9A-Z])/)?.[1]
  const chave = daUrl ?? limpo.replace(/^NFE(?=\d)/, '').replace(/[\s.\-/]/g, '')
  return FORMATO.test(chave) && digitoConfere(chave) ? chave : null
}

/** Só NF-e (modelo 55) entra como compra; 65 é cupom de consumidor. */
export const ehNfe = (chave: string) => chave.slice(20, 22) === '55'
