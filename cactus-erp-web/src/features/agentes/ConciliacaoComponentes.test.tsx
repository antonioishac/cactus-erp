import { fireEvent, render, screen } from '@testing-library/react'
import { beforeAll, describe, expect, it, vi } from 'vitest'
import { PontuacaoTags, RejeitarModal } from './ConciliacaoComponentes'
import type { ConciliacaoSugestaoResponse } from './types'

const sug = { pontuacao: 0.8, pontuacaoValor: 0.55, pontuacaoData: 0.15, pontuacaoTexto: 0.1 } as ConciliacaoSugestaoResponse

describe('ConciliacaoAssistidaPage', () => {
  beforeAll(() => {
    vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  })

  it('mostra a pontuação total e um tag por critério', () => {
    render(<PontuacaoTags s={sug} />)
    expect(screen.getByText('80%')).toBeTruthy()
    expect(screen.getByText(/Valor/)).toBeTruthy()
    expect(screen.getByText(/Data/)).toBeTruthy()
    expect(screen.getByText(/Descrição/)).toBeTruthy()
  })

  it('envia o motivo digitado ao rejeitar', () => {
    const onConfirmar = vi.fn()
    render(<RejeitarModal aberto carregando={false} onConfirmar={onConfirmar} onCancelar={() => {}} />)
    fireEvent.change(screen.getByLabelText('Motivo da rejeição'), { target: { value: ' valores agrupados ' } })
    fireEvent.click(screen.getByRole('button', { name: /Rejeitar/ }))
    expect(onConfirmar).toHaveBeenCalledWith('valores agrupados')
  })
})
