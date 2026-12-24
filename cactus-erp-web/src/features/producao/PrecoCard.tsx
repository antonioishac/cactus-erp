import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Alert, App, Button, Card, Flex, Popconfirm, Select, Statistic } from 'antd'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import type { AppError } from '@shared/api/problemDetail'
import { duasCasas, moeda } from '@shared/format/moeda'
import * as api from './api'
import { useAcao, usePerfis, usePreco } from './queries'

export default function PrecoCard({ fichaId, empresaId }: { fichaId: number; empresaId: number }) {
  const { message } = App.useApp()
  const { authorities } = useAuth()
  const [perfilId, setPerfilId] = useState<number>()
  const { data: perfis } = usePerfis(empresaId)
  const { data: preco, error, isFetching } = usePreco(fichaId, perfilId)
  const aplicar = useAcao((v: { produtoId: number; valor: number }) =>
    api.aplicarPreco(v.produtoId, v.valor),
  )

  async function confirmar(produtoId: number, valor: number) {
    try {
      await aplicar.mutateAsync({ produtoId, valor })
      message.success('Preço de venda atualizado no produto.')
    } catch (erro) {
      message.error((erro as AppError).message)
    }
  }

  return (
    <Card title="Formação de preço" loading={isFetching}>
      <Flex gap={12} wrap="wrap" align="center" className="nao-imprimir">
        <Select<number>
          placeholder="Perfil de preço"
          style={{ width: 280 }}
          value={perfilId}
          onChange={setPerfilId}
          options={(perfis ?? [])
            .filter((p) => p.situacao === 'ATIVO')
            .map((p) => ({ value: p.id, label: p.nome }))}
        />
        <Link to="/producao/perfis-preco">Gerenciar perfis</Link>
      </Flex>
      {error && (
        <Alert
          type="error"
          showIcon
          title={(error as unknown as AppError).message}
          style={{ marginTop: 16 }}
        />
      )}
      {preco && (
        <>
          <Flex gap={32} wrap="wrap" style={{ margin: '16px 0' }}>
            <Statistic title="Custo unitário" value={moeda(preco.custoUnitario)} />
            <Statistic title="Preço sugerido" value={moeda(preco.precoSugerido)} />
            <Statistic title="Preço atual" value={moeda(preco.precoAtual)} />
            <Statistic
              title={`Lucro no preço atual (alvo ${duasCasas(preco.lucroAlvoPercentual)}%)`}
              value={
                preco.margemAtualPercentual === null
                  ? '—'
                  : `${duasCasas(preco.margemAtualPercentual)}%`
              }
            />
          </Flex>
          {!preco.completo && (
            <Alert
              type="warning"
              showIcon
              title="Sem preço sugerido: há insumo sem custo."
              description={preco.semCusto.join(', ')}
            />
          )}
          {preco.precoSugerido !== null && hasAuthority(authorities, 'CADASTRO_PRODUTO_EDITAR') && (
            <Popconfirm
              title={`Trocar o preço de venda para ${moeda(preco.precoSugerido)}?`}
              onConfirm={() => confirmar(preco.produtoId, preco.precoSugerido as number)}
            >
              <Button type="primary" loading={aplicar.isPending} className="nao-imprimir">
                Aplicar no produto
              </Button>
            </Popconfirm>
          )}
        </>
      )}
    </Card>
  )
}
