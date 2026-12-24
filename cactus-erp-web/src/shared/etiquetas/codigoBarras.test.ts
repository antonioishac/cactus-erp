import { describe, expect, it } from 'vitest'
import { digitoEanValido, modulos, valoresCode128 } from './codigoBarras'
import { htmlEtiquetas } from './impressao'

describe('código de barras', () => {
  it('valida o dígito e gera EAN-13/EAN-8 no tamanho certo', () => {
    expect(digitoEanValido('7891000315507')).toBe(true)
    expect(digitoEanValido('7891000315508')).toBe(false)
    expect(modulos('4006381333931')).toHaveLength(95)
    expect(modulos('4006381333931').startsWith('1010001101')).toBe(true)
    expect(modulos('96385074')).toHaveLength(67)
  })

  it('calcula o verificador do Code 128 (B e C)', () => {
    expect(valoresCode128('AB')).toEqual([104, 33, 34, 102, 106])
    expect(valoresCode128('1234')).toEqual([105, 12, 34, 82, 106])
    expect(modulos('AB')).toHaveLength(57)
  })

  it('repete pela quantidade, pagina e escapa o texto', () => {
    const html = htmlEtiquetas([{ nome: '<Café>', codigo: 'A1', lote: 'L1', validade: '2027-01-31', quantidade: 2 }], 'bobina_50x30')
    expect(html.match(/<section>/g)).toHaveLength(2)
    expect(html).toContain('&#60;Café&#62;')
    expect(html).toContain('Lote L1 · Val. 31/01/2027')
  })
})
