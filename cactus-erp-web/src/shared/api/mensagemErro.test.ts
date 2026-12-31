import { describe, expect, it } from 'vitest'
import { mensagemErro } from './mensagemErro'
import { ApiError } from './problemDetail'

describe('mensagemErro', () => {
  it('mostra o detail que o servidor mandou', () => {
    const erro = new ApiError({ status: 422, codigo: 'X', message: 'Saldo insuficiente', kind: 'validation' })
    expect(mensagemErro(erro)).toBe('Saldo insuficiente')
  })

  it('cai no texto padrão quando não é um erro', () => {
    expect(mensagemErro(undefined)).toBe('Não foi possível concluir.')
    expect(mensagemErro({}, 'Falhou')).toBe('Falhou')
  })
})
