import { useState } from 'react'
import { useQueries } from '@tanstack/react-query'
import { Alert, Checkbox, Flex, InputNumber, Modal, Select, Table } from 'antd'
import dayjs from 'dayjs'
import { buscarProduto } from '@features/produtos/api'
import type { ProdutoResponse } from '@features/produtos/types'
import { FORMATOS, htmlEtiquetas, imprimirHtml, type FormatoEtiqueta } from './impressao'

export interface ItemEtiqueta {
  produtoId: number
  lote?: string
  validade?: string
  quantidade: number
}

const MAXIMO_POR_LINHA = 999

function opcoesCodigo(produto: ProdutoResponse) {
  const opcoes = [
    ...(produto.gtin ? [{ value: produto.gtin, label: `${produto.gtin} (GTIN)`, fator: 1 }] : []),
    ...(produto.codigosBarras ?? []).map((c) => ({ value: c.codigo, label: `${c.codigo} (${c.descricao || 'embalagem'} ×${c.fator})`, fator: c.fator })),
    { value: produto.codigoInterno, label: `${produto.codigoInterno} (código interno)`, fator: 1 },
  ]
  return opcoes.filter((o, i) => opcoes.findIndex((x) => x.value === o.value) === i)
}

export default function EtiquetasModal({ itens, onClose }: { itens: ItemEtiqueta[]; onClose: () => void }) {
  const [formato, setFormato] = useState<FormatoEtiqueta>('a4_24')
  const [comPreco, setComPreco] = useState(true)
  const [quantidades, setQuantidades] = useState<Record<number, number>>({})
  const [codigos, setCodigos] = useState<Record<number, string>>({})
  const produtos = useQueries({
    queries: itens.map((i) => ({ queryKey: ['etiquetas', 'produto', i.produtoId], queryFn: () => buscarProduto(i.produtoId) })),
  })

  const linhas = itens.map((item, indice) => {
    const produto = produtos[indice]?.data
    const opcoes = produto ? opcoesCodigo(produto) : []
    const codigo: string | undefined = codigos[indice] ?? opcoes[0]?.value
    const quantidade = quantidades[indice] ?? Math.min(Math.max(Math.round(item.quantidade), 0), MAXIMO_POR_LINHA)
    return { ...item, indice, produto, opcoes, codigo, quantidade }
  })
  const total = linhas.reduce((s, l) => s + l.quantidade, 0)

  function imprimir() {
    const etiquetas = linhas.flatMap((l) => {
      if (!l.produto || !l.codigo) return []
      const fator = l.opcoes.find((o) => o.value === l.codigo)?.fator ?? 1
      const preco = comPreco && l.produto.valorVenda != null ? l.produto.valorVenda * fator : undefined
      return [{ nome: l.produto.nome, codigo: l.codigo, preco, lote: l.lote, validade: l.validade, quantidade: l.quantidade }]
    })
    imprimirHtml(htmlEtiquetas(etiquetas, formato))
  }

  return (
    <Modal
      open
      width={820}
      title="Imprimir etiquetas"
      okText={`Imprimir ${total}`}
      cancelText="Fechar"
      okButtonProps={{ disabled: total === 0 || produtos.some((p) => p.isLoading) }}
      onOk={imprimir}
      onCancel={onClose}
    >
      <Flex vertical gap={12}>
        <Flex gap={12} align="center" wrap="wrap">
          <Select<FormatoEtiqueta>
            style={{ width: 280 }}
            value={formato}
            onChange={setFormato}
            options={Object.entries(FORMATOS).map(([value, f]) => ({ value: value as FormatoEtiqueta, label: f.rotulo }))}
          />
          <Checkbox checked={comPreco} onChange={(e) => setComPreco(e.target.checked)}>
            Mostrar preço de venda
          </Checkbox>
        </Flex>
        {produtos.some((p) => p.isError) && <Alert type="error" showIcon message="Não foi possível carregar todos os produtos." />}
        <Table
          rowKey="indice"
          size="small"
          pagination={false}
          scroll={{ y: 360 }}
          loading={produtos.some((p) => p.isLoading)}
          dataSource={linhas}
          columns={[
            {
              title: 'Produto',
              render: (_, l) => (
                <>
                  {l.produto?.nome ?? `#${l.produtoId}`}
                  {l.lote && ` · Lote ${l.lote}`}
                  {l.validade && ` · Val. ${dayjs(l.validade).format('DD/MM/YYYY')}`}
                </>
              ),
            },
            {
              title: 'Código',
              width: 280,
              render: (_, l) => (
                <Select style={{ width: '100%' }} value={l.codigo} options={l.opcoes} onChange={(v) => setCodigos((c) => ({ ...c, [l.indice]: v }))} />
              ),
            },
            {
              title: 'Etiquetas',
              width: 100,
              render: (_, l) => (
                <InputNumber
                  min={0}
                  max={MAXIMO_POR_LINHA}
                  precision={0}
                  value={l.quantidade}
                  onChange={(v) => setQuantidades((q) => ({ ...q, [l.indice]: v ?? 0 }))}
                />
              ),
            },
          ]}
        />
      </Flex>
    </Modal>
  )
}
