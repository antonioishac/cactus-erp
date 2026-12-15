import { useState } from 'react'
import { Alert, Badge, Button, Card, Drawer, Flex, Skeleton, Tag, Tooltip, Typography } from 'antd'
import { BellOutlined } from '@ant-design/icons'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import Linha from '@features/mobile/Linha'
import { lerLimiares } from '@features/mobile/limiares'
import { useAlertas } from '@features/mobile/useAlertas'
import { identificar, lerVistos, marcarVistos, novos } from '@features/mobile/vistos'

const { Text } = Typography

const PERMISSOES = [
  'ESTOQUE_CONSULTAR',
  'FINANCEIRO_CONSULTAR',
  'CAIXA_CONSULTAR',
  'FISCAL_CONSULTAR',
  'SINCRONIZACAO_CONSULTAR',
  'VENDAS_GERENCIAR',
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
  const { alertas, carregando, incompleto } = useAlertas(limiares)
  const naoVistos = novos(alertas, vistos)

  function fechar() {
    setAberta(false)
    // com fonte faltando, a lista está incompleta: não dá para esquecer o que já tinha sido visto
    if (!carregando && !incompleto) setVistos(marcarVistos(empresaId, alertas))
  }

  return (
    <>
      <Tooltip title="Alertas">
        <Badge count={carregando ? 0 : naoVistos.size} overflowCount={99} size="small">
          <Button type="text" aria-label="Alertas" icon={<BellOutlined />} onClick={() => setAberta(true)} />
        </Badge>
      </Tooltip>
      <Drawer title="Alertas" open={aberta} onClose={fechar} size={460}>
        {carregando ? (
          <Skeleton active paragraph={{ rows: 6 }} />
        ) : (
          <Flex vertical gap={12}>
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
