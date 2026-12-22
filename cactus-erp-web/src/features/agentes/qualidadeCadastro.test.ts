import { describe, expect, it } from 'vitest'
import { idsRelacionados, podeDecidirQualidade, soAlerta } from './qualidadeCadastro'

describe('qualidade do cadastro', () => {
  it('só permite decidir sugestões em PROPOSTA', () => {
    expect(podeDecidirQualidade({ situacao: 'PROPOSTA' })).toBe(true)
    expect(podeDecidirQualidade({ situacao: 'REJEITADA' })).toBe(false)
  })

  it('alerta sem correção só se dispensa', () => {
    expect(soAlerta({ aplicavel: false })).toBe(true)
    expect(soAlerta({ aplicavel: true })).toBe(false)
  })

  it('lê os ids dos duplicados e ignora lixo', () => {
    expect(idsRelacionados('12, 15,x,0')).toEqual([12, 15])
    expect(idsRelacionados(null)).toEqual([])
  })
})
