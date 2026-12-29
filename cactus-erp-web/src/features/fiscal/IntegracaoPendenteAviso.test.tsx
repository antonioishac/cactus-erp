import { fireEvent, render, screen } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import IntegracaoPendenteAviso from './IntegracaoPendenteAviso'

describe('IntegracaoPendenteAviso', () => {
  it('mostra o erro e reprocessa', () => {
    const onReprocessar = vi.fn()
    render(<IntegracaoPendenteAviso erro="Estoque indisponível" podeReprocessar onReprocessar={onReprocessar} />)
    expect(screen.getByTestId('integracao-pendente').textContent).toContain('Estoque indisponível')
    fireEvent.click(screen.getByRole('button', { name: /Reprocessar/ }))
    expect(onReprocessar).toHaveBeenCalledOnce()
  })

  it('desabilita sem permissão', () => {
    render(<IntegracaoPendenteAviso erro="x" podeReprocessar={false} onReprocessar={vi.fn()} />)
    expect((screen.getByRole('button', { name: /Reprocessar/ }) as HTMLButtonElement).disabled).toBe(true)
  })

  it('não renderiza sem pendência', () => {
    const { container } = render(<IntegracaoPendenteAviso erro={null} podeReprocessar onReprocessar={vi.fn()} />)
    expect(container.firstChild).toBeNull()
  })
})
