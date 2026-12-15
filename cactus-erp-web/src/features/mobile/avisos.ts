import type { Alerta } from './alertas'
import { identificar } from './vistos'

const CHAVE = 'cactus.alertas.avisos'

export const avisosSuportados = () => typeof Notification !== 'undefined'

/** Só avisa se o usuário ligou e o navegador permitiu; as duas coisas podem mudar fora do sistema. */
export function avisosLigados(): boolean {
  try {
    return avisosSuportados() && Notification.permission === 'granted' && localStorage.getItem(CHAVE) === '1'
  } catch {
    return false
  }
}

export async function ligarAvisos(ligar: boolean): Promise<boolean> {
  if (ligar && avisosSuportados() && (await Notification.requestPermission()) !== 'granted') return false
  try {
    localStorage.setItem(CHAVE, ligar ? '1' : '0')
  } catch {
    // modo privado: vale só enquanto a tela estiver aberta
  }
  return ligar
}

/** Itens em alerta que ainda não foram vistos nem avisados. */
export function paraAvisar(alertas: Alerta[], vistos: ReadonlySet<string>, avisados: ReadonlySet<string>) {
  return alertas
    .map((a) => ({ alerta: a, itens: a.itens.filter((i) => !vistos.has(identificar(a, i)) && !avisados.has(identificar(a, i))) }))
    .filter((x) => x.itens.length > 0)
}

export function avisar(novos: ReturnType<typeof paraAvisar>) {
  if (novos.length === 0) return
  const total = novos.reduce((soma, x) => soma + x.itens.length, 0)
  const grave = novos.find((x) => x.alerta.grave) ?? novos[0]!
  new Notification(total === 1 ? 'Novo alerta no Cactus ERP' : `${total} novos alertas no Cactus ERP`, {
    body: grave.alerta.titulo,
    tag: 'cactus-alertas', // uma só notificação: a nova substitui a anterior
  })
}
