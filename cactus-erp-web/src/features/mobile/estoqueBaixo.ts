import type { SugestaoReposicao } from '@features/estoque/insights'

export interface ItemBaixo extends SugestaoReposicao {
  /** Saída média por dia × preço de venda; indefinido quando o preço é desconhecido. */
  vendaPorDia?: number
  /** Saída média por dia × margem; indefinido sem custo (ou sem CUSTO_CONSULTAR). */
  lucroPorDia?: number
}

/** Data de adiamento usada para "Ignorar": o item só volta se o usuário trouxer de volta. */
export const SEMPRE = '9999-12-31'

/** Maior lucro perdido primeiro; sem custo, pela venda em risco; sem preço, pela saída diária, no fim. */
export function ordenarPorLucroPerdido(
  sugestoes: SugestaoReposicao[],
  precos: Map<number, number | undefined>,
  custos: Map<number, number | undefined> = new Map(),
): ItemBaixo[] {
  return sugestoes
    .map((s) => {
      const preco = precos.get(s.produtoId)
      const custo = custos.get(s.produtoId)
      return {
        ...s,
        vendaPorDia: preco ? s.consumoDiario * preco : undefined,
        lucroPorDia: preco && custo ? s.consumoDiario * (preco - custo) : undefined,
      }
    })
    .sort(
      (a, b) =>
        (b.lucroPorDia ?? -Infinity) - (a.lucroPorDia ?? -Infinity) ||
        (b.vendaPorDia ?? -1) - (a.vendaPorDia ?? -1) ||
        b.consumoDiario - a.consumoDiario,
    )
}

/** produtoId → data (AAAA-MM-DD) em que o item volta para a lista. Vale só neste aparelho. */
export type Adiados = Record<string, string>

export function adiadosVigentes(adiados: Adiados, hoje: string): Adiados {
  return Object.fromEntries(Object.entries(adiados).filter(([, ate]) => ate > hoje))
}

const CHAVE = 'cactus.mobile.adiados'

export function lerAdiados(empresaId: number, hoje: string): Adiados {
  try {
    return adiadosVigentes(JSON.parse(localStorage.getItem(`${CHAVE}.${empresaId}`) ?? '{}') ?? {}, hoje)
  } catch {
    return {}
  }
}

export function gravarAdiados(empresaId: number, adiados: Adiados) {
  try {
    localStorage.setItem(`${CHAVE}.${empresaId}`, JSON.stringify(adiados))
  } catch {
    // modo privado: vale só enquanto a tela estiver aberta
  }
}
