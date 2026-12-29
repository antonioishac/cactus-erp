import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ErrorResponse, ErrorTimeout, type User } from 'oidc-client-ts'

vi.mock('./authClient', () => ({
  authClient: { getUser: vi.fn(), signinSilent: vi.fn(), removeUser: vi.fn() },
}))
vi.mock('./trocarEmpresa', () => ({ trocarEmpresa: vi.fn() }))

import { authClient } from './authClient'
import { useAuthStore } from './authStore'
import { aoNaoAutorizado, aoReconectar, restaurarSessao } from './sessao'

const cliente = vi.mocked(authClient)
const payload = btoa(JSON.stringify({ usuarioId: 1, login: 'ana', empresaId: 1, authorities: [] }))
const usuario = (expired: boolean) => ({ access_token: `e30.${payload}.x`, expired }) as User
const recusa = new ErrorResponse({ error: 'login_required' })
const semRede = new TypeError('Failed to fetch')
const status = () => useAuthStore.getState().status

describe('sessão sem rede', () => {
  beforeEach(() => {
    useAuthStore.getState().reset()
    vi.resetAllMocks()
    vi.stubGlobal('navigator', { onLine: true })
    cliente.getUser.mockResolvedValue(usuario(true))
  })

  it('abre sem rede com o token vencido, sem tentar renovar', async () => {
    vi.stubGlobal('navigator', { onLine: false })
    await restaurarSessao()
    expect(status()).toBe('authenticated')
    expect(cliente.signinSilent).not.toHaveBeenCalled()
  })

  it.each([semRede, new ErrorTimeout('tempo')])('mantém a sessão sem alcançar o servidor (%s)', async (erro) => {
    cliente.signinSilent.mockRejectedValue(erro)
    await restaurarSessao()
    aoNaoAutorizado()
    await vi.waitFor(() => expect(cliente.signinSilent).toHaveBeenCalledTimes(2))
    expect(status()).toBe('authenticated')
    expect(cliente.removeUser).not.toHaveBeenCalled()
  })

  it('desloga quando o servidor recusa ao abrir', async () => {
    cliente.signinSilent.mockRejectedValue(recusa)
    await restaurarSessao()
    expect(status()).toBe('idle')
    expect(cliente.removeUser).toHaveBeenCalled()
  })

  it('renova ao reconectar e desloga se for recusado', async () => {
    useAuthStore.getState().setOidcUserFromLogin(usuario(true))
    cliente.signinSilent.mockRejectedValue(recusa)
    aoReconectar()
    await vi.waitFor(() => expect(status()).toBe('idle'))
  })

  it('401 com token válido desloga', () => {
    useAuthStore.getState().setOidcUserFromLogin(usuario(false))
    aoNaoAutorizado()
    expect(status()).toBe('idle')
  })
})
