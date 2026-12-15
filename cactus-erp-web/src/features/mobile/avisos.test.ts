import { describe, expect, it } from 'vitest'
import type { Alerta } from './alertas'
import { paraAvisar } from './avisos'
import { identificar } from './vistos'

const alerta = (...titulos: string[]): Alerta => ({
  chave: 'nfe',
  titulo: 'NF-e rejeitadas',
  grave: true,
  itens: titulos.map((t, i) => ({ chave: i, titulo: t, valor: '1' })),
})

describe('avisos do navegador', () => {
  it('avisa só o que não foi visto nem avisado', () => {
    const a = alerta('a', 'b', 'c')
    const [primeiro, segundo] = a.itens
    const vistos = new Set([identificar(a, primeiro!)])
    const avisados = new Set([identificar(a, segundo!)])

    const resultado = paraAvisar([a], vistos, avisados)

    expect(resultado).toHaveLength(1)
    expect(resultado[0]?.itens.map((i) => i.titulo)).toEqual(['c'])
  })

  it('nada a avisar quando tudo já foi tratado', () => {
    const a = alerta('a')
    expect(paraAvisar([a], new Set([identificar(a, a.itens[0]!)]), new Set())).toEqual([])
  })
})
