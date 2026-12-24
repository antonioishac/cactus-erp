/** Código de barras em SVG (EAN-13, EAN-8 e Code 128), sem dependência externa. */

const L = ['0001101', '0011001', '0010011', '0111101', '0100011', '0110001', '0101111', '0111011', '0110111', '0001011']
const PARIDADE = ['LLLLLL', 'LLGLGG', 'LLGGLG', 'LLGGGL', 'LGLLGG', 'LGGLLG', 'LGGGLL', 'LGLGLG', 'LGLGGL', 'LGGLGL']

// larguras alternadas barra/espaço dos 107 símbolos do Code 128
const C128 = (
  '212222 222122 222221 121223 121322 131222 122213 122312 132212 221213 221312 231212 112232 122132 122231 113222 ' +
  '123122 123221 223211 221132 221231 213212 223112 312131 311222 321122 321221 312212 322112 322211 212123 212321 ' +
  '232121 111323 131123 131321 112313 132113 132311 211313 231113 231311 112133 112331 132131 113123 113321 133121 ' +
  '313121 211331 231131 213113 213311 213131 311123 311321 331121 312113 312311 332111 314111 221411 431111 111224 ' +
  '111422 121124 121421 141122 141221 112214 112412 122114 122411 142112 142211 241211 221114 413111 241112 134111 ' +
  '111242 121142 121241 114212 124112 124211 411212 421112 421211 212141 214121 412121 111143 111341 131141 114113 ' +
  '114311 411113 411311 113141 114131 311141 411131 211412 211214 211232 2331112'
).split(' ')

export function digitoEanValido(codigo: string): boolean {
  if (!/^(\d{8}|\d{13})$/.test(codigo)) return false
  const soma = [...codigo.slice(0, -1)].reverse().reduce((s, d, i) => s + Number(d) * (i % 2 === 0 ? 3 : 1), 0)
  return (10 - (soma % 10)) % 10 === Number(codigo.at(-1))
}

const inverter = (bits: string) => [...bits].map((b) => (b === '1' ? '0' : '1')).join('')

function modulosEan(codigo: string): string {
  const d = [...codigo].map(Number)
  const ean13 = d.length === 13
  const esquerda = ean13 ? d.slice(1, 7) : d.slice(0, 4)
  const direita = ean13 ? d.slice(7) : d.slice(4)
  const paridade = ean13 ? PARIDADE[d[0]!]! : 'LLLL'
  const e = esquerda.map((n, i) => (paridade[i] === 'L' ? L[n]! : [...inverter(L[n]!)].reverse().join(''))).join('')
  return `101${e}01010${direita.map((n) => inverter(L[n]!)).join('')}101`
}

/** Valores dos símbolos: conjunto C (pares de dígitos) quando possível, senão B (ASCII imprimível). */
export function valoresCode128(codigo: string): number[] {
  const numerico = /^(\d\d)+$/.test(codigo)
  const dados = numerico
    ? codigo.match(/\d\d/g)!.map(Number)
    : [...codigo].map((c) => {
        const v = c.charCodeAt(0) - 32
        return v >= 0 && v <= 94 ? v : '?'.charCodeAt(0) - 32
      })
  const inicio = numerico ? 105 : 104
  const verificador = dados.reduce((s, v, i) => s + v * (i + 1), inicio) % 103
  return [inicio, ...dados, verificador, 106]
}

function modulosCode128(codigo: string): string {
  return valoresCode128(codigo)
    .flatMap((v) => [...C128[v]!].map((largura, i) => (i % 2 === 0 ? '1' : '0').repeat(Number(largura))))
    .join('')
}

/** Sequência de módulos (1 = barra). */
export function modulos(codigo: string): string {
  return digitoEanValido(codigo) ? modulosEan(codigo) : modulosCode128(codigo)
}

/** SVG só com as barras (com margem de silêncio), esticável na etiqueta. */
export function svgCodigoBarras(codigo: string): string {
  const bits = modulos(codigo)
  const MARGEM = 10
  const barras = [...bits.matchAll(/1+/g)].map((m) => `<rect x="${m.index + MARGEM}" width="${m[0].length}" height="100"/>`).join('')
  return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${bits.length + 2 * MARGEM} 100" preserveAspectRatio="none" shape-rendering="crispEdges">${barras}</svg>`
}
