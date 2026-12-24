import { moeda } from '@shared/format/moeda'
import { svgCodigoBarras } from './codigoBarras'

export interface Etiqueta {
  nome: string
  codigo: string
  preco?: number
  lote?: string
  /** ISO (AAAA-MM-DD) */
  validade?: string
  quantidade: number
}

interface Formato {
  rotulo: string
  pagina: string
  margem: string
  colunas: number
  largura: number
  altura: number
  vaoColuna: number
  porFolha: number
  fonte: number
}

export const FORMATOS = {
  a4_24: { rotulo: 'A4 — 24 por folha (70×37 mm)', pagina: 'A4', margem: '0', colunas: 3, largura: 70, altura: 37, vaoColuna: 0, porFolha: 24, fonte: 8 },
  a4_65: { rotulo: 'A4 — 65 por folha (38×21 mm)', pagina: 'A4', margem: '10.7mm 0 0 4.75mm', colunas: 5, largura: 38.1, altura: 21.2, vaoColuna: 2.5, porFolha: 65, fonte: 5.5 },
  bobina_50x30: { rotulo: 'Bobina 50×30 mm', pagina: '50mm 30mm', margem: '0', colunas: 1, largura: 50, altura: 30, vaoColuna: 0, porFolha: 1, fonte: 7 },
  bobina_40x25: { rotulo: 'Bobina 40×25 mm', pagina: '40mm 25mm', margem: '0', colunas: 1, largura: 40, altura: 25, vaoColuna: 0, porFolha: 1, fonte: 6 },
} satisfies Record<string, Formato>

export type FormatoEtiqueta = keyof typeof FORMATOS

const escapar = (texto: string) => texto.replace(/[&<>"]/g, (c) => `&#${c.charCodeAt(0)};`)
const dataBr = (iso: string) => iso.slice(0, 10).split('-').reverse().join('/')

export function htmlEtiquetas(etiquetas: Etiqueta[], formato: FormatoEtiqueta): string {
  const f: Formato = FORMATOS[formato]
  const todas = etiquetas.flatMap((e) => {
    const extra = [e.lote && `Lote ${escapar(e.lote)}`, e.validade && `Val. ${dataBr(e.validade)}`].filter(Boolean).join(' · ')
    const html =
      `<div class="e"><div class="n">${escapar(e.nome)}</div>` +
      (e.preco != null ? `<div class="p">${moeda(e.preco)}</div>` : '') +
      `${svgCodigoBarras(e.codigo)}<div>${escapar(e.codigo)}</div>` +
      (extra ? `<div>${extra}</div>` : '') +
      '</div>'
    return Array<string>(e.quantidade).fill(html)
  })
  const folhas: string[] = []
  for (let i = 0; i < todas.length; i += f.porFolha) folhas.push(`<section>${todas.slice(i, i + f.porFolha).join('')}</section>`)

  return `<!doctype html><html><head><meta charset="utf-8"><title>Etiquetas</title><style>
@page{size:${f.pagina};margin:0}
*{box-sizing:border-box;margin:0}
body{font-family:Arial,sans-serif;font-size:${f.fonte}pt;line-height:1.15}
section{display:grid;grid-template-columns:repeat(${f.colunas},${f.largura}mm);grid-auto-rows:${f.altura}mm;column-gap:${f.vaoColuna}mm;padding:${f.margem};break-after:page}
section:last-child{break-after:auto}
.e{display:flex;flex-direction:column;align-items:center;text-align:center;overflow:hidden;padding:1mm 2mm;white-space:nowrap}
.n{width:100%;overflow:hidden;text-overflow:ellipsis;font-weight:bold}
.p{font-size:1.6em;font-weight:bold}
svg{flex:1;min-height:0;width:100%}
</style></head><body>${folhas.join('')}</body></html>`
}

/** Imprime por um iframe oculto (sem pop-up bloqueado nem CSS do app). */
export function imprimirHtml(html: string) {
  document.getElementById('impressao-etiquetas')?.remove()
  const quadro = document.createElement('iframe')
  quadro.id = 'impressao-etiquetas'
  quadro.style.cssText = 'position:fixed;width:0;height:0;border:0'
  quadro.onload = () => quadro.contentWindow?.print()
  quadro.srcdoc = html
  document.body.appendChild(quadro)
}
