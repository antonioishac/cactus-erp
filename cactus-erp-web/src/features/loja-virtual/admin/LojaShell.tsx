import { useState, type ReactNode } from 'react'
import { Card, Empty, Flex, Typography } from 'antd'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import SeletorLoja from '../SeletorLoja'
import { useTodasLojas } from '../queries'

const { Title, Text } = Typography

interface Props {
  titulo: string
  descricao?: string
  extra?: ReactNode
  children: (ctx: { lojaId: number; podeGerenciar: boolean }) => ReactNode
}

/** Moldura comum das telas de administração da loja: título, seletor de loja (automático com 1 só) e permissão. */
export default function LojaShell({ titulo, descricao, extra, children }: Props) {
  const { authorities } = useAuth()
  const podeGerenciar = hasAuthority(authorities, 'LOJA_GERENCIAR')
  const [escolhida, setEscolhida] = useState<number | undefined>(undefined)
  const { data: lojas } = useTodasLojas()
  const lojaId = escolhida ?? (lojas?.length === 1 ? lojas[0]?.id : undefined)
  return (
    <Flex vertical gap={16}>
      <Flex justify="space-between" align="center" wrap gap={12}>
        <div>
          <Title level={3} style={{ margin: 0 }}>
            {titulo}
          </Title>
          {descricao && <Text type="secondary">{descricao}</Text>}
        </div>
        <Flex gap={8} align="center">
          {extra}
          <SeletorLoja value={lojaId} onChange={setEscolhida} />
        </Flex>
      </Flex>
      {lojaId === undefined ? (
        <Card>
          <Empty description="Selecione uma loja" />
        </Card>
      ) : (
        children({ lojaId, podeGerenciar })
      )}
    </Flex>
  )
}
