import { describe, expect, it } from 'vitest'
import type { Alerta } from './alertas'
import { lerVistos, marcarVistos, novos } from './vistos'

const alerta = (...titulos: string[]): Alerta[] => [
  {
    chave: 'reposicao',
    titulo: 'Produtos acabando',
    grave: true,
    itens: titulos.map((t, i) => ({ chave: i, identidade: t, titulo: t, valor: '1' })),
  },
]

describe('alertas vistos', () => {
  it('só o que ainda não foi visto conta como novo', () => {
    expect(novos(alerta('Arroz'), lerVistos(1)).size).toBe(1)
    const vistos = marcarVistos(1, alerta('Arroz'))
    expect(novos(alerta('Arroz', 'Feijão'), vistos).size).toBe(1)
  })

  it('o que saiu da lista volta como novo quando reaparece', () => {
    marcarVistos(2, alerta('Arroz'))
    const vistos = marcarVistos(2, alerta())
    expect(novos(alerta('Arroz'), vistos).size).toBe(1)
  })

  it('separa por empresa', () => {
    marcarVistos(3, alerta('Arroz'))
    expect(novos(alerta('Arroz'), lerVistos(4)).size).toBe(1)
  })
})
