import { useEffect, useRef, useState } from 'react'
import { Alert } from 'antd'

interface Detector {
  detect(fonte: HTMLVideoElement): Promise<{ rawValue: string }[]>
}
type DetectorConstrutor = new (opcoes?: { formats: string[] }) => Detector

const construtor = () => (window as { BarcodeDetector?: DetectorConstrutor }).BarcodeDetector

// eslint-disable-next-line react-refresh/only-export-components
export const temLeitorCamera = () => !!construtor() && !!navigator.mediaDevices?.getUserMedia

/** Câmera traseira + BarcodeDetector nativo; entrega o primeiro código lido. */
export default function LeitorCamera({
  aoLer,
  formatos = ['ean_13', 'ean_8', 'upc_a', 'upc_e', 'code_128', 'itf'],
}: {
  aoLer: (codigo: string) => void
  formatos?: string[]
}) {
  const video = useRef<HTMLVideoElement>(null)
  const retorno = useRef(aoLer)
  const lidos = useRef(formatos)
  const [erro, setErro] = useState(false)

  useEffect(() => {
    retorno.current = aoLer
  })

  useEffect(() => {
    let ativo = true
    let midia: MediaStream | undefined
    let timer: number | undefined
    const parar = () => midia?.getTracks().forEach((t) => t.stop())

    async function iniciar() {
      const Construtor = construtor()!
      const detector = new Construtor({ formats: lidos.current })
      midia = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' } })
      if (!ativo || !video.current) return parar()
      video.current.srcObject = midia
      await video.current.play()
      const ler = async () => {
        const achado = video.current ? await detector.detect(video.current).catch(() => []) : []
        if (!ativo) return
        if (achado[0]) retorno.current(achado[0].rawValue)
        else timer = window.setTimeout(ler, 300)
      }
      await ler()
    }

    iniciar().catch(() => ativo && setErro(true))
    return () => {
      ativo = false
      window.clearTimeout(timer)
      parar()
    }
  }, [])

  if (erro) return <Alert type="warning" showIcon title="Não foi possível abrir a câmera. Digite o código." />
  return <video ref={video} muted playsInline style={{ width: '100%', borderRadius: 8 }} />
}
