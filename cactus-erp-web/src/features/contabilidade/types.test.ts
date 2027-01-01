import { describe, expect, it } from 'vitest'
import { EVENTO_CONTABIL_LABEL, formatarOrigem, marcadoresInvalidos } from './types'
import { paraRequest, somasPorGrupo, validarPartidas } from './regraPartidas'
import type { PartidaForm } from './regraPartidas'

describe('validação de partidas da regra', () => {
  const d = (extra: Partial<PartidaForm> = {}): PartidaForm => ({ tipoPartida: 'DEBITO', contaId: 1, ...extra })
  const c = (extra: Partial<PartidaForm> = {}): PartidaForm => ({ tipoPartida: 'CREDITO', contaId: 2, ...extra })

  it('aceita par simples com padrões (TOTAL, 100%)', () => {
    expect(validarPartidas([d(), c()])).toEqual([])
  })

  it('exige débito e crédito', () => {
    expect(validarPartidas([])).toHaveLength(1)
    expect(validarPartidas([d()]).join(' ')).toContain('débito e uma de crédito')
  })

  it('exige soma 100% por grupo e aceita rateio', () => {
    expect(validarPartidas([d(), c({ percentual: 60 }), c({ contaId: 3, percentual: 40 })])).toEqual([])
    const erros = validarPartidas([d(), c({ percentual: 60 }), c({ contaId: 3, percentual: 30 })])
    expect(erros.some((e) => e.includes('soma 90%'))).toBe(true)
  })

  it('soma percentuais decimais sem erro de ponto flutuante', () => {
    const soma = somasPorGrupo([d({ percentual: 33.333333 }), d({ percentual: 33.333333 }), d({ percentual: 33.333334 })])
    expect(soma.get('DEBITO/TOTAL')).toBe(100)
  })

  it('valida partida dobrada por combinação de bases', () => {
    const ok = [
      d({ baseValor: 'TOTAL' }),
      c({ baseValor: 'PRINCIPAL' }),
      c({ baseValor: 'JUROS' }),
      c({ baseValor: 'MULTA' }),
      d({ baseValor: 'DESCONTO' }),
    ]
    expect(validarPartidas(ok).some((e) => e.includes('não fecham'))).toBe(false)
    expect(validarPartidas([d({ baseValor: 'PRINCIPAL' }), c({ baseValor: 'JUROS' })]).join(' ')).toContain('não fecham')
  })

  it('rejeita partida incompleta e percentual fora da faixa', () => {
    expect(validarPartidas([{ tipoPartida: 'DEBITO' }, c()]).join(' ')).toContain('tipo e conta')
    expect(validarPartidas([d({ percentual: 0 }), c()]).join(' ')).toContain('percentual')
  })

  it('converte para request com padrões', () => {
    expect(paraRequest([d()])).toEqual([
      { tipoPartida: 'DEBITO', contaId: 1, centroCustoId: undefined, baseValor: 'TOTAL', percentual: 100 },
    ])
  })
})

describe('regras de contabilização', () => {
  it('tem rótulo para todos os eventos', () => {
    expect(Object.keys(EVENTO_CONTABIL_LABEL)).toHaveLength(10)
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
