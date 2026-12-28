import { useEffect, useRef, useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { Alert, App, Badge, Button, Card, Drawer, Flex, Segmented, Skeleton, Switch, Tag, Tooltip, Typography } from 'antd'
import { BellOutlined } from '@ant-design/icons'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import Linha from '@features/mobile/Linha'
import { lerLimiares } from '@features/mobile/limiares'
import { useAlertas } from '@features/mobile/useAlertas'
import HistoricoAlertas from '@features/mobile/HistoricoAlertas'
import { useSincronizarHistorico } from '@features/mobile/historico'
import { ligarPush, pushLigado, pushSuportado } from '@features/mobile/push'
import { avisar, avisosLigados, avisosSuportados, ligarAvisos, paraAvisar } from '@features/mobile/avisos'
import { identificar, lerVistos, marcarVistos, novos } from '@features/mobile/vistos'

const { Text } = Typography

const CINCO_MINUTOS = 5 * 60_000
const CHAVES_DOS_ALERTAS = ['compras-pendentes', 'compras-prazos', 'estoque-insights-reposicao', 'estoque-insights-parado', 'financeiro-titulos-em-aberto']
const ehConsultaDeAlerta = (chave: readonly unknown[]) =>
  typeof chave[0] === 'string' && (chave[0].startsWith('alertas-') || CHAVES_DOS_ALERTAS.includes(chave[0]))

const PERMISSOES = [
  'ESTOQUE_CONSULTAR',
  'FINANCEIRO_CONSULTAR',
  'CAIXA_CONSULTAR',
  'FISCAL_CONSULTAR',
  'SINCRONIZACAO_CONSULTAR',
  'VENDAS_GERENCIAR',
  'GED_CONSULTAR',
]

/** Sino do cabeçalho: os mesmos alertas do celular, com o contador do que ainda não foi visto. */
export default function CentralAlertas() {
  const { empresaAtivaId, authorities } = useAuth()
  if (empresaAtivaId == null || !PERMISSOES.some((p) => hasAuthority(authorities, p))) return null
  return <Sino key={empresaAtivaId} empresaId={empresaAtivaId} />
}

function Sino({ empresaId }: { empresaId: number }) {
  const [aberta, setAberta] = useState(false)
  const [vistos, setVistos] = useState(() => lerVistos(empresaId))
  const [limiares] = useState(lerLimiares)
  const { alertas, avaliados, carregando, incompleto } = useAlertas(limiares)
  useSincronizarHistorico(alertas, avaliados, !carregando, empresaId)
  const [visao, setVisao] = useState<'agora' | 'historico'>('agora')
  const naoVistos = novos(alertas, vistos)
  const { message } = App.useApp()
  const [avisos, setAvisos] = useState(avisosLigados)
  const [push, setPush] = useState(false)
  useEffect(() => {
    void pushLigado().then(setPush)
  }, [])
  const consultas = useQueryClient()
  const avisados = useRef<Set<string> | null>(null)

  // o que já existe ao abrir o sistema não é "novo": só vira aviso o que aparecer depois
  useEffect(() => {
    if (carregando || incompleto) return
    if (avisados.current === null) {
      avisados.current = novos(alertas, new Set())
      return
    }
    const pendentes = paraAvisar(alertas, vistos, avisados.current)
    if (pendentes.length === 0) return
    pendentes.forEach((x) => x.itens.forEach((i) => avisados.current?.add(identificar(x.alerta, i))))
    if (avisos && !aberta) avisar(pendentes)
  }, [alertas, carregando, incompleto, vistos, avisos, aberta])

  // reconsulta de tempos em tempos, só enquanto a aba está visível
  useEffect(() => {
    const id = setInterval(() => {
      if (document.visibilityState === 'visible') {
        void consultas.refetchQueries({ predicate: (q) => ehConsultaDeAlerta(q.queryKey), type: 'active' })
      }
    }, CINCO_MINUTOS)
    return () => clearInterval(id)
  }, [consultas])

  async function alternarAvisos(ligar: boolean) {
    const ligado = await ligarAvisos(ligar)
    setAvisos(ligado)
    if (ligar && !ligado) message.warning('O navegador não permitiu avisos. Libere nas permissões do site.')
  }

  async function alternarPush(ligar: boolean) {
    const r = await ligarPush(ligar)
    setPush(r === 'ligado')
    if (r === 'negado') message.warning('O navegador não permitiu avisos. Libere nas permissões do site.')
    if (r === 'indisponivel') message.warning('O aviso com o sistema fechado ainda não está configurado no servidor.')
    if (r === 'falhou') message.error('Não foi possível ligar o aviso com o sistema fechado.')
  }

  function fechar() {
    setAberta(false)
    // com fonte faltando, a lista está incompleta: não dá para esquecer o que já tinha sido visto
    if (!carregando && !incompleto) setVistos(marcarVistos(empresaId, alertas))
  }

  return (
    <>
      <Tooltip title="Alertas">
        <Badge count={carregando ? 0 : naoVistos.size} overflowCount={99} size="small" offset={[-2, 6]}>
          <Button type="text" aria-label="Alertas" icon={<BellOutlined />} onClick={() => setAberta(true)} />
        </Badge>
      </Tooltip>
      <Drawer title="Alertas" open={aberta} onClose={fechar} size={460}>
        <Segmented
          block
          value={visao}
          onChange={setVisao}
          options={[
            { label: 'Agora', value: 'agora' },
            { label: 'Histórico', value: 'historico' },
          ]}
          style={{ marginBottom: 12 }}
        />
        {visao === 'historico' ? (
          <HistoricoAlertas empresaId={empresaId} />
        ) : carregando ? (
          <Skeleton active paragraph={{ rows: 6 }} />
        ) : (
          <Flex vertical gap={12}>
            {avisosSuportados() && (
              <Flex align="center" gap={8}>
                <Switch size="small" checked={avisos} onChange={alternarAvisos} />
                <Text type="secondary">Avisar no navegador quando surgir alerta novo (com o sistema aberto)</Text>
              </Flex>
            )}
            {pushSuportado() && (
              <Flex align="center" gap={8}>
                <Switch size="small" checked={push} onChange={alternarPush} />
                <Text type="secondary">Avisar também com o sistema fechado (alertas graves novos)</Text>
              </Flex>
            )}
            {incompleto && <Alert type="warning" showIcon title="Parte dos alertas não pôde ser calculada." />}
            {alertas.length === 0 && <Alert type="success" showIcon title="Nada pedindo atenção agora." />}
            {alertas.map((a) => (
              <Card key={a.chave} size="small">
                <Text strong type={a.grave ? 'danger' : undefined}>
                  {a.titulo}
                </Text>{' '}
                {a.itens.some((i) => naoVistos.has(identificar(a, i))) && <Tag color="green">novo</Tag>}
                {a.itens.slice(0, 10).map((i) => (
                  <Linha key={i.chave} titulo={i.titulo} detalhe={i.detalhe} valor={i.valor} />
                ))}
                {a.itens.length > 10 && <Text type="secondary">e mais {a.itens.length - 10}</Text>}
              </Card>
            ))}
          </Flex>
        )}
      </Drawer>
    </>
  )
}
