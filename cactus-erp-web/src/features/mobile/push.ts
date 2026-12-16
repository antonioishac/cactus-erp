import { mobileApi } from '@shared/api/httpClients'
import { chaveParaNavegador } from './pushChave'

export type ResultadoPush = 'ligado' | 'desligado' | 'negado' | 'indisponivel' | 'falhou'

export const pushSuportado = () =>
  typeof navigator !== 'undefined' && 'serviceWorker' in navigator && 'PushManager' in window && typeof Notification !== 'undefined'

async function registro() {
  return (await navigator.serviceWorker.getRegistration('/')) ?? (await navigator.serviceWorker.register('/sw.js'))
}

/** Este navegador já está assinado para receber push? */
export async function pushLigado(): Promise<boolean> {
  if (!pushSuportado() || Notification.permission !== 'granted') return false
  try {
    const reg = await navigator.serviceWorker.getRegistration('/')
    return !!(await reg?.pushManager.getSubscription())
  } catch {
    return false
  }
}

export async function ligarPush(ligar: boolean): Promise<ResultadoPush> {
  if (!pushSuportado()) return 'indisponivel'
  try {
    if (!ligar) {
      const sub = await (await registro()).pushManager.getSubscription()
      if (sub) {
        await mobileApi.delete('/api/v1/push/assinaturas', { params: { endpoint: sub.endpoint } })
        await sub.unsubscribe()
      }
      return 'desligado'
    }
    const { data } = await mobileApi.get<{ habilitado: boolean; chavePublica: string | null }>('/api/v1/push/chave-publica')
    if (!data.habilitado || !data.chavePublica) return 'indisponivel'
    if ((await Notification.requestPermission()) !== 'granted') return 'negado'
    const reg = await registro()
    const sub =
      (await reg.pushManager.getSubscription()) ??
      (await reg.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: chaveParaNavegador(data.chavePublica) }))
    await mobileApi.post('/api/v1/push/assinaturas', sub.toJSON())
    return 'ligado'
  } catch {
    return 'falhou'
  }
}
