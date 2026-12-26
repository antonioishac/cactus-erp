import { svgCodigoBarras } from './codigoBarras'

export interface Rotulagem {
  unidadeBase: 'G' | 'ML'
  porcao: number
  medidaCaseira?: string
  porcoesEmbalagem?: string
  valorEnergetico?: number
  carboidratos?: number
  acucaresTotais?: number
  acucaresAdicionados?: number
  proteinas?: number
  gordurasTotais?: number
  gordurasSaturadas?: number
  gordurasTrans?: number
  fibra?: number
  sodio?: number
  ingredientes?: string
  alergenicos?: string
  podeConter?: string
  contemGluten?: boolean
  contemLactose?: boolean
  conservacao?: string
  altoAcucar: boolean
  altoGorduraSaturada: boolean
  altoSodio: boolean
}

/**
 * Valores diários de referência (IN 75/2020, anexo II). Conferir com o responsável
 * técnico antes de usar em rótulo comercial (ver BACKLOG PRD-19).
 */
export const NUTRIENTES = [
  { campo: 'valorEnergetico', rotulo: 'Valor energético (kcal)', vd: 2000 },
  { campo: 'carboidratos', rotulo: 'Carboidratos (g)', vd: 300 },
  { campo: 'acucaresTotais', rotulo: 'Açúcares totais (g)', vd: null },
  { campo: 'acucaresAdicionados', rotulo: 'Açúcares adicionados (g)', vd: 50 },
  { campo: 'proteinas', rotulo: 'Proteínas (g)', vd: 50 },
  { campo: 'gordurasTotais', rotulo: 'Gorduras totais (g)', vd: 65 },
  { campo: 'gordurasSaturadas', rotulo: 'Gorduras saturadas (g)', vd: 20 },
  { campo: 'gordurasTrans', rotulo: 'Gorduras trans (g)', vd: 2 },
  { campo: 'fibra', rotulo: 'Fibras alimentares (g)', vd: 25 },
  { campo: 'sodio', rotulo: 'Sódio (mg)', vd: 2000 },
] as const

const escapar = (texto: string) => texto.replace(/[&<>"]/g, (c) => `&#${c.charCodeAt(0)};`)
const numero = (v: number) => v.toLocaleString('pt-BR', { maximumFractionDigits: 1 })

export interface DadosRotulo {
  nome: string
  codigo?: string
  lote?: string
  /** ISO (AAAA-MM-DD) */
  validade?: string
  quantidade: number
  larguraMm: number
  alturaMm: number
}

export function htmlRotulo(r: Rotulagem, d: DadosRotulo): string {
  const linhas = NUTRIENTES.map((n) => {
    const v = r[n.campo]
    if (v == null) return ''
    const porPorcao = (v * r.porcao) / 100
    const vd = n.vd ? `${Math.round((porPorcao / n.vd) * 100)}` : ''
    return `<tr><td>${n.rotulo}</td><td>${numero(v)}</td><td>${numero(porPorcao)}</td><td>${vd}</td></tr>`
  }).join('')
  const u = r.unidadeBase === 'ML' ? 'ml' : 'g'
  const altos = [r.altoAcucar && 'AÇÚCAR ADICIONADO', r.altoGorduraSaturada && 'GORDURA SATURADA', r.altoSodio && 'SÓDIO'].filter(Boolean)
  const alergia = [
    r.alergenicos && `ALÉRGICOS: CONTÉM ${r.alergenicos.toUpperCase()}.`,
    r.podeConter && `ALÉRGICOS: PODE CONTER ${r.podeConter.toUpperCase()}.`,
    r.contemGluten != null && (r.contemGluten ? 'CONTÉM GLÚTEN.' : 'NÃO CONTÉM GLÚTEN.'),
    r.contemLactose && 'CONTÉM LACTOSE.',
  ]
    .filter((t): t is string => Boolean(t))
    .map((t) => `<div class="a">${escapar(t)}</div>`)
    .join('')
  const validade = d.validade && `Val. ${d.validade.slice(0, 10).split('-').reverse().join('/')}`
  const lote = [d.lote && `Lote ${escapar(d.lote)}`, validade].filter(Boolean).join(' · ')

  const rotulo =
    `<section><h1>${escapar(d.nome)}</h1>` +
    (altos.length ? `<div class="f">ALTO EM ${altos.map((a) => `<b>${a}</b>`).join(' ')}</div>` : '') +
    `<table><caption>INFORMAÇÃO NUTRICIONAL</caption>` +
    (r.porcoesEmbalagem ? `<tr><td colspan="4">Porções por embalagem: ${escapar(r.porcoesEmbalagem)}</td></tr>` : '') +
    `<tr><td colspan="4">Porção: ${numero(r.porcao)} ${u}${r.medidaCaseira ? ` (${escapar(r.medidaCaseira)})` : ''}</td></tr>` +
    `<tr><th></th><th>100 ${u}</th><th>${numero(r.porcao)} ${u}</th><th>%VD*</th></tr>${linhas}` +
    `<tr><td colspan="4">*Percentual de valores diários fornecidos pela porção.</td></tr></table>` +
    (r.ingredientes ? `<div><b>Ingredientes:</b> ${escapar(r.ingredientes)}</div>` : '') +
    alergia +
    (r.conservacao ? `<div>${escapar(r.conservacao)}</div>` : '') +
    (lote ? `<div>${lote}</div>` : '') +
    (d.codigo ? `${svgCodigoBarras(d.codigo)}<div class="c">${escapar(d.codigo)}</div>` : '') +
    '</section>'

  return `<!doctype html><html><head><meta charset="utf-8"><title>Rótulo</title><style>
@page{size:${d.larguraMm}mm ${d.alturaMm}mm;margin:0}
*{box-sizing:border-box;margin:0}
body{font-family:Arial,Helvetica,sans-serif;font-size:6pt;line-height:1.2;background:#fff;color:#000}
section{width:${d.larguraMm}mm;height:${d.alturaMm}mm;overflow:hidden;padding:2mm;break-after:page}
section:last-child{break-after:auto}
h1{font-size:9pt}
table{width:100%;border-collapse:collapse;border:1px solid #000;margin:1mm 0}
caption{font-weight:bold;border:1px solid #000;border-bottom:0}
td,th{border-top:1px solid #000;padding:0 1mm;text-align:right}
td:first-child{text-align:left}
.f{border:2px solid #000;padding:1mm;margin-top:1mm;font-weight:bold}
.f b{background:#000;color:#fff;padding:0 1mm;margin-right:1mm;-webkit-print-color-adjust:exact;print-color-adjust:exact}
.a{font-weight:bold}
svg{width:100%;height:9mm}
.c{text-align:center}
</style></head><body>${rotulo.repeat(d.quantidade)}</body></html>`
}
