import { cadastroBaseApi, producaoApi } from '@shared/api/httpClients'
import type { PageResponse } from '@shared/api/pageResponse'
import type {
  Ajuste,
  AlertaMargem,
  CentroTrabalho,
  Custo,
  CustoHistorico,
  Ficha,
  FichaRequest,
  PerfilPreco,
  PerfilPrecoRequest,
  Preco,
  ProdutoOpcao,
  SituacaoFicha,
  Simulacao,
  TipoFicha,
} from './types'

export interface FiltroFichas {
  empresaId: number
  descricao?: string
  tipo?: TipoFicha
  situacao?: SituacaoFicha
}

export async function republicarMontagem(empresaId: number) {
  const { data } = await producaoApi.post<{ produtos: number }>(
    '/api/v1/fichas/republicar-montagem',
    null,
    { params: { empresaId } },
  )
  return data.produtos
}

export async function listarFichas(filtro: FiltroFichas, page: number, size: number) {
  const { data } = await producaoApi.get<PageResponse<Ficha>>('/api/v1/fichas', {
    params: { ...filtro, page, size },
  })
  return data
}

export async function buscarFicha(id: number) {
  const { data } = await producaoApi.get<Ficha>(`/api/v1/fichas/${id}`)
  return data
}

export async function salvarFicha(id: number | undefined, request: FichaRequest) {
  const { data } = id
    ? await producaoApi.put<Ficha>(`/api/v1/fichas/${id}`, request)
    : await producaoApi.post<Ficha>('/api/v1/fichas', request)
  return data
}

export async function novaVersao(id: number) {
  const { data } = await producaoApi.post<Ficha>(`/api/v1/fichas/${id}/nova-versao`)
  return data
}

export async function excluirFicha(id: number) {
  await producaoApi.delete(`/api/v1/fichas/${id}`)
}

export async function buscarCusto(id: number, quantidade?: number) {
  const { data } = await producaoApi.get<Custo>(`/api/v1/fichas/${id}/custo`, {
    params: { quantidade },
  })
  return data
}

export async function simularCusto(id: number, ajustes: Ajuste[], quantidade?: number) {
  const { data } = await producaoApi.post<Simulacao>(`/api/v1/fichas/${id}/custo/simular`, {
    ajustes,
    quantidade,
  })
  return data
}

export async function listarHistorico(id: number) {
  const { data } = await producaoApi.get<PageResponse<CustoHistorico>>(
    `/api/v1/fichas/${id}/custo/historico`,
    {
      params: { size: 50 },
    },
  )
  return data.conteudo
}

export async function registrarHistorico(id: number) {
  await producaoApi.post(`/api/v1/fichas/${id}/custo/historico`)
}

export async function listarPerfis(empresaId: number) {
  const { data } = await producaoApi.get<PageResponse<PerfilPreco>>('/api/v1/perfis-preco', {
    params: { empresaId, size: 100 },
  })
  return data.conteudo
}

export async function salvarPerfil(id: number | undefined, request: PerfilPrecoRequest) {
  if (id) await producaoApi.put(`/api/v1/perfis-preco/${id}`, request)
  else await producaoApi.post('/api/v1/perfis-preco', request)
}

export async function excluirPerfil(id: number) {
  await producaoApi.delete(`/api/v1/perfis-preco/${id}`)
}

export async function calcularPreco(fichaId: number, perfilId: number) {
  const { data } = await producaoApi.get<Preco>(`/api/v1/fichas/${fichaId}/preco`, {
    params: { perfilId },
  })
  return data
}

/** Gravação manual do custo da ficha no produto; o cadastro registra o histórico. */
export async function gravarCusto(produtoId: number, valorCusto: number) {
  await cadastroBaseApi.patch(`/api/v1/produtos/${produtoId}/custo`, { valorCusto, origem: 'FICHA' })
}

/** O preço é do cadastro-base: aplicar usa a permissão do próprio usuário. */
export async function aplicarPreco(produtoId: number, valorVenda: number) {
  await cadastroBaseApi.patch(`/api/v1/produtos/${produtoId}/preco-venda`, { valorVenda })
}

export async function buscarProdutos(nome: string) {
  const { data } = await cadastroBaseApi.get<PageResponse<ProdutoOpcao>>('/api/v1/produtos', {
    params: { nome, size: 20 },
  })
  return data.conteudo
}

export async function listarCentros(empresaId: number) {
  const { data } = await producaoApi.get<CentroTrabalho[]>('/api/v1/centros-trabalho', {
    params: { empresaId },
  })
  return data
}

export async function listarCargaCentros(empresaId: number) {
  const { data } = await producaoApi.get<{ centroId: number; horasPendentes: number; diasDeCarga: number | null }[]>(
    '/api/v1/centros-trabalho/carga',
    { params: { empresaId } },
  )
  return data
}

export async function salvarCentro(id: number | undefined, request: Omit<CentroTrabalho, 'id'>) {
  if (id) await producaoApi.put(`/api/v1/centros-trabalho/${id}`, request)
  else await producaoApi.post('/api/v1/centros-trabalho', request)
}

export async function alertasMargem(perfilId: number) {
  const { data } = await producaoApi.get<AlertaMargem>('/api/v1/precos/alertas', {
    params: { perfilId },
  })
  return data
}
