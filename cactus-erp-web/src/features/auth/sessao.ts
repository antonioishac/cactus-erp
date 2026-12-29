import { ErrorResponse, type User } from 'oidc-client-ts'
import { authClient } from './authClient'
import { useAuthStore } from './authStore'

/**
 * Sessão sem rede: falha de comunicação não desloga (o app segue para a fila offline),
 * só a recusa do servidor de autorização. O token vencido continua recusado pelo backend.
 */
export function ehRecusa(erro: unknown): boolean {
  return erro instanceof ErrorResponse && !['server_error', 'temporarily_unavailable'].includes(erro.error ?? '')
}

export function encerrarSeRecusado(erro: unknown): boolean {
  if (!ehRecusa(erro)) return false
  useAuthStore.getState().handleUnauthorized()
  void authClient.removeUser()
  return true
}

let renovando: Promise<User | null> | null = null

/** `null` quando não renovou (recusa já encerrou a sessão; falha de rede a mantém). */
export function renovarSessao(): Promise<User | null> {
  renovando ??= authClient
    .signinSilent()
    .catch((erro: unknown) => {
      encerrarSeRecusado(erro)
      return null
    })
    .finally(() => {
      renovando = null
    })
  return renovando
}

export async function restaurarSessao(): Promise<void> {
  const { setOidcUserFromLogin, markInitialized } = useAuthStore.getState()
  const user = await authClient.getUser()
  if (!user) return markInitialized()
  if (!user.expired) return setOidcUserFromLogin(user)
  if (navigator.onLine) {
    try {
      const renovado = await authClient.signinSilent()
      return renovado ? setOidcUserFromLogin(renovado) : markInitialized()
    } catch (erro) {
      if (encerrarSeRecusado(erro)) return
    }
  }
  setOidcUserFromLogin(user)
}

export function aoReconectar(): void {
  if (useAuthStore.getState().oidcUser?.expired) void renovarSessao()
}

/** 401 com token vencido é só falta de renovação; com token válido é recusa. */
export function aoNaoAutorizado(): void {
  const { oidcUser, handleUnauthorized } = useAuthStore.getState()
  if (oidcUser?.expired) void renovarSessao()
  else handleUnauthorized()
}
