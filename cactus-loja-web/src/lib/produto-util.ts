// Funções puras de apresentação de produto (usáveis em Server e Client Components).
import type { Produto, Variante } from "@/lib/api";

export interface Preco {
  atual: number | null;
  de: number | null;
  desconto: number;
}

const preco = (v: Variante) => v.precoPromocional ?? v.precoVenda;

export function precoDe(p: Pick<Produto, "variantes" | "precoAPartirDe" | "precoDe" | "descontoPercentual">): Preco {
  // a API já entrega de/por/desconto; o cálculo pelas variantes é só reserva
  if (p.precoAPartirDe !== null && p.precoAPartirDe !== undefined && p.precoDe !== undefined) {
    const de = p.precoDe && p.precoDe > p.precoAPartirDe ? p.precoDe : null;
    return { atual: p.precoAPartirDe, de, desconto: de ? (p.descontoPercentual ?? Math.round((1 - p.precoAPartirDe / de) * 100)) : 0 };
  }
  const vs = p.variantes.filter((v) => v.disponivel);
  const base = vs.length ? vs : p.variantes;
  if (!base.length) return { atual: p.precoAPartirDe, de: null, desconto: 0 };
  const barata = base.reduce((a, b) => (preco(b) < preco(a) ? b : a));
  const atual = preco(barata);
  const de = barata.precoPromocional !== null && barata.precoVenda > atual ? barata.precoVenda : null;
  return { atual, de, desconto: de ? Math.round((1 - atual / de) * 100) : 0 };
}

export const variantesDisponiveis = (p: Pick<Produto, "variantes">) => p.variantes.filter((v) => v.disponivel);

/** Mapa de nomes de cor (pt-BR) para hex, usado nas bolinhas de filtro e de variante. */
const CORES: Record<string, string> = {
  preto: "#111827", branco: "#ffffff", cinza: "#9ca3af", prata: "#cbd5e1", grafite: "#374151", azul: "#2563eb",
  "azul marinho": "#1e3a8a", marinho: "#1e3a8a", verde: "#16a34a", vermelho: "#dc2626", rosa: "#ec4899",
  amarelo: "#facc15", laranja: "#f97316", roxo: "#7c3aed", bege: "#d6c3a1", marrom: "#7c4a2d", dourado: "#d4a017",
  vinho: "#7f1d1d", turquesa: "#14b8a6", nude: "#e8c4a8", off: "#f5f1e6", "off white": "#f5f1e6", "off-white": "#f5f1e6",
  creme: "#f3e9d2", lilás: "#c4b5fd", lilas: "#c4b5fd", ouro: "#d4a017", "rosé": "#e8a0a0", cobre: "#b45309",
};

export function corHex(nome: string): string | null {
  return CORES[nome.trim().toLowerCase()] ?? null;
}

export const ehCor = (atributo: string) => /^cor(es)?$/i.test(atributo.trim());

export const nota1 = (n: number) => n.toFixed(1).replace(".", ",");

export const moeda = (valor: number) => valor.toLocaleString("pt-BR", { style: "currency", currency: "BRL" });

/** "3x de R$ 10,00 sem juros" a partir das parcelas sem juros da configuração da loja; null quando não há parcelamento sem juros. */
export function textoParcelas(valor: number, parcelasSemJuros: number, parcelaMinima = 0): string | null {
  if (!Number.isFinite(parcelasSemJuros)) return null;
  // mesma regra do checkout: nenhuma parcela abaixo do mínimo da loja
  const n = parcelaMinima > 0 ? Math.min(parcelasSemJuros, Math.floor(valor / parcelaMinima)) : parcelasSemJuros;
  if (n < 2) return null;
  return `${n}x de ${moeda(valor / n)} sem juros`;
}

/** "Borda: Catupiry, Sabores: Calabresa · sem cebola" (vazio sem opções nem observação). */
export function detalheItem(i: { opcoes?: { grupo: string; nome: string }[]; observacao?: string | null }) {
  return [(i.opcoes ?? []).map((o) => `${o.grupo}: ${o.nome}`).join(", "), i.observacao].filter(Boolean).join(" · ");
}

/** Aviso de loja fechada, com a próxima abertura quando há horário. */
export function textoFechada(proxima?: string | null) {
  const d = proxima?.match(/^\d{4}-(\d\d)-(\d\d)T(\d\d:\d\d)/); // horário local da loja: sem converter fuso
  return `A loja está fechada agora${d ? ` (abre ${d[2]}/${d[1]} às ${d[3]})` : ""}. Você pode montar o carrinho e finalizar quando ela abrir.`;
}
