import { Button, Card, Flex, Typography } from 'antd'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import HojeTab from './HojeTab'
import Linha from './Linha'
import ResumoDiaCard from './ResumoDiaCard'
import { reais } from './resumo'
import { useEstoqueBaixo } from './useEstoqueBaixo'

const { Text } = Typography

function FilaEstoque({ irPara }: { irPara: (aba: string) => void }) {
  const { itens, isLoading, error } = useEstoqueBaixo()
  const urgentes = (itens ?? []).filter((i) => i.urgencia === 'REPOR_AGORA')
  return (
    <Card size="small" title="Para decidir" loading={isLoading}>
      {error && <Text type="danger">Não foi possível consultar o estoque.</Text>}
      {!error && urgentes.length === 0 && <Text type="secondary">Nenhum produto para repor agora.</Text>}
      {urgentes.slice(0, 3).map((i) => (
        <Linha
          key={i.produtoId}
          titulo={i.produtoNome}
          detalhe={`dura ${i.diasCobertura.toLocaleString('pt-BR', { maximumFractionDigits: 1 })} dia(s)`}
          valor={i.vendaPorDia !== undefined ? `${reais(i.vendaPorDia)}/dia` : ''}
          alerta
        />
      ))}
      <Button type="primary" block style={{ marginTop: 8 }} onClick={() => irPara('repor')}>
        Ver estoque baixo ({itens?.length ?? 0})
      </Button>
    </Card>
  )
}

/** Fila de decisões e resumo do dia; cada parte aparece conforme a permissão. */
export default function InicioTab({ irPara }: { irPara: (aba: string) => void }) {
  const { authorities } = useAuth()
  return (
    <Flex vertical gap={12}>
      <ResumoDiaCard />
      {hasAuthority(authorities, 'ESTOQUE_CONSULTAR') && <FilaEstoque irPara={irPara} />}
      {hasAuthority(authorities, 'BI_CONSULTAR') && <HojeTab />}
    </Flex>
  )
}
