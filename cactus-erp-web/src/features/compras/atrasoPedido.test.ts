import { describe, expect, it } from 'vitest'
import { diasDeAtraso } from './atrasoPedido'

describe('diasDeAtraso', () => {
  it('conta os dias só de pedido que ainda espera mercadoria', () => {
    expect(diasDeAtraso({ situacao: 'ENVIADO', dataPrevistaEntrega: '2027-01-01' }, '2027-01-04')).toBe(3)
    expect(diasDeAtraso({ situacao: 'PARCIALMENTE_RECEBIDO', dataPrevistaEntrega: '2027-01-04' }, '2027-01-04')).toBe(0)
    expect(diasDeAtraso({ situacao: 'RECEBIDO_TOTAL', dataPrevistaEntrega: '2026-01-01' }, '2027-01-04')).toBe(0)
    expect(diasDeAtraso({ situacao: 'ENVIADO' }, '2027-01-04')).toBe(0)
  })
})
