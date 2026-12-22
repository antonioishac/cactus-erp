import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import { DeParaCell, ImpactoCorrecao, ProblemaTag } from './QualidadeCadastroComponentes'
import type { QualidadeSugestaoResponse } from './types'

const base = {
  id: 1,
  produtoId: 7,
  produtoNome: 'Cafe',
  tipo: 'DESCRICAO_FORA_PADRAO',
  campo: 'NOME',
  valorAtual: 'CAFE 500G',
  valorSugerido: 'Cafe 500g',
  origem: 'REGRA',
  relacionados: null,
  aplicavel: true,
} as QualidadeSugestaoResponse

describe('QualidadeCadastroPage', () => {
  it('mostra o tipo do problema em tag', () => {
    render(<ProblemaTag tipo="GTIN_INVALIDO" />)
    expect(screen.getByText('GTIN inválido')).toBeTruthy()
  })

  it('mostra valor atual → sugerido e marca o que veio do modelo', () => {
    render(<DeParaCell s={{ ...base, origem: 'MODELO' }} />)
    expect(screen.getByText('CAFE 500G')).toBeTruthy()
    expect(screen.getByText('Cafe 500g')).toBeTruthy()
    expect(screen.getByText('Sugerido pelo modelo')).toBeTruthy()
  })

  it('duplicado lista links dos produtos parecidos', () => {
    render(
      <MemoryRouter>
        <DeParaCell s={{ ...base, tipo: 'DUPLICADO_PROVAVEL', campo: null, valorSugerido: null, relacionados: '12,15', aplicavel: false }} />
      </MemoryRouter>,
    )
    expect(screen.getByText('#12').getAttribute('href')).toBe('/cadastro-base/produtos/12')
    expect(screen.getByText('#15')).toBeTruthy()
  })

  it('a confirmação mostra o que será gravado e avisa do modelo', () => {
    render(<ImpactoCorrecao s={{ ...base, origem: 'MODELO' }} />)
    expect(screen.getByText(/CAFE 500G → Cafe 500g/)).toBeTruthy()
    expect(screen.getByText(/confira antes de aceitar/)).toBeTruthy()
    expect(screen.getByText(/próxima sincronização/)).toBeTruthy()
  })
})
