import { useState } from 'react'
import { Alert, App, Button, Flex, Select, Typography } from 'antd'
import { useBuscaProdutosParaSelecao } from '@features/estoque/queries'
import { useImportarDoErp, useTodasCategorias } from '../queries'
import type { ImportarProdutosResponse } from '../types'

/** Traz produtos do ERP para o catálogo da loja, sem recadastrar. */
export default function ImportarDoErp({ lojaId }: { lojaId: number }) {
  const { message } = App.useApp()
  const [categoriaId, setCategoriaId] = useState<number | undefined>(undefined)
  const [termo, setTermo] = useState<string | undefined>(undefined)
  const [escolhidos, setEscolhidos] = useState<{ value: number; label: string }[]>([])
  const [resultado, setResultado] = useState<ImportarProdutosResponse | null>(null)
  const { data: categorias } = useTodasCategorias(lojaId)
  const { data: produtos, isLoading } = useBuscaProdutosParaSelecao(termo)
  const importar = useImportarDoErp(lojaId)
  const nomeDe = (id: number) => escolhidos.find((e) => e.value === id)?.label ?? `Produto #${id}`

  async function executar() {
    if (categoriaId === undefined) return
    try {
      const r = await importar.mutateAsync({ categoriaId, produtoIds: escolhidos.map((e) => e.value) })
      setResultado(r)
      message.success(`${r.importados} produto(s) importado(s), inativos até você publicar.`)
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao importar.')
    }
  }

  return (
    <Flex vertical gap={8}>
      <Typography.Text strong>Importar produtos do ERP</Typography.Text>
      <Select
        placeholder="Categoria da loja"
        value={categoriaId}
        onChange={setCategoriaId}
        options={categorias?.map((c) => ({ value: c.id, label: c.nome }))}
      />
      <Select
        mode="multiple"
        labelInValue
        showSearch
        filterOption={false}
        maxCount={100}
        placeholder="Digite o nome do produto"
        value={escolhidos}
        loading={isLoading && !!termo}
        onSearch={setTermo}
        onChange={(v) => {
          setEscolhidos(v)
          setResultado(null)
        }}
        options={produtos?.map((p) => ({ value: p.id, label: p.nome }))}
      />
      <Button
        onClick={executar}
        loading={importar.isPending}
        disabled={categoriaId === undefined || escolhidos.length === 0}
      >
        Importar
      </Button>
      {resultado && resultado.ignorados.length > 0 && (
        <Alert
          type="warning"
          title="Não importados"
          description={resultado.ignorados.map((i) => (
            <div key={i.produtoId}>
              {nomeDe(i.produtoId)}: {i.motivo}
            </div>
          ))}
        />
      )}
    </Flex>
  )
}
