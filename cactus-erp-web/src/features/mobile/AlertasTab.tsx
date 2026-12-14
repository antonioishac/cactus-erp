import { Alert, Card, Flex, Skeleton, Typography } from 'antd'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { useEstoqueParado, useSugestaoReposicao } from '@features/estoque/insights'
import { useTitulosEmAberto } from '@features/financeiro/queries'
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

  const consultas = [reposicao, parados, pagar, receber]
  if (consultas.some((c) => c.isLoading)) return <Skeleton active paragraph={{ rows: 6 }} />

  const alertas = montarAlertas({ hoje, pagar: pagar.data, receber: receber.data, reposicao: reposicao.data, parados: parados.data })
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
