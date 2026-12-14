import { Alert, Card, Flex, Skeleton, Typography } from 'antd'
import dayjs from 'dayjs'
import { useQuery } from '@tanstack/react-query'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { useEstoqueParado, useSugestaoReposicao } from '@features/estoque/insights'
import { useTitulosEmAberto } from '@features/financeiro/queries'
import type { NotaFiscalEletronicaResponse } from '@features/fiscal/types'
import type { RegistroSincronizacaoResponse, StatusRegistroSincronizacao } from '@features/sincronizacao/types'
import { fiscalApi, sincronizacaoApi } from '@shared/api/httpClients'
import type { PageResponse } from '@shared/api/pageResponse'
import Linha from './Linha'
import { montarAlertas } from './alertas'

const { Text } = Typography

/** O que pede atenção hoje, calculado na hora (ainda sem notificação no aparelho). */
export default function AlertasTab() {
  const { empresaAtivaId, authorities } = useAuth()
  const veEstoque = hasAuthority(authorities, 'ESTOQUE_CONSULTAR')
  const veTitulos = hasAuthority(authorities, 'FINANCEIRO_CONSULTAR')
  const empresaEstoque = veEstoque ? (empresaAtivaId ?? undefined) : undefined
  const reposicao = useSugestaoReposicao(empresaEstoque)
  const parados = useEstoqueParado(empresaEstoque)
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

  const consultas = [reposicao, parados, pagar, receber, rejeitadas, syncErro, syncPendentes]
  if (consultas.some((c) => c.isLoading)) return <Skeleton active paragraph={{ rows: 6 }} />

  const alertas = montarAlertas({
    hoje,
    agora: new Date().toISOString(),
    pagar: pagar.data,
    receber: receber.data,
    reposicao: reposicao.data,
    parados: parados.data,
    rejeitadas: rejeitadas.data,
    syncErro: syncErro.data,
    syncPendentes: syncPendentes.data,
  })
  return (
    <Flex vertical gap={12}>
      {consultas.some((c) => c.error) && <Alert type="warning" showIcon title="Parte dos alertas não pôde ser calculada." />}
      {alertas.length === 0 && <Alert type="success" showIcon title="Nada pedindo atenção agora." />}
      {alertas.map((a) => (
        <Card key={a.chave} size="small">
          <Text strong type={a.grave ? 'danger' : undefined}>
            {a.titulo}
          </Text>
          {a.itens.slice(0, 5).map((i) => (
            <Linha key={i.chave} titulo={i.titulo} detalhe={i.detalhe} valor={i.valor} />
          ))}
          {a.itens.length > 5 && <Text type="secondary">e mais {a.itens.length - 5}, no ERP completo</Text>}
        </Card>
      ))}
    </Flex>
  )
}
