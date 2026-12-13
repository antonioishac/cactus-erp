import { describe, expect, it } from 'vitest'
import { formatarPercentualVariacao, sentidoVariacao } from './types'

describe('variação de faturamento', () => {
  it('classifica o sentido', () => {
    expect(sentidoVariacao({ absoluta: 10, percentual: 5 })).toBe('alta')
    expect(sentidoVariacao({ absoluta: -10, percentual: -5 })).toBe('queda')
    expect(sentidoVariacao({ absoluta: 0, percentual: 0 })).toBe('estavel')
    expect(sentidoVariacao(null)).toBe('estavel')
  })

  it('formata o percentual, inclusive base zero', () => {
    expect(formatarPercentualVariacao({ absoluta: 10, percentual: 12.5 })).toBe('+12,50%')
    expect(formatarPercentualVariacao({ absoluta: -3, percentual: -3 })).toBe('-3,00%')
    expect(formatarPercentualVariacao({ absoluta: 50, percentual: null })).toBe('novo')
    expect(formatarPercentualVariacao(null)).toBe('—')
  })
})
