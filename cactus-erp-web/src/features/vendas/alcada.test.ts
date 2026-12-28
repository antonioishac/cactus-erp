import { describe, expect, it } from 'vitest'
import { descontoPendente } from './alcada'

describe('descontoPendente', () => {
  const itens = [{ taxaDesconto: 5 }, { taxaDesconto: 15 }]

  it('aponta o maior desconto acima da alçada', () => {
    expect(descontoPendente({ alcadaDesconto: 10, itens })).toBe(15)
  })

  it('não aponta nada sem alçada, dentro dela ou já aprovado', () => {
    expect(descontoPendente({ itens })).toBeUndefined()
    expect(descontoPendente({ alcadaDesconto: 15, itens })).toBeUndefined()
    expect(descontoPendente({ alcadaDesconto: 10, descontoAprovado: 15, itens })).toBeUndefined()
  })
})
