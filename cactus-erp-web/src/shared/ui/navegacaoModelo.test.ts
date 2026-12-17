import { describe, expect, it } from 'vitest'
import {
  agruparSecoes,
  buscarTelas,
  normalizar,
  repartirFilhos,
  telasDe,
  trilha,
  type NavModulo,
} from './navegacaoModelo'

const filhos = [
  { key: 'financeiro-conciliacao', label: 'Conciliação Bancária', path: '/financeiro/conciliacao', requiredAuthorities: [] },
  { key: 'financeiro-contas-receber', label: 'Contas a Receber', path: '/financeiro/contas-receber', requiredAuthorities: [] },
  { key: 'financeiro-novo', label: 'Novo', path: '/financeiro/novo', requiredAuthorities: [] },
]
const modulos: NavModulo[] = [
  { key: 'financeiro', label: 'Financeiro', path: '/financeiro', requiredAuthorities: [], children: filhos },
  { key: 'outro', label: 'Outro', path: '/outro', requiredAuthorities: [] },
]

describe('navegacaoModelo', () => {
  it('normaliza acento e caixa', () => expect(normalizar('  Conciliação ')).toBe('conciliacao'))

  it('busca sem acento, em qualquer ordem, título antes de módulo', () => {
    const telas = telasDe(modulos)
    expect(buscarTelas(telas, 'conciliacao')[0]?.path).toBe('/financeiro/conciliacao')
    expect(buscarTelas(telas, 'bancaria financeiro')).toHaveLength(1)
    expect(buscarTelas(telas, 'receber')[0]?.titulo).toBe('Contas a Receber')
    expect(buscarTelas(telas, '   ')).toEqual([])
  })

  it('trilha usa o caminho mais específico', () => {
    expect(trilha(modulos, '/financeiro/conciliacao/5')).toEqual(['Financeiro', 'Conciliação Bancária'])
    expect(trilha(modulos, '/outro')).toEqual(['Outro'])
    expect(trilha(modulos, '/nada')).toEqual([])
  })

  it('agrupa módulos em seções e manda o resto para Outros', () => {
    const secoes = agruparSecoes([{ key: 'financeiro' }, { key: 'estoque' }, { key: 'desconhecido' }])
    expect(secoes.map((s) => s.titulo)).toEqual(['Suprimentos', 'Financeiro e fiscal', 'Outros'])
  })

  it('reparte filhos em subgrupos e deixa os sem grupo soltos no topo', () => {
    const partes = repartirFilhos('financeiro', filhos)
    expect(partes.map((p) => p.titulo)).toEqual([undefined, 'Contas', 'Conciliação e cartões'])
    expect(partes[0]?.filhos.map((f) => f.key)).toEqual(['financeiro-novo'])
    expect(repartirFilhos('crm', [{ key: 'x' }])).toEqual([{ filhos: [{ key: 'x' }] }])
  })
})
