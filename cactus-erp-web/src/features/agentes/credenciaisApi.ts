import { agentesApi } from '@shared/api/httpClients'
import type { CustosIaResponse, PrecoModeloRequest, CredenciaisResponse, CredencialRequest, CredencialResponse, TesteConexaoResponse } from './credenciaisTypes'

const BASE = '/api/v1/agentes/credenciais'

export async function listarCredenciais(): Promise<CredenciaisResponse> {
  return (await agentesApi.get<CredenciaisResponse>(BASE)).data
}

export async function criarCredencial(pedido: CredencialRequest): Promise<CredencialResponse> {
  return (await agentesApi.post<CredencialResponse>(BASE, pedido)).data
}

export async function atualizarCredencial(id: number, pedido: CredencialRequest): Promise<CredencialResponse> {
  return (await agentesApi.put<CredencialResponse>(`${BASE}/${id}`, pedido)).data
}

export async function removerCredencial(id: number): Promise<void> {
  await agentesApi.delete(`${BASE}/${id}`)
}

export async function testarCredencial(id: number): Promise<TesteConexaoResponse> {
  return (await agentesApi.post<TesteConexaoResponse>(`${BASE}/${id}/testar`, {})).data
}

export async function obterCustosIa(): Promise<CustosIaResponse> {
  return (await agentesApi.get<CustosIaResponse>(`${BASE}/custos`)).data
}

export async function salvarPrecoModelo(pedido: PrecoModeloRequest): Promise<CustosIaResponse> {
  return (await agentesApi.put<CustosIaResponse>(`${BASE}/precos`, pedido)).data
}

export async function removerPrecoModelo(id: number): Promise<void> {
  await agentesApi.delete(`${BASE}/precos/${id}`)
}
