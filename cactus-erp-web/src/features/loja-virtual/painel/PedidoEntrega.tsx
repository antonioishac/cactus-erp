import { App, Button, Card, Flex, Select } from 'antd'
import dayjs from 'dayjs'
import { moeda } from '@shared/format/moeda'
import { FORMA_PAGAMENTO_LOJA_LABEL } from '../types'
import type { PedidoResponse } from '../types'
import { useAtribuicao, useAtribuir, useEntregadores } from './entregadorApi'

/** Abre uma janela só com a comanda (largura de bobina) e chama a impressão do navegador. */
function imprimirComanda(pedido: PedidoResponse, entregador: string | null | undefined) {
  const janela = window.open('', '_blank', 'width=380,height=640')
  if (!janela) return false
  const doc = janela.document
  doc.title = `Comanda ${pedido.id}`
  doc.body.style.cssText = 'font:13px monospace;width:72mm;margin:0 auto'
  // textContent: os dados do comprador nunca viram HTML
  const linha = (texto: string, estilo = '') => {
    const div = doc.createElement('div')
    div.textContent = texto
    div.style.cssText = estilo
    doc.body.appendChild(div)
  }
  const separador = () => linha('', 'border-top:1px dashed #000;margin:6px 0')

  linha(`PEDIDO #${pedido.id}`, 'font-size:18px;font-weight:bold')
  linha(dayjs(pedido.dataCriacao).format('DD/MM/YYYY HH:mm'))
  linha(pedido.clienteNome)
  linha(
    [pedido.logradouroEntrega, pedido.numeroEntrega, pedido.complementoEntrega, pedido.bairroEntrega, pedido.municipioEntrega]
      .filter(Boolean)
      .join(', '),
  )
  separador()
  for (const item of pedido.itens) {
    linha(`${Number(item.quantidade)}x ${item.nomeSnapshot}`, 'font-weight:bold')
    item.opcoes?.forEach((o) => linha(`  + ${o.nome}`))
    if (item.observacao) linha(`  Obs.: ${item.observacao}`)
  }
  separador()
  linha(`Frete: ${moeda(pedido.valorFrete)}`)
  linha(`TOTAL: ${moeda(pedido.valorTotal)}`, 'font-weight:bold')
  linha(`Pagamento: ${FORMA_PAGAMENTO_LOJA_LABEL[pedido.formaPagamento]}`)
  if (pedido.trocoPara) linha(`Troco para: ${moeda(pedido.trocoPara)}`)
  if (entregador) linha(`Entregador: ${entregador}`)
  janela.focus()
  janela.print()
  return true
}

export default function PedidoEntrega({ pedido, podeGerenciar }: { pedido: PedidoResponse; podeGerenciar: boolean }) {
  const { message } = App.useApp()
  const { data: atribuicao } = useAtribuicao(pedido.id)
  const { data: entregadores } = useEntregadores(pedido.lojaId)
  const atribuir = useAtribuir(pedido.id)
  const encerrado = ['ENTREGUE', 'CANCELADO', 'DEVOLVIDO'].includes(pedido.situacao)
  const retirada = pedido.servicoFrete === 'RETIRADA_NA_LOJA'

  return (
    <Card title="Entrega">
      <Flex gap={8} wrap align="center">
        {!retirada && (
          <Select
            allowClear
            placeholder="Atribuir entregador"
            style={{ width: 260 }}
            disabled={!podeGerenciar || encerrado}
            loading={atribuir.isPending}
            value={atribuicao?.entregadorId ?? undefined}
            options={entregadores
              ?.filter((e) => e.ativo || e.id === atribuicao?.entregadorId)
              .map((e) => ({ value: e.id, label: e.nome }))}
            onChange={(v?: number) =>
              atribuir.mutate(v ?? null, { onError: (erro) => message.error(erro.message) })
            }
          />
        )}
        <Button
          onClick={() => {
            if (!imprimirComanda(pedido, atribuicao?.entregadorNome)) message.error('Libere pop-ups para imprimir.')
          }}
        >
          Imprimir comanda
        </Button>
      </Flex>
    </Card>
  )
}
