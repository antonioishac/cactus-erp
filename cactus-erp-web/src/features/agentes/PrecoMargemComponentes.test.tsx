import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { ImpactoAceite, MargemDeParaCell, PrecoDeParaCell, TipoPrecoTag } from './PrecoMargemComponentes'
import type { PrecoSugestaoResponse } from './types'

const sug = {
  id: 1,
  produtoId: 7,
  produtoNome: 'Cabo USB',
  tipo: 'ESTOQUE_PARADO',
  custoEfetivo: 8,
  precoAtual: 10,
  precoSugerido: 9,
  margemAtual: 0.2,
  margemSugerida: 0.11,
} as PrecoSugestaoResponse

describe('PrecoMargemPage', () => {
  it('mostra o tipo em tag', () => {
    render(<TipoPrecoTag tipo="CUSTO_SUBIU" />)
    expect(screen.getByText('Custo subiu')).toBeTruthy()
  })

  it('mostra preço e margem de → para', () => {
    render(
      <>
        <PrecoDeParaCell s={sug} />
        <MargemDeParaCell s={sug} />
      </>,
    )
    expect(screen.getByText('−10,0%')).toBeTruthy()
    expect(screen.getByText(/20,0%/)).toBeTruthy()
    expect(screen.getByText('11,0%')).toBeTruthy()
  })

  it('a confirmação mostra o impacto e avisa da promoção', () => {
    render(<ImpactoAceite s={sug} />)
    expect(screen.getByText('Cabo USB')).toBeTruthy()
    expect(screen.getByText(/Promoção/)).toBeTruthy()
    expect(screen.getByText(/próxima sincronização/)).toBeTruthy()
  })
})
