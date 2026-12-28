import { useEffect, useRef, useState } from 'react'
import type { ColunaQuadro } from './painelApi'

/** Bipe curto via WebAudio (sem arquivo de som). O navegador só libera áudio depois de um clique na página. */
function bipar(contexto: AudioContext) {
  ;[0, 0.25].forEach((atraso) => {
    const oscilador = contexto.createOscillator()
    const volume = contexto.createGain()
    oscilador.frequency.value = 880
    volume.gain.value = 0.2
    oscilador.connect(volume).connect(contexto.destination)
    oscilador.start(contexto.currentTime + atraso)
    oscilador.stop(contexto.currentTime + atraso + 0.15)
  })
}

/** Avisa quando surge um pedido pago que não estava na consulta anterior da mesma loja. */
export function useAvisoNovoPedido(colunas: ColunaQuadro[] | undefined, lojaId: number | undefined, avisar: (id: number) => void) {
  const [somLigado, setSomLigado] = useState(false)
  const contexto = useRef<AudioContext | null>(null)
  const visto = useRef<{ lojaId: number | undefined; maior: number } | null>(null)

  useEffect(() => {
    if (!colunas) return
    // Maior id já pago: pedido que só mudou de coluna não dispara de novo.
    const pagos = colunas.find((c) => c.situacao === 'PAGO')?.pedidos.map((p) => p.id) ?? []
    const maior = Math.max(0, ...pagos)
    const anterior = visto.current?.lojaId === lojaId ? visto.current : null
    visto.current = { lojaId, maior: Math.max(maior, anterior?.maior ?? 0) }
    if (anterior && maior > anterior.maior) {
      avisar(maior)
      if (somLigado && contexto.current) bipar(contexto.current)
    }
  }, [colunas, lojaId, somLigado, avisar])

  function alternarSom(ligar: boolean) {
    if (ligar) {
      contexto.current ??= new AudioContext()
      void contexto.current.resume()
      bipar(contexto.current)
    }
    setSomLigado(ligar)
  }

  return { somLigado, alternarSom }
}
