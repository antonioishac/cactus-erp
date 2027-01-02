import { describe, expect, it } from 'vitest'
import { cnpjValido, cpfValido } from './documentos'

describe('documentos', () => {
  it('valida CPF', () => {
    expect(cpfValido('52998224725')).toBe(true)
    expect(cpfValido('529.982.247-25')).toBe(true)
    expect(cpfValido('52998224726')).toBe(false)
    expect(cpfValido('11111111111')).toBe(false)
    expect(cpfValido('123')).toBe(false)
  })
  it('valida CNPJ', () => {
    expect(cnpjValido('11222333000181')).toBe(true)
    expect(cnpjValido('11222333000182')).toBe(false)
    expect(cnpjValido('00000000000000')).toBe(false)
    expect(cnpjValido('12ABC34501DE35')).toBe(true)
    expect(cnpjValido('12abc34501de35')).toBe(true)
    expect(cnpjValido('12ABC34501DE36')).toBe(false)
  })
})
