import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { buscarDfeControle, consultarDfeNovos, listarDfeDocumentos, manifestarDfe } from './dfeApi'
import type { ManifestarDfeRequest, SituacaoManifestacaoDfe } from './dfeTypes'

const QUERY_KEY_DFE_DOCUMENTOS = ['fiscal-dfe-documentos'] as const
const QUERY_KEY_DFE_CONTROLE = ['fiscal-dfe-controle'] as const

export function useDfeDocumentos(
  empresaId: number | undefined,
  pagina: number,
  tamanho = 10,
  situacaoManifestacao?: SituacaoManifestacaoDfe,
  busca?: string,
) {
  return useQuery({
    queryKey: [...QUERY_KEY_DFE_DOCUMENTOS, empresaId, pagina, tamanho, situacaoManifestacao ?? null, busca ?? null],
    queryFn: () => listarDfeDocumentos(empresaId as number, pagina, tamanho, situacaoManifestacao, busca),
    enabled: empresaId != null,
    placeholderData: (dadosAnteriores) => dadosAnteriores,
  })
}

export function useDfeControle(empresaId: number | undefined) {
  return useQuery({
    queryKey: [...QUERY_KEY_DFE_CONTROLE, empresaId],
    queryFn: () => buscarDfeControle(empresaId as number),
    enabled: empresaId != null,
  })
}

export function useConsultarDfeNovos() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (empresaId: number) => consultarDfeNovos(empresaId),
    // Mesmo quando a SEFAZ responde 429/erro o controle pode ter mudado: sempre recarrega.
    onSettled: () => {
      queryClient.invalidateQueries({ queryKey: QUERY_KEY_DFE_DOCUMENTOS })
      queryClient.invalidateQueries({ queryKey: QUERY_KEY_DFE_CONTROLE })
    },
  })
}

export function useManifestarDfe() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ documentoId, request }: { documentoId: number; request: ManifestarDfeRequest }) => manifestarDfe(documentoId, request),
    onSettled: () => queryClient.invalidateQueries({ queryKey: QUERY_KEY_DFE_DOCUMENTOS }),
  })
}
