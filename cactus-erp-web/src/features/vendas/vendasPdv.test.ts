import { describe, expect, it } from 'vitest'
import type { TerminalPdv } from './vendasPdv'
import { dispositivosDistintos, terminaisDoDispositivo } from './terminaisPdv'

const terminais: TerminalPdv[] = [
  { pdvDispositivoId: 'A', pdvCaixaId: 1, pdvCaixaNome: 'Caixa 1' },
  { pdvDispositivoId: 'A', pdvCaixaId: 2 },
  { pdvDispositivoId: 'B', pdvCaixaId: 1, pdvCaixaNome: 'Caixa 1' },
]

describe('filtro de dispositivo em Vendas do PDV', () => {
  it('lista dispositivos sem repetir', () => {
    expect(dispositivosDistintos(terminais)).toEqual(['A', 'B'])
  })

  it('restringe os terminais ao dispositivo escolhido', () => {
    expect(terminaisDoDispositivo(terminais, 'A').map((t) => t.pdvCaixaId)).toEqual([1, 2])
    expect(terminaisDoDispositivo(terminais, 'B')).toHaveLength(1)
  })

  it('sem dispositivo devolve todos', () => {
    expect(terminaisDoDispositivo(terminais, null)).toHaveLength(3)
  })
})
