import { useState } from 'react'
import { App, Button, Card, Flex, InputNumber, Select, Statistic } from 'antd'
import type { AppError } from '@shared/api/problemDetail'
import { moeda } from '@shared/format/moeda'
import * as api from './api'
import type { Custo, CustoNo, Simulacao } from './types'

function insumos(nos: CustoNo[], acumulado: Map<number, string>) {
  for (const no of nos) {
    acumulado.set(no.produtoId, `${no.codigoInterno} — ${no.nome}`)
    insumos(no.componentes, acumulado)
  }
  return acumulado
}

/** "Se o insumo subir X%": não grava nada. */
export default function SimulacaoCard({ custo }: { custo: Custo }) {
  const { message } = App.useApp()
  const [produtoId, setProdutoId] = useState<number>()
  const [percentual, setPercentual] = useState<number | null>(10)
  const [resultado, setResultado] = useState<Simulacao>()

  async function simular() {
    if (!produtoId || percentual === null) return
    try {
      setResultado(
        await api.simularCusto(custo.fichaId, [{ produtoId, percentual }], custo.quantidade),
      )
    } catch (erro) {
      message.error((erro as AppError).message)
    }
  }

  return (
    <Card title="Simular variação de insumo" className="nao-imprimir">
      <Flex gap={12} wrap="wrap" align="center">
        <Select<number>
          showSearch={{ optionFilterProp: 'label' }}
          placeholder="Insumo"
          style={{ width: 320 }}
          value={produtoId}
          onChange={setProdutoId}
          options={[...insumos(custo.componentes, new Map())].map(([value, label]) => ({
            value,
            label,
          }))}
        />
        <InputNumber<number>
          value={percentual}
          onChange={setPercentual}
          min={-100}
          suffix="%"
          decimalSeparator=","
        />
        <Button onClick={simular} disabled={!produtoId || percentual === null}>
          Simular
        </Button>
      </Flex>
      {resultado && (
        <Flex gap={32} wrap="wrap" style={{ marginTop: 16 }}>
          <Statistic title="Custo unitário atual" value={moeda(resultado.atual.custoUnitario)} />
          <Statistic
            title="Custo unitário simulado"
            value={moeda(resultado.simulado.custoUnitario)}
          />
          <Statistic
            title="Variação"
            value={moeda(resultado.variacaoUnitaria)}
            suffix={
              resultado.variacaoPercentual === null ? '' : `(${resultado.variacaoPercentual}%)`
            }
          />
        </Flex>
      )}
    </Card>
  )
}
