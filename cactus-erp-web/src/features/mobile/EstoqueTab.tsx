import { useState } from 'react'
import { Card, Flex, Select, Spin, Typography } from 'antd'
import { useBuscaProdutosParaSelecao, useSaldos } from '@features/estoque/queries'
import Linha from './Linha'

const { Text } = Typography

/** Consulta rápida: digite o nome e veja o saldo em cada depósito. */
export default function EstoqueTab() {
  const [termo, setTermo] = useState<string | undefined>(undefined)
  const [produtoId, setProdutoId] = useState<number | undefined>(undefined)
  const { data: produtos, isLoading } = useBuscaProdutosParaSelecao(termo)
  const saldos = useSaldos({ produtoId }, 0, 50)
  const lista = produtoId ? (saldos.data?.conteudo ?? []) : []

  return (
    <Flex vertical gap={12}>
      <Select
        size="large"
        allowClear
        showSearch
        filterOption={false}
        placeholder="Digite o nome do produto"
        notFoundContent={!termo || termo.length < 2 ? 'Digite ao menos 2 letras' : isLoading ? 'Buscando…' : 'Nenhum produto encontrado'}
        loading={isLoading && !!termo}
        value={produtoId}
        onSearch={setTermo}
        onChange={setProdutoId}
        options={produtos?.map((p) => ({ value: p.id, label: p.nome }))}
      />
      {produtoId && (
        <>
          <Card>
            <Text type="secondary">Disponível somando os depósitos</Text>
            <div>
              <Text strong style={{ fontSize: 24 }}>
                {lista.reduce((s, x) => s + x.quantidadeDisponivel, 0).toLocaleString('pt-BR')}
              </Text>
            </div>
          </Card>
          <Card size="small">
            {saldos.isLoading && <Spin />}
            {!saldos.isLoading && lista.length === 0 && <Text type="secondary">Sem saldo lançado</Text>}
            {lista.map((s) => (
              <Linha
                key={s.id}
                titulo={s.depositoNome}
                detalhe={s.quantidadeReservada > 0 ? `${s.quantidadeReservada.toLocaleString('pt-BR')} reservado(s)` : undefined}
                valor={s.quantidadeDisponivel.toLocaleString('pt-BR')}
              />
            ))}
          </Card>
        </>
      )}
    </Flex>
  )
}
