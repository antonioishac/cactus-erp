import dayjs from 'dayjs'
import type { EstoqueParado, SugestaoReposicao } from '@features/estoque/insights'
import type { TituloEmAbertoResponse } from '@features/financeiro/types'
import { reais } from './resumo'

export interface AlertaItem {
  chave: number
  titulo: string
  detalhe?: string
  valor: string
}

export interface Alerta {
  chave: string
  titulo: string
  grave: boolean
  itens: AlertaItem[]
}

interface Fontes {
  hoje: string
  pagar?: TituloEmAbertoResponse[]
  receber?: TituloEmAbertoResponse[]
  reposicao?: SugestaoReposicao[]
  parados?: EstoqueParado[]
}

const soma = (titulos: TituloEmAbertoResponse[]) => reais(titulos.reduce((s, t) => s + t.valorSaldo, 0))

const itemTitulo = (t: TituloEmAbertoResponse): AlertaItem => ({
  chave: t.tituloId,
  titulo: t.descricao ?? t.numeroDocumento ?? `Título #${t.tituloId}`,
  detalhe: `Vence ${dayjs(t.dataVencimento).format('DD/MM/YYYY')}`,
  valor: reais(t.valorSaldo),
})

/** Regras fixas e explicáveis; o mais grave primeiro e cada uma só aparece se tiver itens. */
export function montarAlertas({ hoje, pagar = [], receber = [], reposicao = [], parados = [] }: Fontes): Alerta[] {
  const pagarHoje = pagar.filter((t) => t.dataVencimento === hoje)
  const pagarVencidos = pagar.filter((t) => t.dataVencimento < hoje)
  const receberVencidos = receber.filter((t) => t.dataVencimento < hoje)
  const acabando = reposicao.filter((r) => r.urgencia === 'REPOR_AGORA')
  const valorParado = parados.reduce((s, p) => s + p.valorImobilizado, 0)

  return [
    { chave: 'pagar-vencidos', titulo: `Contas a pagar vencidas: ${soma(pagarVencidos)}`, grave: true, itens: pagarVencidos.map(itemTitulo) },
    { chave: 'pagar-hoje', titulo: `A pagar hoje: ${soma(pagarHoje)}`, grave: true, itens: pagarHoje.map(itemTitulo) },
    {
      chave: 'reposicao',
      titulo: `Produtos acabando: ${acabando.length}`,
      grave: true,
      itens: acabando.map((r) => ({
        chave: r.produtoId,
        titulo: r.produtoNome,
        detalhe:
          `Dura ${r.diasCobertura.toLocaleString('pt-BR')} dia(s)` +
          (r.emPedido ? ` · já pedido ${r.emPedido.toLocaleString('pt-BR')}` : '') +
          (r.previsao ? ` para ${dayjs(r.previsao).format('DD/MM')}` : ''),
        valor: r.quantidadeSugerida > 0 ? `comprar ${r.quantidadeSugerida.toLocaleString('pt-BR')}` : 'aguardar entrega',
      })),
    },
    { chave: 'receber-vencidos', titulo: `A receber vencido: ${soma(receberVencidos)}`, grave: false, itens: receberVencidos.map(itemTitulo) },
    {
      chave: 'parados',
      titulo: `Estoque parado há 60 dias: ${reais(valorParado)}`,
      grave: false,
      itens: parados.map((p) => ({ chave: p.produtoId, titulo: p.produtoNome, valor: reais(p.valorImobilizado) })),
    },
  ].filter((a) => a.itens.length > 0)
}
