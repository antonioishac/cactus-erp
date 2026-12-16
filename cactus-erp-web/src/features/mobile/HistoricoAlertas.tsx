import { useState } from 'react'
import { Alert, Button, Flex, List, Pagination, Skeleton, Switch, Tag, Typography } from 'antd'
import dayjs from 'dayjs'
import { useHistoricoAlertas, useMarcarAlertaLido } from './historico'
import { TIPO_ALERTA_LABEL } from './historicoModelo'

const { Text } = Typography

/** Histórico guardado no servidor: o que já apareceu para a empresa, com o que foi resolvido e o que ainda não li. */
export default function HistoricoAlertas({ empresaId }: { empresaId: number }) {
  const [pagina, setPagina] = useState(0)
  const [resolvidos, setResolvidos] = useState(false)
  const { data, isLoading, error } = useHistoricoAlertas(empresaId, pagina, resolvidos)
  const marcar = useMarcarAlertaLido()

  return (
    <Flex vertical gap={12}>
      <Flex align="center" gap={8}>
        <Switch
          size="small"
          checked={resolvidos}
          onChange={(v) => {
            setResolvidos(v)
            setPagina(0)
          }}
        />
        <Text type="secondary">Incluir os já resolvidos</Text>
      </Flex>
      {error && <Alert type="warning" showIcon title="Não foi possível carregar o histórico." />}
      {isLoading ? (
        <Skeleton active paragraph={{ rows: 5 }} />
      ) : (
        <List
          size="small"
          dataSource={data?.conteudo ?? []}
          locale={{ emptyText: 'Nenhum alerta no histórico ainda.' }}
          renderItem={(a) => (
            <List.Item
              actions={
                a.lido
                  ? undefined
                  : [
                      <Button key="lido" size="small" type="link" loading={marcar.isPending} onClick={() => marcar.mutate(a.id)}>
                        Marcar como lido
                      </Button>,
                    ]
              }
            >
              <List.Item.Meta
                title={
                  <Flex gap={6} wrap align="center">
                    <Text strong={!a.lido} type={a.grave && !a.resolvidoEm ? 'danger' : undefined}>
                      {a.titulo}
                    </Text>
                    {!a.lido && <Tag color="green">novo</Tag>}
                    {a.resolvidoEm && <Tag>resolvido</Tag>}
                  </Flex>
                }
                description={
                  <>
                    <Text type="secondary">{TIPO_ALERTA_LABEL[a.tipo] ?? a.tipo}</Text>
                    {a.detalhe && <Text type="secondary"> · {a.detalhe}</Text>}
                    <br />
                    <Text type="secondary">
                      Desde {dayjs(a.primeiraOcorrencia).format('DD/MM HH:mm')}
                      {a.resolvidoEm ? ` · resolvido ${dayjs(a.resolvidoEm).format('DD/MM HH:mm')}` : ''}
                    </Text>
                  </>
                }
              />
            </List.Item>
          )}
        />
      )}
      {data && data.totalPaginas > 1 && (
        <Pagination
          size="small"
          current={pagina + 1}
          pageSize={data.tamanhoPagina}
          total={data.totalRegistros}
          showSizeChanger={false}
          onChange={(p) => setPagina(p - 1)}
        />
      )}
    </Flex>
  )
}
