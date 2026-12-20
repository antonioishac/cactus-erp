import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { App } from 'antd'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { describe, expect, it, vi } from 'vitest'
import MinhaSenhaModal from './MinhaSenhaModal'

const post = vi.fn()
vi.mock('@shared/api/httpClients', () => ({ segurancaApi: { post: (...args: unknown[]) => post(...args) } }))

function montar(props: { obrigatorio?: boolean; onClose?: () => void } = {}) {
  const cliente = new QueryClient({ defaultOptions: { mutations: { retry: false } } })
  return render(
    <QueryClientProvider client={cliente}>
      <App>
        <MinhaSenhaModal open onClose={props.onClose ?? (() => undefined)} obrigatorio={props.obrigatorio} />
      </App>
    </QueryClientProvider>,
  )
}

// A primeira renderização do antd no jsdom é lenta (frio) e estourava os 5s padrão: timeout folgado evita o falso negativo.
describe('MinhaSenhaModal', { timeout: 30000 }, () => {
  it('na senha provisória não oferece cancelar nem fechar', () => {
    montar({ obrigatorio: true })
    expect(screen.getByText('Troque a senha provisória para continuar')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /cancelar/i })).toBeNull()
    expect(screen.queryByRole('button', { name: /close/i })).toBeNull()
  })

  it('não envia quando a confirmação é diferente', async () => {
    post.mockReset()
    montar()
    fireEvent.change(screen.getByLabelText('Senha atual'), { target: { value: 'atual-12345' } })
    fireEvent.change(screen.getByLabelText('Nova senha'), { target: { value: 'NovaSenha@1' } })
    fireEvent.change(screen.getByLabelText('Confirmar nova senha'), { target: { value: 'Diferente@1' } })
    fireEvent.click(screen.getByRole('button', { name: 'Alterar' }))
    expect(await screen.findByText('As senhas não coincidem')).toBeInTheDocument()
    expect(post).not.toHaveBeenCalled()
  })

  it('envia a senha atual e a nova ao confirmar', async () => {
    post.mockReset()
    post.mockResolvedValue({})
    const fechar = vi.fn()
    montar({ onClose: fechar })
    fireEvent.change(screen.getByLabelText('Senha atual'), { target: { value: 'atual-12345' } })
    fireEvent.change(screen.getByLabelText('Nova senha'), { target: { value: 'NovaSenha@1' } })
    fireEvent.change(screen.getByLabelText('Confirmar nova senha'), { target: { value: 'NovaSenha@1' } })
    fireEvent.click(screen.getByRole('button', { name: 'Alterar' }))
    await waitFor(() => expect(fechar).toHaveBeenCalled())
    expect(post).toHaveBeenCalledWith('/api/v1/auth/minha-senha', { senhaAtual: 'atual-12345', novaSenha: 'NovaSenha@1' })
  })
})
