import { useState } from 'react'
import { Alert, Card, Collapse, Flex, InputNumber, Skeleton, Typography } from 'antd'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import Linha from './Linha'
import PreferenciasNotificacao from './PreferenciasNotificacao'
import { gravarLimiares, lerLimiares, validarLimiares, type Limiares } from './limiares'
import { useAlertas } from './useAlertas'

const { Text } = Typography

/** O que pede atenção hoje, calculado na hora. */
export default function AlertasTab() {
  const { authorities } = useAuth()
  const veEstoque = hasAuthority(authorities, 'ESTOQUE_CONSULTAR')
  const [limiares, setLimiares] = useState(lerLimiares)

  function ajustar(mudanca: Partial<Limiares>) {
    const novos = validarLimiares({ ...limiares, ...mudanca })
    setLimiares(novos)
    gravarLimiares(novos)
  }
  const { alertas, carregando, incompleto } = useAlertas(limiares)
  if (carregando) return <Skeleton active paragraph={{ rows: 6 }} />

  return (
    <Flex vertical gap={12}>
      {incompleto && <Alert type="warning" showIcon title="Parte dos alertas não pôde ser calculada." />}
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
      <PreferenciasNotificacao />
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
