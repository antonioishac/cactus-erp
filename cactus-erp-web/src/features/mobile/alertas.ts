import dayjs from 'dayjs'
import type { EstoqueParado, SugestaoReposicao } from '@features/estoque/insights'
import type { TituloEmAbertoResponse } from '@features/financeiro/types'
import type { NotaFiscalEletronicaResponse } from '@features/fiscal/types'
import { TIPO_REGISTRO_LABEL, type RegistroSincronizacaoResponse } from '@features/sincronizacao/types'
import { duasCasas } from '@shared/format/moeda'
import { reais } from './resumo'

export interface AlertaItem {
  chave: number
  titulo: string
  detalhe?: string
  valor: string
  /** Só quando `chave` é a posição na lista: o que distingue o item de um dia para o outro. */
  identidade?: string
}

export interface Alerta {
  chave: string
  titulo: string
  grave: boolean
  itens: AlertaItem[]
}

export interface AnomaliaOperador {
  pdvDispositivoId: string | null
  pdvOperadorId: number
  tipo: 'CANCELAMENTO' | 'DESCONTO'
  percentualOperador: number
  percentualDemais: number
  vendas: number
  canceladas: number
}

export interface FaltaCaixa {
  id: number
  contaNome: string
  dataMovimento: string
  valor: number
}

export interface EstoqueNegativo {
  produtoId: number
  produtoNome: string
  depositoNome: string
  quantidade: number
}

export interface PrecoForaDoPadrao {
  itemId: number
  produtoNome: string
  pdvOperadorId: number | null
  precoPraticado: number
  precoMedio: number
}

export interface DocumentoVencendo {
  id: number
  nome: string
  tipoDocumentoNome: string
  dataFimVigencia: string
}

interface Fontes {
  documentos?: DocumentoVencendo[]
  precos?: PrecoForaDoPadrao[]
  faltas?: FaltaCaixa[]
  negativos?: EstoqueNegativo[]
  anomalias?: AnomaliaOperador[]
  hoje: string
  pagar?: TituloEmAbertoResponse[]
  receber?: TituloEmAbertoResponse[]
  reposicao?: SugestaoReposicao[]
  parados?: EstoqueParado[]
  rejeitadas?: NotaFiscalEletronicaResponse[]
  syncErro?: RegistroSincronizacaoResponse[]
  syncPendentes?: RegistroSincronizacaoResponse[]
  /** Instante atual, para saber há quanto tempo um registro espera. */
  agora?: string
  diasParado?: number
}

const soma = (titulos: TituloEmAbertoResponse[]) => reais(titulos.reduce((s, t) => s + t.valorSaldo, 0))

const itemTitulo = (t: TituloEmAbertoResponse): AlertaItem => ({
  chave: t.tituloId,
  titulo: t.descricao ?? t.numeroDocumento ?? `Título #${t.tituloId}`,
  detalhe: `Vence ${dayjs(t.dataVencimento).format('DD/MM/YYYY')}`,
  valor: reais(t.valorSaldo),
})

const itemSync = (r: RegistroSincronizacaoResponse): AlertaItem => ({
  chave: r.id,
  titulo: `${TIPO_REGISTRO_LABEL[r.tipoRegistro]} · loja ${r.lojaId}`,
  detalhe: r.motivoErro ?? `Recebido ${dayjs(r.dataCriacao).format('DD/MM HH:mm')}`,
  valor: r.dispositivoId,
})

/** Regras fixas e explicáveis; o mais grave primeiro e cada uma só aparece se tiver itens. */
export function montarAlertas({ hoje, pagar = [], receber = [], reposicao = [], parados = [],
  rejeitadas = [], syncErro = [], syncPendentes = [], anomalias = [], faltas = [], negativos = [], precos = [], documentos = [], agora, diasParado = 60 }: Fontes): Alerta[] {
  // Rejeição antiga normalmente já foi resolvida com outra nota; só a última semana pede ação.
  const rejeitadasRecentes = rejeitadas.filter((n) => !n.dataEmissao || dayjs(hoje).diff(n.dataEmissao, 'day') <= 7)
  const filaParada = syncPendentes.filter((r) => agora && dayjs(agora).diff(r.dataCriacao, 'minute') >= 60)
  const pagarHoje = pagar.filter((t) => t.dataVencimento === hoje)
  const pagarVencidos = pagar.filter((t) => t.dataVencimento < hoje)
  const receberVencidos = receber.filter((t) => t.dataVencimento < hoje)
  const acabando = reposicao.filter((r) => r.urgencia === 'REPOR_AGORA')
  const valorParado = parados.reduce((s, p) => s + (p.valorImobilizado ?? 0), 0)

  return [
    {
      chave: 'nfe-rejeitada',
      titulo: `NF-e rejeitadas: ${rejeitadasRecentes.length}`,
      grave: true,
      itens: rejeitadasRecentes.map((n) => ({
        chave: n.id,
        titulo: n.numero ? `NF-e nº ${n.numero}` : `Venda #${n.vendaId}`,
        detalhe: n.mensagemSefaz,
        valor: reais(n.valorTotal),
      })),
    },
    {
      chave: 'sync-erro',
      titulo: `Registros do PDV com erro: ${syncErro.length}`,
      grave: true,
      itens: syncErro.map(itemSync),
    },
    {
      chave: 'sync-parada',
      titulo: `PDV: fila parada há mais de 1 hora (${filaParada.length})`,
      grave: true,
      itens: filaParada.map(itemSync),
    },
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
    {
      chave: 'faltas-caixa',
      titulo: `Faltas de caixa (30 dias): ${reais(faltas.reduce((s, f) => s + f.valor, 0))}`,
      grave: false,
      itens: faltas.map((f) => ({
        chave: f.id,
        titulo: f.contaNome,
        detalhe: dayjs(f.dataMovimento).format('DD/MM/YYYY'),
        valor: reais(f.valor),
      })),
    },
    {
      chave: 'estoque-negativo',
      titulo: `Saldos negativos: ${negativos.length}`,
      grave: false,
      itens: negativos.map((n, indice) => ({
        chave: indice,
        titulo: n.produtoNome,
        detalhe: n.depositoNome,
        identidade: n.depositoNome,
        valor: n.quantidade.toLocaleString('pt-BR'),
      })),
    },
    {
      chave: 'operadores',
      titulo: `Operadores fora do padrão (30 dias): ${anomalias.length}`,
      grave: false,
      itens: anomalias.map((o, indice) => ({
        chave: indice,
        identidade: o.tipo,
        titulo: `Operador #${o.pdvOperadorId}${o.pdvDispositivoId ? ` · ${o.pdvDispositivoId}` : ''}`,
        detalhe:
          (o.tipo === 'CANCELAMENTO' ? `${o.canceladas} cancelamentos em ${o.vendas} vendas` : `Desconto em ${o.vendas} vendas`) +
          ` · demais: ${duasCasas(o.percentualDemais)}%`,
        valor: `${duasCasas(o.percentualOperador)}%`,
      })),
    },
    {
      chave: 'precos',
      titulo: `Vendas bem abaixo do preço médio (30 dias): ${precos.length}`,
      grave: false,
      itens: precos.map((p) => ({
        chave: p.itemId,
        titulo: p.produtoNome,
        detalhe: `Média ${reais(p.precoMedio)}${p.pdvOperadorId ? ` · operador #${p.pdvOperadorId}` : ''}`,
        valor: reais(p.precoPraticado),
      })),
    },
    {
      chave: 'documentos-vencimento',
      titulo: `Documentos vencidos ou vencendo em 30 dias: ${documentos.length}`,
      grave: documentos.some((d) => d.dataFimVigencia < hoje),
      itens: documentos.map((d) => ({
        chave: d.id,
        titulo: d.nome,
        detalhe: d.tipoDocumentoNome,
        valor: `${d.dataFimVigencia < hoje ? 'venceu' : 'vence'} ${dayjs(d.dataFimVigencia).format('DD/MM/YYYY')}`,
      })),
    },
    { chave: 'receber-vencidos', titulo: `A receber vencido: ${soma(receberVencidos)}`, grave: false, itens: receberVencidos.map(itemTitulo) },
    {
      chave: 'parados',
      titulo: parados.some((p) => p.valorImobilizado === null)
        ? `Estoque parado há ${diasParado} dias: ${parados.length} produto(s)`
        : `Estoque parado há ${diasParado} dias: ${reais(valorParado)}`,
      grave: false,
      itens: parados.map((p) => ({ chave: p.produtoId, titulo: p.produtoNome, valor: p.valorImobilizado === null ? '—' : reais(p.valorImobilizado) })),
    },
  ].filter((a) => a.itens.length > 0)
}
