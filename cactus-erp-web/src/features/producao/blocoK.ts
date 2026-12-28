export interface LinhaK {
  ordemId: number
  produtoId: number
  codigo: string | null
  nome: string | null
  unidade: string | null
  quantidade: number
}

export interface BlocoKPrevia {
  k230: (LinhaK & { inicio: string; fim: string | null })[]
  k235: (LinhaK & { data: string; foraDoPlanejado: boolean })[]
  avisos: string[]
}

function texto(valor: string | null): string {
  // planilha trata célula iniciada por = + - @ como fórmula
  const v = valor ?? ''
  const seguro = /^[=+\-@]/.test(v) ? `'${v}` : v
  return `"${seguro.replaceAll('"', '""')}"`
}

function item(l: LinhaK): string {
  return [
    texto(l.codigo ?? String(l.produtoId)),
    texto(l.nome),
    texto(l.unidade),
    String(l.quantidade).replace('.', ','),
  ].join(';')
}

/** CSV de conferência (não é o leiaute do SPED). */
export function blocoKParaCsv(previa: BlocoKPrevia): string {
  return [
    'Registro;OP;Data inicial;Data final;Código;Item;Unidade;Quantidade',
    ...previa.k230.map((l) => `K230;${l.ordemId};${l.inicio};${l.fim ?? ''};${item(l)}`),
    ...previa.k235.map((l) => `K235;${l.ordemId};${l.data};;${item(l)}`),
  ].join('\r\n')
}
