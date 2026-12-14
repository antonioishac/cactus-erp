import { useState } from 'react'
import { Card, Flex, Segmented, Skeleton, Statistic, Typography } from 'antd'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { usePosicaoCaixa, useTitulosEmAberto } from '@features/financeiro/queries'
import type { TipoTituloRelatorio } from '@features/financeiro/types'
import Linha from './Linha'
import { porPrazo, reais, type FaixaTitulos } from './resumo'

const { Text } = Typography

function Faixa({ titulo, faixa, alerta }: { titulo: string; faixa: FaixaTitulos; alerta?: boolean }) {
  return (
    <Card size="small" style={{ flex: 1, minWidth: 0 }}>
      <Text type="secondary">{titulo}</Text>
      <div>
        <Text strong type={alerta && faixa.quantidade > 0 ? 'danger' : undefined}>
          {reais(faixa.total)}
        </Text>
      </div>
      <Text type="secondary">{faixa.quantidade} título(s)</Text>
    </Card>
  )
}

export default function FinanceiroTab() {
  const { empresaAtivaId, authorities } = useAuth()
  const veCaixa = hasAuthority(authorities, 'CAIXA_CONSULTAR')
  const veTitulos = hasAuthority(authorities, 'FINANCEIRO_CONSULTAR')
  const [tipo, setTipo] = useState<TipoTituloRelatorio>('RECEBER')
  const hoje = dayjs().format('YYYY-MM-DD')
  const posicao = usePosicaoCaixa(veCaixa ? (empresaAtivaId ?? undefined) : undefined)
  const titulos = useTitulosEmAberto(
    veTitulos && empresaAtivaId
      ? { tipo, empresaId: empresaAtivaId, dataFim: dayjs().add(7, 'day').format('YYYY-MM-DD') }
      : undefined,
  )
  const prazo = porPrazo(titulos.data ?? [], hoje)

  return (
    <Flex vertical gap={12}>
      {veCaixa && (
        <Card>
          <Statistic title="Saldo em caixa e bancos" value={posicao.data ? reais(posicao.data.saldoGeral) : '—'} loading={posicao.isLoading} />
        </Card>
      )}
      {veTitulos && (
        <>
          <Segmented<TipoTituloRelatorio>
            block
            value={tipo}
            onChange={setTipo}
            options={[
              { value: 'RECEBER', label: 'A receber' },
              { value: 'PAGAR', label: 'A pagar' },
            ]}
          />
          {titulos.isLoading ? (
            <Skeleton active />
          ) : (
            <>
              <Flex gap={8}>
                <Faixa titulo="Vencidos" faixa={prazo.vencidos} alerta />
                <Faixa titulo="Hoje" faixa={prazo.hoje} />
                <Faixa titulo="7 dias" faixa={prazo.proximos7} />
              </Flex>
              <Card size="small">
                {prazo.lista.length === 0 && <Text type="secondary">Nada vencido nem a vencer em 7 dias</Text>}
                {prazo.lista.slice(0, 15).map((t) => (
                  <Linha
                    key={t.tituloId}
                    titulo={t.descricao ?? t.numeroDocumento ?? `Título #${t.tituloId}`}
                    detalhe={`Vence ${dayjs(t.dataVencimento).format('DD/MM/YYYY')}`}
                    alerta={t.dataVencimento < hoje}
                    valor={reais(t.valorSaldo)}
                  />
                ))}
                {prazo.lista.length > 15 && <Text type="secondary">e mais {prazo.lista.length - 15} título(s), no ERP completo</Text>}
              </Card>
            </>
          )}
        </>
      )}
    </Flex>
  )
}
