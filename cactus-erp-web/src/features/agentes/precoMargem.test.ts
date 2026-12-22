import { describe, expect, it } from 'vitest'
import { formatarMargem, formatarVariacao, podeDecidirPreco, variacaoPreco } from './precoMargem'

describe('preço e margem', () => {
  it('formata a margem fracionária em porcentagem', () => {
    expect(formatarMargem(0.25)).toBe('25,0%')
    expect(formatarMargem(null)).toBe('—')
  })

  it('calcula e formata a variação de preço com sinal', () => {
    expect(variacaoPreco({ precoAtual: 10, precoSugerido: 12 })).toBeCloseTo(0.2)
    expect(formatarVariacao(0.2)).toBe('+20,0%')
    expect(formatarVariacao(-0.1)).toBe('−10,0%')
    expect(variacaoPreco({ precoAtual: 0, precoSugerido: 5 })).toBeNull()
  })

  it('só permite decidir sugestões em PROPOSTA', () => {
    expect(podeDecidirPreco({ situacao: 'PROPOSTA' })).toBe(true)
    expect(podeDecidirPreco({ situacao: 'ACEITA' })).toBe(false)
  })
})
