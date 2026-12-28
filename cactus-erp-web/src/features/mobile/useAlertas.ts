import dayjs from 'dayjs'
import { useQuery } from '@tanstack/react-query'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { useEstoqueParado, useSugestaoReposicao } from '@features/estoque/insights'
import { useTitulosEmAberto } from '@features/financeiro/queries'
import type { NotaFiscalEletronicaResponse } from '@features/fiscal/types'
import type { RegistroSincronizacaoResponse, StatusRegistroSincronizacao } from '@features/sincronizacao/types'
import { estoqueApi, financeiroApi, fiscalApi, gedApi, sincronizacaoApi, vendasApi } from '@shared/api/httpClients'
import type { PageResponse } from '@shared/api/pageResponse'
import { montarAlertas, type AnomaliaOperador, type DocumentoVencendo, type EstoqueNegativo, type FaltaCaixa, type PrecoForaDoPadrao } from './alertas'
import type { Limiares } from './limiares'

/** Junta, na hora, o que pede atenção; cada fonte só é consultada se o usuário tiver permissão. */
export function useAlertas(limiares: Limiares) {
  const { empresaAtivaId, authorities } = useAuth()
  const veEstoque = hasAuthority(authorities, 'ESTOQUE_CONSULTAR')
  const veTitulos = hasAuthority(authorities, 'FINANCEIRO_CONSULTAR')
  const empresaEstoque = veEstoque ? (empresaAtivaId ?? undefined) : undefined
  const reposicao = useSugestaoReposicao(empresaEstoque, limiares.prazoFornecedor)
  const parados = useEstoqueParado(empresaEstoque, limiares.diasParado)
  const hoje = dayjs().format('YYYY-MM-DD')
  const filtro = (tipo: 'PAGAR' | 'RECEBER') =>
    veTitulos && empresaAtivaId ? { tipo, empresaId: empresaAtivaId, dataFim: hoje } : undefined
  const pagar = useTitulosEmAberto(filtro('PAGAR'))
  const receber = useTitulosEmAberto(filtro('RECEBER'))

  const veFiscal = hasAuthority(authorities, 'FISCAL_CONSULTAR')
  const veSync = hasAuthority(authorities, 'SINCRONIZACAO_CONSULTAR')
  const rejeitadas = useQuery({
    queryKey: ['alertas-nfe-rejeitada', empresaAtivaId],
    queryFn: async () =>
      (
        await fiscalApi.get<PageResponse<NotaFiscalEletronicaResponse>>('/api/v1/notas-fiscais', {
          params: { situacao: 'REJEITADA', empresaId: empresaAtivaId, size: 50, sort: 'id,desc' },
        })
      ).data.conteudo,
    enabled: veFiscal && empresaAtivaId != null,
  })
  const registros = (status: StatusRegistroSincronizacao, sort: string) => ({
    queryKey: ['alertas-sync', status],
    queryFn: async () =>
      (
        await sincronizacaoApi.get<PageResponse<RegistroSincronizacaoResponse>>('/api/v1/sync/registros', {
          params: { status, size: 50, sort },
        })
      ).data.conteudo,
    enabled: veSync,
  })
  const syncErro = useQuery(registros('ERRO', 'dataCriacao,desc'))
  const syncPendentes = useQuery(registros('RECEBIDO', 'dataCriacao,asc'))

  const veAnomalias = hasAuthority(authorities, 'VENDAS_GERENCIAR')
  const anomalias = useQuery({
    queryKey: ['alertas-operadores', empresaAtivaId],
    queryFn: async () =>
      (await vendasApi.get<AnomaliaOperador[]>('/api/v1/vendas-pdv/anomalias', { params: { empresaId: empresaAtivaId } })).data,
    enabled: veAnomalias && empresaAtivaId != null,
  })

  const precos = useQuery({
    queryKey: ['alertas-precos', empresaAtivaId],
    queryFn: async () =>
      (await vendasApi.get<PrecoForaDoPadrao[]>('/api/v1/vendas-pdv/anomalias/precos', { params: { empresaId: empresaAtivaId } }))
        .data,
    enabled: veAnomalias && empresaAtivaId != null,
  })
  const veCaixa = hasAuthority(authorities, 'CAIXA_CONSULTAR')
  const faltas = useQuery({
    queryKey: ['alertas-faltas-caixa', empresaAtivaId],
    queryFn: async () =>
      (await financeiroApi.get<FaltaCaixa[]>('/api/v1/movimentos-caixa-banco/faltas-caixa', { params: { empresaId: empresaAtivaId } }))
        .data,
    enabled: veCaixa && empresaAtivaId != null,
  })
  const negativos = useQuery({
    queryKey: ['alertas-estoque-negativo', empresaAtivaId],
    queryFn: async () =>
      (await estoqueApi.get<EstoqueNegativo[]>('/api/v1/insights/estoque-negativo', { params: { empresaId: empresaAtivaId } })).data,
    enabled: veEstoque && empresaAtivaId != null,
  })

  const veGed = hasAuthority(authorities, 'GED_CONSULTAR')
  const documentos = useQuery({
    queryKey: ['alertas-documentos', empresaAtivaId],
    queryFn: async () =>
      (
        await gedApi.get<PageResponse<DocumentoVencendo>>('/api/v1/documentos', {
          params: {
            situacao: 'ATIVO',
            vencimentoAte: dayjs().add(30, 'day').format('YYYY-MM-DD'),
            size: 50,
            sort: 'dataFimVigencia,asc',
          },
        })
      ).data.conteudo,
    enabled: veGed && empresaAtivaId != null,
  })

  const consultas = [documentos, precos, faltas, negativos, reposicao, parados, pagar, receber, rejeitadas, syncErro, syncPendentes, anomalias]
  const alertas = montarAlertas({
    hoje,
    agora: new Date().toISOString(),
    pagar: pagar.data,
    receber: receber.data,
    reposicao: reposicao.data,
    parados: parados.data,
    diasParado: limiares.diasParado,
    rejeitadas: rejeitadas.data,
    syncErro: syncErro.data,
    syncPendentes: syncPendentes.data,
    anomalias: anomalias.data,
    faltas: faltas.data,
    negativos: negativos.data,
    precos: precos.data,
    documentos: documentos.data,
  })
  // tipos de alerta cuja fonte o usuário pode ver e que foi consultada com sucesso: só estes podem ser dados como resolvidos
  const ok = (c: { data?: unknown; error?: unknown }, ...chaves: string[]) => (c.data !== undefined && !c.error ? chaves : [])
  const avaliados = [
    ...ok(rejeitadas, 'nfe-rejeitada'),
    ...ok(syncErro, 'sync-erro'),
    ...ok(syncPendentes, 'sync-parada'),
    ...ok(pagar, 'pagar-vencidos', 'pagar-hoje'),
    ...ok(receber, 'receber-vencidos'),
    ...ok(reposicao, 'reposicao'),
    ...ok(parados, 'parados'),
    ...ok(faltas, 'faltas-caixa'),
    ...ok(negativos, 'estoque-negativo'),
    ...ok(anomalias, 'operadores'),
    ...ok(precos, 'precos'),
    ...ok(documentos, 'documentos-vencimento'),
  ]
  return {
    alertas,
    avaliados,
    carregando: consultas.some((c) => c.isLoading),
    incompleto: consultas.some((c) => !!c.error),
  }
}
