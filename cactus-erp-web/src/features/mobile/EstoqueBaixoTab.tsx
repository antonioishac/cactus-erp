import { useState, useSyncExternalStore } from 'react'
import { Alert, Button, Card, Empty, Flex, Skeleton, Tag, Typography } from 'antd'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import AcoesEstoque, { type Acao } from './AcoesEstoque'
import { SEMPRE, gravarAdiados, lerAdiados, type Adiados, type ItemBaixo } from './estoqueBaixo'
import { reais } from './resumo'
import { useEstoqueBaixo } from './useEstoqueBaixo'

const { Text } = Typography

const DIAS_ADIAR = 3
const numero = (v: number) => v.toLocaleString('pt-BR', { maximumFractionDigits: 1 })

function assinarConexao(avisar: () => void) {
  window.addEventListener('online', avisar)
  window.addEventListener('offline', avisar)
  return () => {
    window.removeEventListener('online', avisar)
    window.removeEventListener('offline', avisar)
  }
}

function Lista({ empresaId }: { empresaId: number }) {
  const { authorities } = useAuth()
  const conectado = useSyncExternalStore(assinarConexao, () => navigator.onLine)
  const { itens, isLoading, error, atualizadoEm } = useEstoqueBaixo()
  const [adiados, setAdiados] = useState<Adiados>(() => lerAdiados(empresaId, dayjs().format('YYYY-MM-DD')))
  const [verAdiados, setVerAdiados] = useState(false)
  const [acao, setAcao] = useState<{ tipo: Acao; item: ItemBaixo }>()

  const pode = (p: string) => hasAuthority(authorities, p)
  const botoes: { tipo: Acao; rotulo: string; liberado: boolean }[] = [
    { tipo: 'pedir', rotulo: 'Pedir', liberado: pode('COMPRAS_REQUISITAR') },
    { tipo: 'transferir', rotulo: 'Transferir', liberado: pode('ESTOQUE_TRANSFERIR') },
    { tipo: 'minimo', rotulo: 'Mínimo', liberado: pode('CADASTRO_PRODUTO_EDITAR') },
  ]

  const adiar = (id: number, ate?: string) => {
    const novo = { ...adiados }
    if (ate) novo[id] = ate
    else delete novo[id]
    setAdiados(novo)
    gravarAdiados(empresaId, novo)
  }

  if (error && !itens) return <Alert type="error" showIcon title="Não foi possível carregar o estoque baixo." />
  if (isLoading || !itens) return <Skeleton active paragraph={{ rows: 8 }} />

  const qtdAdiados = itens.filter((i) => adiados[i.produtoId]).length
  const visiveis = itens.filter((i) => !!adiados[i.produtoId] === verAdiados)

  return (
    <Flex vertical gap={8}>
      {(!conectado || error) && (
        <Alert
          type="warning"
          showIcon
          title={`Sem conexão: dados de ${dayjs(atualizadoEm).format('DD/MM HH:mm')}.${conectado ? '' : ' Ações indisponíveis.'}`}
        />
      )}
      {(qtdAdiados > 0 || verAdiados) && (
        <Button type="link" onClick={() => setVerAdiados(!verAdiados)}>
          {verAdiados ? 'Voltar à lista' : `Ver adiados e ignorados (${qtdAdiados})`}
        </Button>
      )}
      {visiveis.length === 0 && <Empty description={verAdiados ? 'Nenhum item adiado ou ignorado' : 'Nada para repor agora'} />}
      {visiveis.map((i) => (
        <Card key={i.produtoId} size="small">
          <Flex vertical gap={8}>
            <Flex justify="space-between" gap={8}>
              <Text strong>{i.produtoNome}</Text>
              <Tag color={i.urgencia === 'REPOR_AGORA' ? 'error' : 'warning'}>
                {i.urgencia === 'REPOR_AGORA' ? 'Repor agora' : 'Atenção'}
              </Tag>
            </Flex>
            {i.lucroPorDia !== undefined ? (
              <Text type="danger">{reais(i.lucroPorDia)} de lucro perdido por dia</Text>
            ) : (
              i.vendaPorDia !== undefined && <Text type="danger">{reais(i.vendaPorDia)} de venda por dia em risco</Text>
            )}
            <Text type="secondary">
              Disponível {numero(i.quantidadeDisponivel)} · sai {numero(i.consumoDiario)}/dia · dura {numero(i.diasCobertura)} dia(s)
              {i.emPedido ? ` · já pedido ${numero(i.emPedido)}` : ''}
            </Text>
            <Flex gap={8} wrap="wrap">
              {verAdiados ? (
                <Button onClick={() => adiar(i.produtoId)}>Trazer de volta</Button>
              ) : (
                <>
                  {botoes
                    .filter((b) => b.liberado)
                    .map((b) => (
                      <Button key={b.tipo} disabled={!conectado} onClick={() => setAcao({ tipo: b.tipo, item: i })}>
                        {b.rotulo}
                      </Button>
                    ))}
                  <Button type="text" onClick={() => adiar(i.produtoId, dayjs().add(DIAS_ADIAR, 'day').format('YYYY-MM-DD'))}>
                    Adiar {DIAS_ADIAR} dias
                  </Button>
                  <Button type="text" onClick={() => adiar(i.produtoId, SEMPRE)}>
                    Ignorar
                  </Button>
                </>
              )}
            </Flex>
          </Flex>
        </Card>
      ))}
      <AcoesEstoque acao={acao} empresaId={empresaId} aoConcluir={() => setAcao(undefined)} />
    </Flex>
  )
}

export default function EstoqueBaixoTab() {
  const { empresaAtivaId } = useAuth()
  // key: trocar de empresa recarrega os adiados dela
  return empresaAtivaId ? <Lista key={empresaAtivaId} empresaId={empresaAtivaId} /> : null
}
