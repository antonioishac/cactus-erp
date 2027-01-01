import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { Situacao } from '@shared/domain/situacao'
import { lojaApi } from '@shared/api/httpClients'
import {
  baixarMensalidade,
  cancelarMensalidade,
  gerarMensalidades,
  listarMensalidades,
  alterarSituacaoCupom,
  buscarAnalytics,
  importarDoErp,
  listarAvaliacoes,
  moderarAvaliacao,
  buscarSituacaoErp,
  sincronizarErp,
  type VinculoEmLoteResponse,
  vincularClienteErp,
  vincularDepositoErp,
  vincularProdutoErp,
  aprovarDevolucao,
  concluirDevolucao,
  listarDevolucoes,
  recusarDevolucao,
  criarCupom,
  listarCupons,
  adicionarOpcaoAtributo,
  atualizarAtributo,
  atualizarCategoria,
  atualizarLoja,
  atualizarProduto,
  atualizarVariante,
  baixarImagem,
  baixarLogo,
  enviarLogo,
  excluirLogo,
  enviarImagem,
  excluirImagem,
  listarImagens,
  tornarImagemPrincipal,
  buscarLoja,
  buscarUsoPlano,
  buscarPedido,
  buscarProduto,
  cancelarAssinaturaLoja,
  cancelarPedido,
  confirmarPagamentoPedido,
  criarAtributo,
  criarCategoria,
  criarLoja,
  criarProduto,
  criarVariante,
  excluirAtributo,
  excluirCategoria,
  excluirOpcaoAtributo,
  excluirProduto,
  excluirVariante,
  listarAtributos,
  listarCategorias,
  listarLojas,
  listarPedidos,
  listarProdutos,
  listarTodasCategorias,
  listarTodasLojas,
  listarTodosAtributos,
  marcarPedidoEmSeparacao,
  marcarPedidoEntregue,
  marcarPedidoEnviado,
  reativarAssinaturaLoja,
} from './api'
import type {
  AtributoCategoriaOpcaoRequest,
  AtributoCategoriaRequest,
  CancelarPedidoRequest,
  CategoriaLojaRequest,
  CupomRequest,
  EnvioPedidoRequest,
  FormaReembolso,
  ModerarAvaliacaoRequest,
  SituacaoDevolucao,
  LojaRequest,
  PedidosFiltro,
  ProdutoLojaRequest,
  VarianteProdutoLojaRequest,
  SituacaoMensalidade,
} from './types'

const QUERY_KEY_LOJAS = ['lojas'] as const
const queryKeyLoja = (id: number) => ['lojas', id] as const
const QUERY_KEY_CATEGORIAS = ['categorias-loja'] as const
const QUERY_KEY_ATRIBUTOS = ['atributos-categoria'] as const
const QUERY_KEY_PRODUTOS = ['produtos-loja'] as const
const queryKeyProduto = (id: number) => ['produtos-loja', id] as const
const QUERY_KEY_CUPONS = ['cupons-loja'] as const
const QUERY_KEY_PEDIDOS = ['pedidos-loja'] as const
const QUERY_KEY_DEVOLUCOES = ['devolucoes-loja'] as const
const queryKeyPedido = (id: number) => ['pedidos-loja', id] as const

// --- Loja ---

export function useLojas(pagina: number, tamanho = 10) {
  return useQuery({
    queryKey: [...QUERY_KEY_LOJAS, pagina, tamanho],
    queryFn: () => listarLojas(pagina, tamanho),
    placeholderData: (dadosAnteriores) => dadosAnteriores,
  })
}

export function useTodasLojas() {
  return useQuery({ queryKey: ['lojas-todas'], queryFn: listarTodasLojas, staleTime: 2 * 60_000 })
}

export function useLoja(id: number | undefined) {
  return useQuery({ queryKey: queryKeyLoja(id ?? -1), queryFn: () => buscarLoja(id as number), enabled: id !== undefined })
}

export function useUsoPlano(lojaId: number | undefined) {
  return useQuery({ queryKey: ['lojas', lojaId, 'uso-plano'], queryFn: () => buscarUsoPlano(lojaId as number), enabled: lojaId !== undefined })
}

export function useCriarLoja() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (request: LojaRequest) => criarLoja(request),
    onSuccess: (criada) => {
      queryClient.setQueryData(queryKeyLoja(criada.id), criada)
      queryClient.invalidateQueries({ queryKey: QUERY_KEY_LOJAS })
      queryClient.invalidateQueries({ queryKey: ['lojas-todas'] })
    },
  })
}

export function useAtualizarLoja() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, request }: { id: number; request: LojaRequest }) => atualizarLoja(id, request),
    onSuccess: (atualizada) => {
      queryClient.setQueryData(queryKeyLoja(atualizada.id), atualizada)
      queryClient.invalidateQueries({ queryKey: QUERY_KEY_LOJAS })
      queryClient.invalidateQueries({ queryKey: ['lojas-todas'] })
    },
  })
}

export function useCancelarAssinaturaLoja() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => cancelarAssinaturaLoja(id),
    onSuccess: (atualizada) => {
      queryClient.setQueryData(queryKeyLoja(atualizada.id), atualizada)
      queryClient.invalidateQueries({ queryKey: QUERY_KEY_LOJAS })
    },
  })
}

export function useReativarAssinaturaLoja() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => reativarAssinaturaLoja(id),
    onSuccess: (atualizada) => {
      queryClient.setQueryData(queryKeyLoja(atualizada.id), atualizada)
      queryClient.invalidateQueries({ queryKey: QUERY_KEY_LOJAS })
    },
  })
}

// --- Categoria da Loja ---

export function useCategorias(lojaId: number | undefined, pagina: number, tamanho = 10) {
  return useQuery({
    queryKey: [...QUERY_KEY_CATEGORIAS, lojaId, pagina, tamanho],
    queryFn: () => listarCategorias(lojaId, pagina, tamanho),
    placeholderData: (dadosAnteriores) => dadosAnteriores,
  })
}

export function useTodasCategorias(lojaId: number | undefined) {
  return useQuery({
    queryKey: ['categorias-loja-todas', lojaId],
    queryFn: () => listarTodasCategorias(lojaId as number),
    enabled: lojaId !== undefined,
    staleTime: 2 * 60_000,
  })
}

export function useCriarCategoria() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (request: CategoriaLojaRequest) => criarCategoria(request),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: QUERY_KEY_CATEGORIAS })
      queryClient.invalidateQueries({ queryKey: ['categorias-loja-todas'] })
    },
  })
}

export function useAtualizarCategoria() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, request }: { id: number; request: CategoriaLojaRequest }) => atualizarCategoria(id, request),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: QUERY_KEY_CATEGORIAS })
      queryClient.invalidateQueries({ queryKey: ['categorias-loja-todas'] })
    },
  })
}

export function useExcluirCategoria() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => excluirCategoria(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: QUERY_KEY_CATEGORIAS })
      queryClient.invalidateQueries({ queryKey: ['categorias-loja-todas'] })
    },
  })
}

// --- Atributo de Categoria ---

export function useAtributos(categoriaLojaId: number | undefined, pagina: number, tamanho = 10) {
  return useQuery({
    queryKey: [...QUERY_KEY_ATRIBUTOS, categoriaLojaId, pagina, tamanho],
    queryFn: () => listarAtributos(categoriaLojaId, pagina, tamanho),
    placeholderData: (dadosAnteriores) => dadosAnteriores,
  })
}

export function useTodosAtributos(categoriaLojaId: number | undefined) {
  return useQuery({
    queryKey: ['atributos-categoria-todos', categoriaLojaId],
    queryFn: () => listarTodosAtributos(categoriaLojaId as number),
    enabled: categoriaLojaId !== undefined,
    staleTime: 60_000,
  })
}

export function useCriarAtributo() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (request: AtributoCategoriaRequest) => criarAtributo(request),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: QUERY_KEY_ATRIBUTOS })
      queryClient.invalidateQueries({ queryKey: ['atributos-categoria-todos'] })
    },
  })
}

export function useAtualizarAtributo() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, request }: { id: number; request: AtributoCategoriaRequest }) => atualizarAtributo(id, request),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: QUERY_KEY_ATRIBUTOS })
      queryClient.invalidateQueries({ queryKey: ['atributos-categoria-todos'] })
    },
  })
}

export function useExcluirAtributo() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => excluirAtributo(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: QUERY_KEY_ATRIBUTOS })
      queryClient.invalidateQueries({ queryKey: ['atributos-categoria-todos'] })
    },
  })
}

export function useAdicionarOpcaoAtributo() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ atributoId, request }: { atributoId: number; request: AtributoCategoriaOpcaoRequest }) =>
      adicionarOpcaoAtributo(atributoId, request),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: QUERY_KEY_ATRIBUTOS })
      queryClient.invalidateQueries({ queryKey: ['atributos-categoria-todos'] })
    },
  })
}

export function useExcluirOpcaoAtributo() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ atributoId, opcaoId }: { atributoId: number; opcaoId: number }) => excluirOpcaoAtributo(atributoId, opcaoId),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: QUERY_KEY_ATRIBUTOS })
      queryClient.invalidateQueries({ queryKey: ['atributos-categoria-todos'] })
    },
  })
}

// --- Produto da Loja ---

export function useProdutos(lojaId: number | undefined, pagina: number, tamanho = 10) {
  return useQuery({
    queryKey: [...QUERY_KEY_PRODUTOS, lojaId, pagina, tamanho],
    queryFn: () => listarProdutos(lojaId, pagina, tamanho),
    placeholderData: (dadosAnteriores) => dadosAnteriores,
  })
}

export function useProduto(id: number | undefined) {
  return useQuery({ queryKey: queryKeyProduto(id ?? -1), queryFn: () => buscarProduto(id as number), enabled: id !== undefined })
}

export function useCriarProduto() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (request: ProdutoLojaRequest) => criarProduto(request),
    onSuccess: (criado) => {
      queryClient.setQueryData(queryKeyProduto(criado.id), criado)
      queryClient.invalidateQueries({ queryKey: QUERY_KEY_PRODUTOS })
    },
  })
}

export function useAtualizarProduto() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, request }: { id: number; request: ProdutoLojaRequest }) => atualizarProduto(id, request),
    onSuccess: (atualizado) => {
      queryClient.setQueryData(queryKeyProduto(atualizado.id), atualizado)
      queryClient.invalidateQueries({ queryKey: QUERY_KEY_PRODUTOS })
    },
  })
}

export function useExcluirProduto() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => excluirProduto(id),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: QUERY_KEY_PRODUTOS }),
  })
}

export function useCriarVariante(produtoId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (request: VarianteProdutoLojaRequest) => criarVariante(produtoId, request),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: queryKeyProduto(produtoId) }),
  })
}

export function useAtualizarVariante(produtoId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, request }: { id: number; request: VarianteProdutoLojaRequest }) => atualizarVariante(id, request),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: queryKeyProduto(produtoId) }),
  })
}

export function useExcluirVariante(produtoId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => excluirVariante(id),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: queryKeyProduto(produtoId) }),
  })
}

// --- Logo da loja ---

/** A chave muda a cada troca, então serve de chave de cache. */
export function useLogoLoja(lojaId: number, chave: string | null | undefined) {
  return useQuery({
    queryKey: ['logo-loja', lojaId, chave],
    queryFn: () => baixarLogo(lojaId),
    enabled: !!chave,
    staleTime: Infinity,
  })
}

export function useAlterarLogo(lojaId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (arquivo: File | null) => (arquivo ? enviarLogo(lojaId, arquivo) : excluirLogo(lojaId)),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: queryKeyLoja(lojaId) })
      queryClient.invalidateQueries({ queryKey: QUERY_KEY_LOJAS })
      queryClient.invalidateQueries({ queryKey: ['lojas-todas'] })
    },
  })
}

// --- Imagens do produto ---

const queryKeyImagens = (produtoId: number) => ['imagens-produto', produtoId] as const

export function useImagens(produtoId: number) {
  return useQuery({ queryKey: queryKeyImagens(produtoId), queryFn: () => listarImagens(produtoId) })
}

/** O conteúdo de um id nunca muda, então não precisa buscar de novo. */
export function useConteudoImagem(produtoId: number, imagemId: number) {
  return useQuery({ queryKey: ['imagem-conteudo', imagemId], queryFn: () => baixarImagem(produtoId, imagemId), staleTime: Infinity })
}

function useMutacaoImagem<V>(produtoId: number, mutationFn: (variaveis: V) => Promise<unknown>) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: queryKeyImagens(produtoId) }),
  })
}

export function useEnviarImagem(produtoId: number) {
  return useMutacaoImagem(produtoId, (arquivo: File) => enviarImagem(produtoId, arquivo))
}

export function useTornarImagemPrincipal(produtoId: number) {
  return useMutacaoImagem(produtoId, (imagemId: number) => tornarImagemPrincipal(produtoId, imagemId))
}

export function useExcluirImagem(produtoId: number) {
  return useMutacaoImagem(produtoId, (imagemId: number) => excluirImagem(produtoId, imagemId))
}

// --- Pedido ---

export function usePedidos(filtro: PedidosFiltro, pagina: number, tamanho = 10) {
  return useQuery({
    queryKey: [...QUERY_KEY_PEDIDOS, filtro, pagina, tamanho],
    queryFn: () => listarPedidos(filtro, pagina, tamanho),
    placeholderData: (dadosAnteriores) => dadosAnteriores,
  })
}

export function usePedido(id: number | undefined) {
  return useQuery({ queryKey: queryKeyPedido(id ?? -1), queryFn: () => buscarPedido(id as number), enabled: id !== undefined })
}

function useTransicaoPedido<V = void>(id: number, mutationFn: (id: number, variaveis: V) => Promise<unknown>) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (variaveis: V) => mutationFn(id, variaveis),
    onSuccess: (atualizado) => {
      queryClient.setQueryData(queryKeyPedido(id), atualizado)
      queryClient.invalidateQueries({ queryKey: QUERY_KEY_PEDIDOS })
    },
  })
}

export function useConfirmarPagamentoPedido(id: number) {
  return useTransicaoPedido(id, confirmarPagamentoPedido)
}

export function useMarcarPedidoEmSeparacao(id: number) {
  return useTransicaoPedido(id, marcarPedidoEmSeparacao)
}

export function useMarcarPedidoEnviado(id: number) {
  return useTransicaoPedido<EnvioPedidoRequest>(id, marcarPedidoEnviado)
}

export function useMarcarPedidoEntregue(id: number) {
  return useTransicaoPedido(id, marcarPedidoEntregue)
}

export function useCancelarPedido(id: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (request: CancelarPedidoRequest) => cancelarPedido(id, request),
    onSuccess: (atualizado) => {
      queryClient.setQueryData(queryKeyPedido(id), atualizado)
      queryClient.invalidateQueries({ queryKey: QUERY_KEY_PEDIDOS })
    },
  })
}

// --- Modo canal (ERP) ---

export function useSituacaoErp(lojaId: number) {
  return useQuery({ queryKey: ['erp-loja', lojaId], queryFn: () => buscarSituacaoErp(lojaId) })
}

export function useSincronizarErp(lojaId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: () => sincronizarErp(lojaId),
    onSuccess: (situacao) => {
      queryClient.setQueryData(['erp-loja', lojaId], situacao)
      // preço e estoque das variantes mudam
      queryClient.invalidateQueries({ queryKey: QUERY_KEY_PRODUTOS })
    },
  })
}

export function useVincularEmLoteErp(lojaId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (previa: boolean) => {
      const { data } = await lojaApi.post<VinculoEmLoteResponse & { vinculos: { sku: string; produtoId: number }[] }>(
        `/api/v1/lojas/${lojaId}/erp/vincular-em-lote`,
        null,
        { params: { previa } },
      )
      return data
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['erp-loja', lojaId] })
      // preço e estoque das variantes mudam
      queryClient.invalidateQueries({ queryKey: QUERY_KEY_PRODUTOS })
    },
  })
}

export function useVincularDepositoErp(lojaId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (depositoErpId: number | undefined) => vincularDepositoErp(lojaId, { depositoErpId }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['erp-loja', lojaId] })
      queryClient.invalidateQueries({ queryKey: QUERY_KEY_LOJAS })
    },
  })
}

export function useVincularClienteErp(lojaId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (clienteErpId: number | undefined) => vincularClienteErp(lojaId, { clienteErpId }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['erp-loja', lojaId] }),
  })
}

export function useVincularProdutoErp() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (v: { varianteId: number; produtoErpId?: number }) =>
      vincularProdutoErp(v.varianteId, { produtoErpId: v.produtoErpId }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: QUERY_KEY_PRODUTOS }),
  })
}

// --- Avaliações ---

export function useAvaliacoes(lojaId: number | undefined, pagina: number, tamanho = 10) {
  return useQuery({
    queryKey: ['avaliacoes-loja', lojaId, pagina, tamanho],
    queryFn: () => listarAvaliacoes(lojaId, pagina, tamanho),
    placeholderData: (dadosAnteriores) => dadosAnteriores,
  })
}

export function useModerarAvaliacao() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, ...request }: { id: number } & ModerarAvaliacaoRequest) => moderarAvaliacao(id, request),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['avaliacoes-loja'] }),
  })
}

// --- Devolução ---

export function useDevolucoes(lojaId: number | undefined, situacao: SituacaoDevolucao | undefined, pagina: number, tamanho = 10) {
  return useQuery({
    queryKey: [...QUERY_KEY_DEVOLUCOES, lojaId, situacao, pagina, tamanho],
    queryFn: () => listarDevolucoes(lojaId, situacao, pagina, tamanho),
    placeholderData: (dadosAnteriores) => dadosAnteriores,
  })
}

export type DecisaoDevolucao =
  | { id: number; acao: 'aprovar' | 'recusar'; resposta?: string }
  | { id: number; acao: 'concluir'; reporEstoque: boolean; formaReembolso: FormaReembolso; codigoRastreioTroca?: string }

export function useDecidirDevolucao() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (d: DecisaoDevolucao) => {
      if (d.acao === 'concluir') return concluirDevolucao(d.id, {
        reporEstoque: d.reporEstoque,
        formaReembolso: d.formaReembolso,
        codigoRastreioTroca: d.codigoRastreioTroca,
      })
      const decidir = d.acao === 'aprovar' ? aprovarDevolucao : recusarDevolucao
      return decidir(d.id, { resposta: d.resposta })
    },
    // concluir muda também a situação do pedido
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: QUERY_KEY_DEVOLUCOES })
      queryClient.invalidateQueries({ queryKey: QUERY_KEY_PEDIDOS })
    },
  })
}

// --- Cupom ---

export function useCupons(lojaId: number | undefined, pagina: number, tamanho = 10) {
  return useQuery({
    queryKey: [...QUERY_KEY_CUPONS, lojaId, pagina, tamanho],
    queryFn: () => listarCupons(lojaId, pagina, tamanho),
    placeholderData: (dadosAnteriores) => dadosAnteriores,
  })
}

export function useCriarCupom() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (request: CupomRequest) => criarCupom(request),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: QUERY_KEY_CUPONS }),
  })
}

export function useAlterarSituacaoCupom() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, situacao }: { id: number; situacao: Situacao }) => alterarSituacaoCupom(id, situacao),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: QUERY_KEY_CUPONS }),
  })
}

export function useAnalyticsLoja(lojaId: number | undefined, de: string, ate: string) {
  return useQuery({
    queryKey: ['analytics-loja', lojaId, de, ate],
    queryFn: () => buscarAnalytics(lojaId!, de, ate),
    enabled: lojaId !== undefined,
    placeholderData: (dadosAnteriores) => dadosAnteriores,
  })
}

export function useImportarDoErp(lojaId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ categoriaId, produtoIds }: { categoriaId: number; produtoIds: number[] }) =>
      importarDoErp(lojaId, categoriaId, produtoIds),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['erp-loja', lojaId] })
      void queryClient.invalidateQueries({ predicate: (q) => String(q.queryKey[0]).startsWith('produtos-loja') })
    },
  })
}

// --- Mensalidade do plano ---

const QUERY_KEY_MENSALIDADES = ['mensalidades-loja'] as const

export function useMensalidades(lojaId: number | undefined, situacao: SituacaoMensalidade | undefined, pagina: number, tamanho = 10) {
  return useQuery({
    queryKey: [...QUERY_KEY_MENSALIDADES, lojaId, situacao, pagina, tamanho],
    queryFn: () => listarMensalidades(lojaId, situacao, pagina, tamanho),
    placeholderData: (dadosAnteriores) => dadosAnteriores,
  })
}

export function useGerarMensalidades() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (competencia: string) => gerarMensalidades(competencia),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: QUERY_KEY_MENSALIDADES }),
  })
}

export function useBaixarMensalidade() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => baixarMensalidade(id),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: QUERY_KEY_MENSALIDADES }),
  })
}

export function useCancelarMensalidade() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => cancelarMensalidade(id),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: QUERY_KEY_MENSALIDADES }),
  })
}
