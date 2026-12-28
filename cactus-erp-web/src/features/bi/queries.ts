import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { buscarPainelVendas, definirMetaVenda, buscarFaturamento, buscarFaturamentoDimensao,
  buscarMargemDiaria,
  buscarComparativoFiliais, executarEtl, listarComprasFornecedor, listarCurvaAbc, listarDepositosAtivos, listarEstoqueValor } from './api'
import type { ComprasFornecedorFiltro, CurvaAbcFiltro, DimensaoFaturamento, FaturamentoDimensaoFiltro, EstoqueValorFiltro, EtlExecucaoRequest, FaturamentoFiltro } from './types'

export function useEstoqueValor(filtro: EstoqueValorFiltro, pagina: number, tamanho = 10) {
  return useQuery({
    queryKey: ['bi-estoque-valor', filtro, pagina, tamanho],
    queryFn: () => listarEstoqueValor(filtro, pagina, tamanho),
    placeholderData: (dadosAnteriores) => dadosAnteriores,
  })
}

export function useCurvaAbc(filtro: CurvaAbcFiltro, pagina: number, tamanho = 10) {
  return useQuery({
    queryKey: ['bi-curva-abc', filtro, pagina, tamanho],
    queryFn: () => listarCurvaAbc(filtro, pagina, tamanho),
    placeholderData: (dadosAnteriores) => dadosAnteriores,
  })
}

export function useComprasFornecedor(filtro: ComprasFornecedorFiltro, pagina: number, tamanho = 10) {
  return useQuery({
    queryKey: ['bi-compras-fornecedor', filtro, pagina, tamanho],
    queryFn: () => listarComprasFornecedor(filtro, pagina, tamanho),
    placeholderData: (dadosAnteriores) => dadosAnteriores,
  })
}

export function useFaturamento(filtro: FaturamentoFiltro | undefined) {
  return useQuery({
    queryKey: ['bi-faturamento', filtro],
    queryFn: () => buscarFaturamento(filtro as FaturamentoFiltro),
    enabled: filtro !== undefined,
    placeholderData: (dadosAnteriores) => dadosAnteriores,
  })
}

export function useMargemDiaria(filtro: FaturamentoFiltro) {
  return useQuery({ queryKey: ['bi-faturamento', 'margem', filtro], queryFn: () => buscarMargemDiaria(filtro), retry: false })
}

export function useComparativoFiliais(dataInicio: string, dataFim: string) {
  return useQuery({
    queryKey: ['bi-faturamento', 'filiais', dataInicio, dataFim],
    queryFn: () => buscarComparativoFiliais(dataInicio, dataFim),
    retry: false,
  })
}

export function useFaturamentoDimensao(dimensao: DimensaoFaturamento, filtro: FaturamentoDimensaoFiltro, pagina: number, tamanho = 10) {
  return useQuery({
    queryKey: ['bi-faturamento-dimensao', dimensao, filtro, pagina, tamanho],
    queryFn: () => buscarFaturamentoDimensao(dimensao, filtro, pagina, tamanho),
    placeholderData: (dadosAnteriores) => dadosAnteriores,
  })
}

/** Invalida os 4 indicadores — o ETL recalcula tudo junto (dimensões antes de fatos, ver `EtlService`). */
export function useExecutarEtl() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (request: EtlExecucaoRequest) => executarEtl(request),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['bi-estoque-valor'] })
      queryClient.invalidateQueries({ queryKey: ['bi-curva-abc'] })
      queryClient.invalidateQueries({ queryKey: ['bi-compras-fornecedor'] })
      queryClient.invalidateQueries({ queryKey: ['bi-faturamento'] })
      queryClient.invalidateQueries({ queryKey: ['bi-faturamento-dimensao'] })
    },
  })
}

export function useDepositosAtivos(empresaId: number | undefined) {
  return useQuery({
    queryKey: ['bi-depositos-ativos', empresaId ?? -1],
    queryFn: () => listarDepositosAtivos(empresaId as number),
    enabled: empresaId !== undefined,
  })
}

export function usePainelVendas(empresaId: number | undefined) {
  return useQuery({
    queryKey: ['bi-painel-vendas', empresaId ?? -1],
    queryFn: () => buscarPainelVendas(empresaId as number),
    enabled: empresaId !== undefined,
  })
}

export function useDefinirMetaVenda() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (m: { empresaId: number; mes: string; valor: number }) => definirMetaVenda(m.empresaId, m.mes, m.valor),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['bi-painel-vendas'] }),
  })
}
