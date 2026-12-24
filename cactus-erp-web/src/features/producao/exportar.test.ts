import { describe, expect, it } from 'vitest'
import { custoParaCsv } from './exportar'
import type { Custo } from './types'

const custo: Custo = {
  fichaId: 1,
  produtoId: 1,
  codigoInterno: 'BOLO',
  nome: 'Bolo',
  unidade: 'UN',
  quantidade: 10,
  custoTotal: 5,
  custoUnitario: 0.5,
  completo: false,
  semCusto: ['X - Ovo'],
  componentes: [
    {
      produtoId: 2,
      codigoInterno: '=1+1',
      nome: 'Farinha "especial"',
      unidade: 'KG',
      quantidade: 1.25,
      perdaPercentual: 0,
      custoUnitario: 4,
      custoTotal: 5,
      origem: 'ESTOQUE_MEDIO',
      completo: true,
      fichaId: null,
      componentes: [],
    },
  ],
}

describe('custoParaCsv', () => {
  it('usa vírgula decimal, neutraliza fórmulas e avisa total parcial', () => {
    const [, item, total] = custoParaCsv(custo).split('\r\n')
    expect(item).toBe('1;"\'=1+1";"Farinha ""especial""";1,25;"KG";0;4;5;"Custo médio do estoque"')
    expect(total).toContain('PARCIAL')
    expect(total).toContain('0,5;5;')
  })
})
