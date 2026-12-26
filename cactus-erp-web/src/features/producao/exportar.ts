import { ORIGEM_CUSTO_LABEL, type Custo, type CustoNo } from './types'

function numero(valor: number | null): string {
  return valor === null ? '' : String(valor).replace('.', ',')
}

function texto(valor: string): string {
  // planilha trata célula iniciada por = + - @ como fórmula
  const seguro = /^[=+\-@]/.test(valor) ? `'${valor}` : valor
  return `"${seguro.replaceAll('"', '""')}"`
}

function linhas(nos: CustoNo[], nivel: number): string[] {
  return nos.flatMap((n) => [
    [
      String(nivel),
      texto(n.codigoInterno),
      texto(n.nome),
      numero(n.quantidade),
      texto(n.unidade),
      numero(n.perdaPercentual),
      numero(n.custoUnitario),
      numero(n.custoTotal),
      texto(ORIGEM_CUSTO_LABEL[n.origem]),
    ].join(';'),
    ...linhas(n.componentes, nivel + 1),
  ])
}

/** CSV (separador ";" e decimal com vírgula) da árvore de custo, para planilha. */
export function custoParaCsv(custo: Custo): string {
  return [
    'Nível;Código;Insumo;Quantidade;Unidade;Perda %;Custo unitário;Custo total;Origem',
    ...linhas(custo.componentes, 1),
    ...(custo.operacoes ?? []).map(
      (o) =>
        `1;;${texto(`${o.descricao} (${o.centro})`)};${numero(o.minutos)};"min";;;${numero(o.custoTotal)};"Operação"`,
    ),
    `;;${texto(custo.completo ? 'Total' : 'Total PARCIAL (há insumo sem custo)')};${numero(custo.quantidade)};${texto(custo.unidade)};;${numero(custo.custoUnitario)};${numero(custo.custoTotal)};`,
  ].join('\r\n')
}

export function baixarCsv(nome: string, conteudo: string) {
  const url = URL.createObjectURL(
    new Blob(['\uFEFF', conteudo], { type: 'text/csv;charset=utf-8' }),
  )
  const link = document.createElement('a')
  link.href = url
  link.download = nome
  link.click()
  URL.revokeObjectURL(url)
}
