import { useState } from 'react'

/**
 * Abertura animada da marca (cubos que se encaixam até o módulo verde-limão fechar o bloco).
 * Toca uma vez, sem som, e termina no quadro final. Quem pediu menos movimento no sistema
 * operacional (ou se o vídeo não carregar) vê só o quadro final.
 */
export default function AberturaMarca({ largura = 400 }: { largura?: number }) {
  const [falhou, setFalhou] = useState(false)
  const reduzirMovimento =
    typeof window !== 'undefined' && window.matchMedia('(prefers-reduced-motion: reduce)').matches
  const estilo = { width: '100%', maxWidth: largura, aspectRatio: '16 / 9', borderRadius: 12, display: 'block' }

  if (falhou || reduzirMovimento) {
    return <img src="/abertura-quadro-final.png" alt="Cactus Digital — a peça que faltava no seu negócio" style={estilo} />
  }
  return (
    <video
      autoPlay
      muted
      playsInline
      preload="auto"
      poster="/abertura-quadro-final.png"
      aria-label="Cactus Digital — a peça que faltava no seu negócio"
      onError={() => setFalhou(true)}
      style={estilo}
    >
      <source src="/abertura.mp4" type="video/mp4" />
    </video>
  )
}
