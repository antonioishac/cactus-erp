import { describe, expect, it } from 'vitest'
import { LIMIARES_PADRAO, validarLimiares } from './limiares'

describe('limiares dos alertas', () => {
  it('aceita valores dentro do que a API permite e troca o resto pelo padrão', () => {
    expect(validarLimiares({ prazoFornecedor: 0, diasParado: 90 })).toEqual({ prazoFornecedor: 0, diasParado: 90 })
    expect(validarLimiares({ prazoFornecedor: -1, diasParado: 3 })).toEqual(LIMIARES_PADRAO)
    expect(validarLimiares(null)).toEqual(LIMIARES_PADRAO)
    expect(validarLimiares({ prazoFornecedor: '5' })).toEqual(LIMIARES_PADRAO)
  })
})
