import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { Button, Modal, Table, Tag, Typography } from 'antd'
import { producaoApi } from '@shared/api/httpClients'
import ProdutoSelect from './ProdutoSelect'
import { TIPO_FICHA_LABEL, type TipoFicha } from './types'

interface Uso {
  fichaId: number
  produtoId: number
  descricao: string
  versao: number
  tipo: TipoFicha
  direto: boolean
  consumoPorUnidade: number
}

export default function OndeUsadoModal({ empresaId }: { empresaId: number }) {
  const [aberto, setAberto] = useState(false)
  const [insumo, setInsumo] = useState<number>()
  const usos = useQuery({
    queryKey: ['onde-usado', empresaId, insumo],
    queryFn: async () =>
      (await producaoApi.get<Uso[]>('/api/v1/fichas/onde-usado', { params: { empresaId, produtoId: insumo } }))
        .data,
    enabled: aberto && insumo !== undefined,
  })

  return (
    <>
      <Button onClick={() => setAberto(true)}>Onde é usado</Button>
      <Modal title="Onde o insumo é usado" open={aberto} width={720} footer={null} onCancel={() => setAberto(false)}>
        <ProdutoSelect value={insumo} onChange={setInsumo} placeholder="Busque o insumo" />
        <Typography.Paragraph type="secondary" style={{ marginTop: 8 }}>
          Fichas ativas e vigentes. O consumo é por unidade do produto, com perdas, na unidade de estoque do insumo.
        </Typography.Paragraph>
        {usos.isError && <Typography.Text type="danger">Não foi possível consultar.</Typography.Text>}
        <Table<Uso>
          rowKey="fichaId"
          size="small"
          loading={usos.isFetching}
          dataSource={usos.data}
          scroll={{ x: true }}
          columns={[
            {
              title: 'Ficha',
              render: (_, u) => (
                <Link to={`/producao/fichas/${u.fichaId}`}>
                  {u.descricao} (v{u.versao})
                </Link>
              ),
            },
            { title: 'Tipo', render: (_, u) => TIPO_FICHA_LABEL[u.tipo] },
            { title: 'Uso', render: (_, u) => <Tag>{u.direto ? 'Direto' : 'Via subficha'}</Tag> },
            { title: 'Consumo por unidade', render: (_, u) => u.consumoPorUnidade.toLocaleString('pt-BR') },
          ]}
        />
      </Modal>
    </>
  )
}
