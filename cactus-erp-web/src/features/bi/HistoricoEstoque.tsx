import { Card, Empty, Flex } from 'antd'
import { useQuery } from '@tanstack/react-query'
import dayjs from 'dayjs'
import { GraficoArea, GraficoBarras } from '@features/dashboard/graficos'
import { biApi } from '@shared/api/httpClients'
import { moeda } from '@shared/format/moeda'

interface Historico {
  dias: { data: string; valorEstoque: number | null; cmv: number }[]
  meses: { mes: string; giro: number | null }[]
}

/** Só renderizar para quem vê custo: a API exige CUSTO_CONSULTAR. */
export default function HistoricoEstoque({ empresaId }: { empresaId: number }) {
  const { data, isError } = useQuery({
    queryKey: ['bi-historico-estoque', empresaId],
    queryFn: async () =>
      (await biApi.get<Historico>('/api/v1/indicadores/estoque/historico', { params: { empresaId } })).data,
  })
  const pontos = (data?.dias ?? []).flatMap((d) =>
    d.valorEstoque == null ? [] : [{ rotulo: dayjs(d.data).format('DD/MM/YY'), valores: [d.valorEstoque] }],
  )
  const giros = (data?.meses ?? []).flatMap((m) =>
    m.giro == null ? [] : [{ nome: dayjs(`${m.mes}-01`).format('MM/YYYY'), valor: m.giro }],
  )

  return (
    <Flex gap={12} wrap>
      <Card size="small" title="Valor do estoque (12 meses)" style={{ flex: 2, minWidth: 320 }}>
        {pontos.length ? (
          <GraficoArea pontos={pontos} series={[{ nome: 'Valor', cor: '#047857' }]} formato={moeda} />
        ) : (
          <Empty description={isError ? 'Não foi possível carregar o histórico.' : 'Sem carga diária ainda.'} />
        )}
      </Card>
      <Card size="small" title="Giro por mês" style={{ flex: 1, minWidth: 240 }}>
        {giros.length ? (
          <GraficoBarras itens={giros} formato={(n) => n.toLocaleString('pt-BR')} numerar={false} />
        ) : (
          <Empty description="Sem dado." />
        )}
      </Card>
    </Flex>
  )
}
