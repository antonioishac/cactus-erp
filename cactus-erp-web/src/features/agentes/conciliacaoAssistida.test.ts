import { describe, expect, it } from 'vitest'
import { criteriosDe, formatarPontuacao, podeDecidir } from './conciliacaoAssistida'

describe('conciliação assistida', () => {
  it('classifica cada critério como cheio, parcial ou zerado', () => {
    const c = criteriosDe({ pontuacaoValor: 0.55, pontuacaoData: 0.1, pontuacaoTexto: 0 })
    expect(c.map((x) => x.nivel)).toEqual(['ok', 'parcial', 'zero'])
    expect(c[0]?.rotulo).toBe('Valor')
  })

  it('formata a pontuação total em porcentagem', () => {
    expect(formatarPontuacao(0.824)).toBe('82%')
  })

  it('só permite decidir sugestões em PROPOSTA', () => {
    expect(podeDecidir({ situacao: 'PROPOSTA' })).toBe(true)
    expect(podeDecidir({ situacao: 'ACEITA' })).toBe(false)
    expect(podeDecidir({ situacao: 'REJEITADA' })).toBe(false)
  })
})
