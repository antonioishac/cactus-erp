import { useState } from 'react'
import { Alert, Card, Collapse, Flex, InputNumber, Skeleton, Typography } from 'antd'
import dayjs from 'dayjs'
import { useQuery } from '@tanstack/react-query'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { useEstoqueParado, useSugestaoReposicao } from '@features/estoque/insights'
import { useTitulosEmAberto } from '@features/financeiro/queries'
import type { NotaFiscalEletronicaResponse } from '@features/fiscal/types'
import type { RegistroSincronizacaoResponse, StatusRegistroSincronizacao } from '@features/sincronizacao/types'
import { estoqueApi, financeiroApi, fiscalApi, sincronizacaoApi, vendasApi } from '@shared/api/httpClients'
import type { PageResponse } from '@shared/api/pageResponse'
import Linha from './Linha'
import { montarAlertas, type AnomaliaOperador, type EstoqueNegativo, type FaltaCaixa, type PrecoForaDoPadrao } from './alertas'
import { gravarLimiares, lerLimiares, validarLimiares, type Limiares } from './limiares'

const { Text } = Typography

/** O que pede atenção hoje, calculado na hora (ainda sem notificação no aparelho). */
export default function AlertasTab() {
  const { empresaAtivaId, authorities } = useAuth()
  const veEstoque = hasAuthority(authorities, 'ESTOQUE_CONSULTAR')
  const veTitulos = hasAuthority(authorities, 'FINANCEIRO_CONSULTAR')
  const empresaEstoque = veEstoque ? (empresaAtivaId ?? undefined) : undefined
  const [limiares, setLimiares] = useState(lerLimiares)
  const reposicao = useSugestaoReposicao(empresaEstoque, limiares.prazoFornecedor)
  const parados = useEstoqueParado(empresaEstoque, limiares.diasParado)

  function ajustar(mudanca: Partial<Limiares>) {
    const novos = validarLimiares({ ...limiares, ...mudanca })
    setLimiares(novos)
    gravarLimiares(novos)
  }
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

  const consultas = [precos, faltas, negativos, reposicao, parados, pagar, receber, rejeitadas, syncErro, syncPendentes, anomalias]
  if (consultas.some((c) => c.isLoading)) return <Skeleton active paragraph={{ rows: 6 }} />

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
      {veEstoque && (
        <Collapse
          size="small"
          items={[
            {
              key: 'limiares',
              label: 'Ajustar alertas de estoque',
              children: (
                <Flex vertical gap={8}>
                  <Flex justify="space-between" align="center">
                    <Text>Entrega, sem histórico (dias)</Text>
                    <InputNumber
                      min={0}
                      max={180}
                      precision={0}
                      value={limiares.prazoFornecedor}
                      onChange={(v) => v !== null && ajustar({ prazoFornecedor: v })}
                    />
                  </Flex>
                  <Flex justify="space-between" align="center">
                    <Text>Parado após (dias sem saída)</Text>
                    <InputNumber
                      min={7}
                      max={730}
                      precision={0}
                      value={limiares.diasParado}
                      changeOnBlur
                      onBlur={(e) => ajustar({ diasParado: Number(e.target.value) })}
                      onStep={(v) => ajustar({ diasParado: v })}
                    />
                  </Flex>
                </Flex>
              ),
            },
          ]}
        />
      )}
    </Flex>
  )
}
