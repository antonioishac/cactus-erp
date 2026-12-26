import { mobileApi } from '@shared/api/httpClients'
import type { PageResponse } from '@shared/api/pageResponse'

export type TipoTarefa = 'REPOR' | 'CONTAR' | 'CONFERIR_ENTRADA'

export const TIPOS: Record<TipoTarefa, string> = {
  REPOR: 'Repor gôndola',
  CONTAR: 'Contar',
  CONFERIR_ENTRADA: 'Conferir entrada',
}

export interface Tarefa {
  id: number
  tipo: TipoTarefa
  status: 'PENDENTE' | 'CONCLUIDA' | 'CANCELADA'
  titulo: string
  instrucao?: string
  exigeCodigo: boolean
  responsavelId?: number
  responsavelNome?: string
  prazo?: string
  quantidade?: number
  observacao?: string
  temFoto: boolean
}

export interface NovaTarefa {
  tipo: TipoTarefa
  titulo: string
  instrucao?: string
  codigos?: string[]
  responsavelId?: number
  responsavelNome?: string
  prazo?: string
}

export interface Conclusao {
  codigoLido?: string
  quantidade?: number
  observacao?: string
  fotoBase64?: string
}

export async function listarTarefas(status: Tarefa['status']): Promise<Tarefa[]> {
  const { data } = await mobileApi.get<PageResponse<Tarefa>>('/api/v1/tarefas', { params: { status, size: 50 } })
  return data.conteudo
}

export const criarTarefa = (t: NovaTarefa) => mobileApi.post('/api/v1/tarefas', t)
export const concluirTarefa = (id: number, c: Conclusao) => mobileApi.patch(`/api/v1/tarefas/${id}/conclusao`, c)
export const cancelarTarefa = (id: number) => mobileApi.patch(`/api/v1/tarefas/${id}/cancelamento`)

export async function fotoDaTarefa(id: number): Promise<string> {
  const { data } = await mobileApi.get<Blob>(`/api/v1/tarefas/${id}/foto`, { responseType: 'blob' })
  return URL.createObjectURL(data)
}

/** Reduz a foto da câmera para um JPEG de no máximo 1280 px antes de enviar. */
export async function comprimirFoto(arquivo: File): Promise<string> {
  const imagem = await createImageBitmap(arquivo)
  const escala = Math.min(1, 1280 / Math.max(imagem.width, imagem.height))
  const tela = document.createElement('canvas')
  tela.width = Math.round(imagem.width * escala)
  tela.height = Math.round(imagem.height * escala)
  tela.getContext('2d')!.drawImage(imagem, 0, 0, tela.width, tela.height)
  return tela.toDataURL('image/jpeg', 0.7)
}
