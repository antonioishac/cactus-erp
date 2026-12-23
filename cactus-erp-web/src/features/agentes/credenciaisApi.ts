import { agentesApi } from '@shared/api/httpClients'
import type { CredenciaisResponse, CredencialRequest, CredencialResponse, TesteConexaoResponse } from './credenciaisTypes'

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
