import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import OrientacaoSefazAviso from './OrientacaoSefazAviso'

describe('OrientacaoSefazAviso', () => {
  it('mostra a mensagem amigável e a ação sugerida', () => {
    render(
      <OrientacaoSefazAviso
        orientacao={{ codigo: '209', categoria: 'CORRIGIR_DADOS', mensagemAmigavel: 'A inscrição estadual do emitente é inválida.', acaoSugerida: 'Corrija a IE no cadastro da empresa.' }}
      />,
    )
    expect(screen.getByTestId('orientacao-sefaz').textContent).toContain('Corrija a IE no cadastro da empresa.')
  })

  it('não renderiza nada sem orientação', () => {
    const { container } = render(<OrientacaoSefazAviso orientacao={null} />)
    expect(container.firstChild).toBeNull()
  })
})
