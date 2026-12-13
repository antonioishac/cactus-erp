import { describe, expect, it } from 'vitest'
import { EVENTO_CONTABIL_LABEL, formatarOrigem, marcadoresInvalidos } from './types'

describe('regras de contabilização', () => {
  it('tem rótulo para todos os eventos', () => {
    expect(Object.keys(EVENTO_CONTABIL_LABEL)).toHaveLength(4)
  })

  it('aceita marcadores válidos e rejeita desconhecidos', () => {
    expect(marcadoresInvalidos('Venda {origemId} doc {documento} {evento}')).toEqual([])
    expect(marcadoresInvalidos('x {foo} {origemId}')).toEqual(['{foo}'])
  })

  it('formata a origem do lançamento', () => {
    expect(formatarOrigem('VENDA', 13)).toBe('Venda #13')
    expect(formatarOrigem('MANUAL')).toBe('Manual')
    expect(formatarOrigem('COMPRA')).toBe('Compra')
  })
})
