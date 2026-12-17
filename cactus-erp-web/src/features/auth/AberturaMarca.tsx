import { useEffect, useRef, useState } from 'react'

/**
 * Abertura animada da marca (cubos que se encaixam até o módulo verde-limão fechar o bloco).
 * Toca uma vez, sem som, e termina no quadro final. Quem pediu menos movimento no sistema
 * operacional (ou se o vídeo não carregar) vê só o quadro final.
 *
 * O vídeo não tem canal alpha e o fundo dele é um verde quase preto que contrasta com o painel.
 * Por isso cada quadro passa por um "chroma key" de luminância num canvas: pixel escuro (fundo,
 * grade, sombra) fica transparente, e o símbolo e o texto, que são claros, ficam como estão.
 */
const LARGURA = 800
const ALTURA = 450
const CLARO_MINIMO = 0.21 // abaixo disso o pixel é fundo
const CLARO_PLENO = 0.36 // acima disso o pixel é 100% opaco

function aplicarChave(contexto: CanvasRenderingContext2D, origem: CanvasImageSource) {
  contexto.clearRect(0, 0, LARGURA, ALTURA)
  contexto.drawImage(origem, 0, 0, LARGURA, ALTURA)
  const quadro = contexto.getImageData(0, 0, LARGURA, ALTURA)
  const px = quadro.data
  for (let i = 0; i < px.length; i += 4) {
    const claro = Math.max(px[i] ?? 0, px[i + 1] ?? 0, px[i + 2] ?? 0) / 255
    const t = Math.min(1, Math.max(0, (claro - CLARO_MINIMO) / (CLARO_PLENO - CLARO_MINIMO)))
    px[i + 3] = Math.round(t * t * (3 - 2 * t) * 255)
  }
  contexto.putImageData(quadro, 0, 0)
}

export default function AberturaMarca({ largura = 400 }: { largura?: number }) {
  const canvas = useRef<HTMLCanvasElement>(null)
  const video = useRef<HTMLVideoElement>(null)
  const [falhou, setFalhou] = useState(false)
  const reduzirMovimento =
    typeof window !== 'undefined' && window.matchMedia('(prefers-reduced-motion: reduce)').matches
  const estatico = falhou || reduzirMovimento

  useEffect(() => {
    const contexto = canvas.current?.getContext('2d', { willReadFrequently: true })
    if (!contexto) return
    let ativo = true

    if (estatico) {
      const imagem = new Image()
      imagem.onload = () => ativo && aplicarChave(contexto, imagem)
      imagem.src = '/abertura-quadro-final.png'
      return () => {
        ativo = false
      }
    }

    const v = video.current
    if (!v) return
    let quadroId = 0
    const desenhar = () => {
      if (!ativo) return
      if (v.readyState >= 2) aplicarChave(contexto, v)
      if (!v.ended) quadroId = requestAnimationFrame(desenhar)
    }
    const iniciar = () => {
      cancelAnimationFrame(quadroId)
      quadroId = requestAnimationFrame(desenhar)
    }
    const terminar = () => v.readyState >= 2 && aplicarChave(contexto, v)
    v.addEventListener('play', iniciar)
    v.addEventListener('ended', terminar)
    v.play().catch(() => setFalhou(true))
    return () => {
      ativo = false
      cancelAnimationFrame(quadroId)
      v.removeEventListener('play', iniciar)
      v.removeEventListener('ended', terminar)
    }
  }, [estatico])

  return (
    <>
      <canvas
        ref={canvas}
        width={LARGURA}
        height={ALTURA}
        role="img"
        aria-label="Cactus Digital — a peça que faltava no seu negócio"
        style={{ width: '100%', maxWidth: largura, aspectRatio: '16 / 9', display: 'block' }}
      />
      {!estatico && (
        <video
          ref={video}
          muted
          playsInline
          preload="auto"
          onError={() => setFalhou(true)}
          style={{ display: 'none' }}
        >
          <source src="/abertura.mp4" type="video/mp4" />
        </video>
      )}
    </>
  )
}
