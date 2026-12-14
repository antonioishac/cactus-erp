import { describe, expect, it } from 'vitest'
import { formatarValorCupom } from './cupomUtils'

describe('formatarValorCupom', () => {
  it('formata percentual', () => {
    expect(formatarValorCupom({ tipo: 'PERCENTUAL', valor: 10 })).toBe('10%')
  })
  it('formata valor fixo em reais com duas casas', () => {
    expect(formatarValorCupom({ tipo: 'VALOR_FIXO', valor: 15 })).toMatch(/^R\$\s15,00$/)
  })
})
