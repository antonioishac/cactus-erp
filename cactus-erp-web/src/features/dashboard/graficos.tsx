import { useId, useState } from 'react'
import { theme } from 'antd'

import { PALETA, abreviar } from './paleta'

/** "VALE ALIMENTACAO" (caixa-alta do cadastro) vira "Vale alimentacao"; texto já misto passa como veio. */
const rotuloLegivel = (nome: string) =>
  nome === nome.toUpperCase() && /[A-Z]{3}/.test(nome) ? nome.charAt(0) + nome.slice(1).toLowerCase() : nome

const corDaFatia = (i: number) => PALETA[i % PALETA.length] ?? '#047857'

export interface Serie {
  nome: string
  cor: string
}
export interface PontoSerie {
  rotulo: string
  valores: number[]
}

/** Áreas empilhadas com grade, eixo de datas e dica ao passar o mouse. Sem dependência externa. */
export function GraficoArea({
  pontos,
  series,
  formato,
  altura = 260,
}: {
  pontos: PontoSerie[]
  series: Serie[]
  formato: (n: number) => string
  altura?: number
}) {
  const { token } = theme.useToken()
  const id = useId().replace(/:/g, '')
  const [ativo, setAtivo] = useState<number | null>(null)
  const L = 720
  const m = { t: 12, r: 12, b: 26, l: 46 }
  const w = L - m.l - m.r
  const h = altura - m.t - m.b
  const totais = pontos.map((p) => p.valores.reduce((a, b) => a + b, 0))
  const max = Math.max(...totais, 1) * 1.1
  const x = (i: number) => m.l + (pontos.length <= 1 ? w / 2 : (i / (pontos.length - 1)) * w)
  const y = (v: number) => m.t + h - (v / max) * h

  // empilhamento: acumulado até cada série
  const acumulado = pontos.map((p) => {
    let soma = 0
    return p.valores.map((v) => (soma += v))
  })
  const ac = (i: number, k: number) => acumulado[i]?.[k] ?? 0
  const area = (k: number) => {
    const topo = pontos.map((_, i) => `${x(i)},${y(ac(i, k))}`)
    const base = pontos.map((_, i) => `${x(i)},${y(k === 0 ? 0 : ac(i, k - 1))}`).reverse()
    return `M${topo.join('L')}L${base.join('L')}Z`
  }
  const linha = (k: number) => `M${pontos.map((_, i) => `${x(i)},${y(ac(i, k))}`).join('L')}`
  const passo = Math.max(1, Math.ceil(pontos.length / 7))

  return (
    <div style={{ position: 'relative' }}>
      <svg
        viewBox={`0 0 ${L} ${altura}`}
        width="100%"
        role="img"
        aria-label="Faturamento diário"
        onMouseLeave={() => setAtivo(null)}
        onMouseMove={(e) => {
          const r = e.currentTarget.getBoundingClientRect()
          const px = ((e.clientX - r.left) / r.width) * L
          const i = Math.round(((px - m.l) / w) * (pontos.length - 1))
          setAtivo(Math.min(pontos.length - 1, Math.max(0, i)))
        }}
      >
        <defs>
          {series.map((s, k) => (
            <linearGradient key={s.nome} id={`${id}-g${k}`} x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" stopColor={s.cor} stopOpacity={0.55} />
              <stop offset="100%" stopColor={s.cor} stopOpacity={0.08} />
            </linearGradient>
          ))}
        </defs>
        {[0, 0.25, 0.5, 0.75, 1].map((f) => (
          <g key={f}>
            <line x1={m.l} x2={L - m.r} y1={y(max * f)} y2={y(max * f)} stroke={token.colorBorderSecondary} strokeDasharray="3 4" />
            <text x={m.l - 8} y={y(max * f) + 4} textAnchor="end" fontSize="10.5" fill={token.colorTextTertiary}>
              {abreviar(max * f)}
            </text>
          </g>
        ))}
        {pontos.map((p, i) =>
          i % passo === 0 ? (
            <text key={p.rotulo} x={x(i)} y={altura - 7} textAnchor="middle" fontSize="10.5" fill={token.colorTextTertiary}>
              {p.rotulo}
            </text>
          ) : null,
        )}
        {series.map((s, k) => (
          <g key={s.nome}>
            <path d={area(k)} fill={`url(#${id}-g${k})`} />
            <path d={linha(k)} fill="none" stroke={s.cor} strokeWidth={2} strokeLinejoin="round" />
          </g>
        ))}
        {ativo !== null && (
          <g>
            <line x1={x(ativo)} x2={x(ativo)} y1={m.t} y2={m.t + h} stroke={token.colorTextTertiary} strokeDasharray="2 3" />
            {series.map((s, k) => (
              <circle key={s.nome} cx={x(ativo)} cy={y(ac(ativo, k))} r={4} fill={s.cor} stroke={token.colorBgContainer} strokeWidth={2} />
            ))}
          </g>
        )}
      </svg>
      {ativo !== null && (
        <div
          style={{
            position: 'absolute',
            top: 4,
            left: `${Math.min(70, Math.max(2, (x(ativo) / L) * 100 + 2))}%`,
            background: token.colorBgElevated,
            border: `1px solid ${token.colorBorderSecondary}`,
            borderRadius: 8,
            padding: '6px 10px',
            fontSize: 12,
            boxShadow: token.boxShadowSecondary,
            pointerEvents: 'none',
            whiteSpace: 'nowrap',
          }}
        >
          <strong>{pontos[ativo]?.rotulo}</strong>
          {series.map((s, k) => (
            <div key={s.nome}>
              <span style={{ color: s.cor }}>●</span> {s.nome}: {formato(pontos[ativo]?.valores[k] ?? 0)}
            </div>
          ))}
        </div>
      )}
    </div>
  )
}

export interface FatiaRosca {
  nome: string
  valor: number
}

/** Rosca com total no centro e legenda com percentuais. */
export function GraficoRosca({ fatias, formato, rotuloCentro }: { fatias: FatiaRosca[]; formato: (n: number) => string; rotuloCentro: string }) {
  const { token } = theme.useToken()
  const total = fatias.reduce((s, f) => s + f.valor, 0)
  const r = 54
  const c = 2 * Math.PI * r
  let acc = 0
  return (
    <div style={{ display: 'flex', gap: 16, alignItems: 'center', flexWrap: 'wrap', justifyContent: 'center' }}>
      <svg viewBox="0 0 140 140" width={150} height={150} role="img" aria-label={rotuloCentro}>
        <circle cx={70} cy={70} r={r} fill="none" stroke={token.colorFillSecondary} strokeWidth={16} />
        {total > 0 &&
          fatias.map((f, i) => {
            const len = (f.valor / total) * c
            const el = (
              <circle
                key={f.nome}
                cx={70}
                cy={70}
                r={r}
                fill="none"
                stroke={corDaFatia(i)}
                strokeWidth={16}
                strokeDasharray={`${Math.max(len - 1.5, 0)} ${c}`}
                strokeDashoffset={-acc}
                transform="rotate(-90 70 70)"
              />
            )
            acc += len
            return el
          })}
        <text x={70} y={66} textAnchor="middle" fontSize="11" fill={token.colorTextTertiary}>
          {rotuloCentro}
        </text>
        <text x={70} y={84} textAnchor="middle" fontSize="15" fontWeight={700} fill={token.colorText}>
          {abreviar(total)}
        </text>
      </svg>
      <div style={{ flex: 1, minWidth: 130, fontSize: 13 }}>
        {fatias.map((f, i) => (
          <div key={f.nome} style={{ display: 'flex', justifyContent: 'space-between', gap: 8, padding: '2px 0' }}>
            <span style={{ minWidth: 0 }}>
              <span style={{ color: corDaFatia(i) }} aria-hidden>
                ●
              </span>{' '}
              {rotuloLegivel(f.nome)}
            </span>
            <span style={{ color: token.colorTextSecondary }} title={formato(f.valor)}>
              {total > 0 ? Math.round((f.valor / total) * 100) : 0}%
            </span>
          </div>
        ))}
      </div>
    </div>
  )
}

export interface ItemBarra {
  nome: string
  valor: number
}

/** Ranking em barras horizontais, a maior ocupa a largura toda. */
export function GraficoBarras({ itens, formato, cor = '#047857', numerar = true }: { itens: ItemBarra[]; formato: (n: number) => string; cor?: string; numerar?: boolean }) {
  const { token } = theme.useToken()
  const max = Math.max(...itens.map((i) => i.valor), 1)
  return (
    <div style={{ display: 'grid', gap: 10 }}>
      {itens.map((i, k) => (
        <div key={`${i.nome}-${k}`}>
          <div style={{ display: 'flex', justifyContent: 'space-between', gap: 8, fontSize: 12.5 }}>
            <span style={{ overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }} title={i.nome}>
              {numerar ? `${k + 1}. ` : ''}{i.nome}
            </span>
            <strong style={{ whiteSpace: 'nowrap' }}>{formato(i.valor)}</strong>
          </div>
          <div style={{ background: token.colorFillSecondary, borderRadius: 6, height: 8, marginTop: 3 }}>
            <div style={{ width: `${(i.valor / max) * 100}%`, height: 8, borderRadius: 6, background: `linear-gradient(90deg, ${cor}, ${cor}B3)` }} />
          </div>
        </div>
      ))}
    </div>
  )
}

/** Mini-linha para dentro dos indicadores. */
export function Sparkline({ valores, cor = '#10B981' }: { valores: number[]; cor?: string }) {
  const id = useId().replace(/:/g, '')
  if (valores.length < 2) return null
  const max = Math.max(...valores, 1)
  const w = 96
  const h = 32
  const d = valores.map((v, i) => `${(i / (valores.length - 1)) * w},${h - 3 - (v / max) * (h - 6)}`).join('L')
  return (
    <svg viewBox={`0 0 ${w} ${h}`} width={w} height={h} aria-hidden style={{ flexShrink: 0 }}>
      <defs>
        <linearGradient id={id} x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor={cor} stopOpacity={0.35} />
          <stop offset="100%" stopColor={cor} stopOpacity={0} />
        </linearGradient>
      </defs>
      <path d={`M0,${h}L${d}L${w},${h}Z`} fill={`url(#${id})`} />
      <path d={`M${d}`} fill="none" stroke={cor} strokeWidth={1.8} strokeLinejoin="round" />
    </svg>
  )
}

/** Barra única dividida em partes (ex.: Curva ABC). */
export function BarraSegmentada({ partes }: { partes: { nome: string; valor: number; cor: string }[] }) {
  const { token } = theme.useToken()
  const total = partes.reduce((s, p) => s + p.valor, 0)
  return (
    <div>
      <div style={{ display: 'flex', height: 14, borderRadius: 8, overflow: 'hidden', background: token.colorFillSecondary }}>
        {partes.map((p) => (
          <div key={p.nome} style={{ width: `${total ? (p.valor / total) * 100 : 0}%`, background: p.cor }} title={`${p.nome}: ${p.valor}`} />
        ))}
      </div>
      <div style={{ display: 'flex', gap: 14, marginTop: 8, fontSize: 12.5, flexWrap: 'wrap' }}>
        {partes.map((p) => (
          <span key={p.nome}>
            <span style={{ color: p.cor }}>●</span> {p.nome}: <strong>{p.valor}</strong>
          </span>
        ))}
      </div>
    </div>
  )
}
