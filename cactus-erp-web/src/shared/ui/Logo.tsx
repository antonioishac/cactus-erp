import type { CSSProperties } from 'react'

interface LogoProps {
  /** `horizontal` = símbolo + "cactus DIGITAL"; `simbolo` = só as setas. */
  variante?: 'horizontal' | 'simbolo'
  /** `negativo` para fundo escuro, `positivo` para fundo claro. */
  fundo?: 'escuro' | 'claro'
  /** Altura em px (a largura acompanha a proporção do arquivo). */
  altura?: number
  style?: CSSProperties
}

/** Logo oficial da Cactus Digital (SVG em `public/`, nítido em qualquer tamanho). */
export default function Logo({
  variante = 'horizontal',
  fundo = 'claro',
  altura = 40,
  style,
}: LogoProps) {
  const tom = fundo === 'escuro' ? 'negativo' : 'positivo'
  return (
    <img
      src={`/logo-${variante}-${tom}.svg`}
      alt="Cactus Digital"
      height={altura}
      style={{ height: altura, width: 'auto', display: 'block', ...style }}
    />
  )
}
