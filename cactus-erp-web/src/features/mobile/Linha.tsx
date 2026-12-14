import { Flex, Typography, theme } from 'antd'

const { Text } = Typography

/** Linha de lista para telas estreitas: texto à esquerda, valor à direita. */
export default function Linha({ titulo, detalhe, valor, alerta }: { titulo: string; detalhe?: string; valor: string; alerta?: boolean }) {
  const { token } = theme.useToken()
  return (
    <Flex justify="space-between" align="center" gap={8} style={{ paddingBlock: 8, borderBottom: `1px solid ${token.colorSplit}` }}>
      <div style={{ minWidth: 0 }}>
        <Text strong>{titulo}</Text>
        {detalhe && (
          <div>
            <Text type={alerta ? 'danger' : 'secondary'}>{detalhe}</Text>
          </div>
        )}
      </div>
      <Text strong style={{ whiteSpace: 'nowrap' }}>
        {valor}
      </Text>
    </Flex>
  )
}
