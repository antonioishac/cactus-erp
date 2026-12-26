import { describe, expect, it } from 'vitest'
import { htmlRotulo } from './rotulo'

describe('htmlRotulo', () => {
  it('calcula porção e %VD, declara alergênicos e escapa o nome', () => {
    const html = htmlRotulo(
      { unidadeBase: 'G', porcao: 50, sodio: 400, alergenicos: 'leite', contemGluten: false, altoAcucar: false, altoGorduraSaturada: false, altoSodio: false },
      { nome: '<Pão>', quantidade: 1, larguraMm: 80, alturaMm: 120 },
    )
    expect(html).toContain('<td>400</td><td>200</td><td>10</td>')
    expect(html).toContain('CONTÉM LEITE.')
    expect(html).toContain('NÃO CONTÉM GLÚTEN.')
    expect(html).not.toContain('<Pão>')
    expect(html).not.toContain('ALTO EM')
  })
})
