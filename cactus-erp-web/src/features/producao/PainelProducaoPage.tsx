import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import {
  Alert,
  App,
  Button,
  Card,
  Col,
  Empty,
  Flex,
  Progress,
  Row,
  Spin,
  Tag,
  Typography,
} from 'antd'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import type { AppError } from '@shared/api/problemDetail'
import ProdutoResumoCell from '@shared/ui/ProdutoResumoCell'
import ApontamentoModal from './ApontamentoModal'
import { SITUACAO_ORDEM, mudarOrdem, useOrdem, useOrdens, type SituacaoOrdem } from './ordens'
import { atrasada, hojeIso, porUrgencia, progresso } from './painel'
import { useAcao } from './queries'

const COLUNAS: SituacaoOrdem[] = ['PLANEJADA', 'LIBERADA', 'EM_PRODUCAO']
const LIMITE = 50
const ATUALIZAR_MS = 30_000

/** Chão de fábrica: cartões grandes para tablet, atualizados sozinhos. */
export default function PainelProducaoPage() {
  const { empresaAtivaId, authorities } = useAuth()
  const [apontando, setApontando] = useState<number>()

  if (!empresaAtivaId) return <Alert type="info" showIcon title="Selecione uma empresa." />

  return (
    <Flex vertical gap={16}>
      <Typography.Title level={3} style={{ margin: 0 }}>
        Painel de produção
      </Typography.Title>
      <Row gutter={[16, 16]}>
        {COLUNAS.map((situacao) => (
          <Col key={situacao} xs={24} md={8}>
            <Coluna
              empresaId={empresaAtivaId}
              situacao={situacao}
              podeGerenciar={hasAuthority(authorities, 'PRODUCAO_GERENCIAR')}
              onApontar={setApontando}
            />
          </Col>
        ))}
      </Row>
      {apontando !== undefined && (
        <Apontar id={apontando} onFechar={() => setApontando(undefined)} />
      )}
    </Flex>
  )
}

/** A lista não traz materiais nem operações: o apontamento precisa do detalhe. */
function Apontar({ id, onFechar }: { id: number; onFechar: () => void }) {
  const { data, error } = useOrdem(id)
  if (error)
    return (
      <Alert
        type="error"
        showIcon
        closable
        onClose={onFechar}
        title={(error as unknown as AppError).message}
      />
    )
  if (!data) return <Spin fullscreen />
  return <ApontamentoModal ordem={data} onFechar={onFechar} />
}

function Coluna({
  empresaId,
  situacao,
  podeGerenciar,
  onApontar,
}: {
  empresaId: number
  situacao: SituacaoOrdem
  podeGerenciar: boolean
  onApontar: (id: number) => void
}) {
  const navigate = useNavigate()
  const { message } = App.useApp()
  const liberar = useAcao(mudarOrdem)
  const { data, isLoading, error } = useOrdens(empresaId, situacao, 0, LIMITE, ATUALIZAR_MS)
  const ordens = porUrgencia(data?.conteudo ?? [])
  const hoje = hojeIso()
  const restantes = (data?.totalRegistros ?? 0) - ordens.length

  async function liberarOrdem(id: number) {
    try {
      await liberar.mutateAsync({ id, acao: 'liberar' })
    } catch (erro) {
      message.error((erro as AppError).message)
    }
  }

  return (
    <Flex vertical gap={12}>
      <Typography.Title level={5} style={{ margin: 0 }}>
        {SITUACAO_ORDEM[situacao].label} ({data?.totalRegistros ?? 0})
      </Typography.Title>
      {error && <Alert type="error" showIcon title={(error as unknown as AppError).message} />}
      {isLoading && <Spin />}
      {!isLoading && !error && !ordens.length && <Empty description="Nenhuma ordem" />}
      {ordens.map((o) => (
        <Card key={o.id} size="small">
          <Flex vertical gap={8}>
            <Flex justify="space-between" align="center">
              <Button
                type="link"
                style={{ padding: 0 }}
                onClick={() => navigate(`/producao/ordens/${o.id}`)}
              >
                Ordem {o.id}
              </Button>
              {o.dataPrevista && (
                <Tag color={atrasada(o, hoje) ? 'error' : 'default'}>
                  {atrasada(o, hoje) ? 'Atrasada ' : ''}
                  {o.dataPrevista.split('-').reverse().join('/')}
                </Tag>
              )}
            </Flex>
            <ProdutoResumoCell produtoId={o.produtoId} />
            <Typography.Text>
              {o.quantidadeProduzida} de {o.quantidadePlanejada}
              {o.quantidadeRefugo > 0 && ` · refugo ${o.quantidadeRefugo}`}
            </Typography.Text>
            <Progress percent={progresso(o)} />
            {podeGerenciar &&
              (situacao === 'PLANEJADA' ? (
                <Button
                  size="large"
                  block
                  loading={liberar.isPending}
                  onClick={() => liberarOrdem(o.id)}
                >
                  Liberar
                </Button>
              ) : (
                <Button type="primary" size="large" block onClick={() => onApontar(o.id)}>
                  Apontar produção
                </Button>
              ))}
          </Flex>
        </Card>
      ))}
      {restantes > 0 && (
        <Typography.Text type="secondary">Mais {restantes} em Ordens de produção.</Typography.Text>
      )}
    </Flex>
  )
}
