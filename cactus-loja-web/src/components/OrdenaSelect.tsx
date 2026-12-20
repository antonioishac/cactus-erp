"use client";
import type { ReactNode } from "react";

export const ORDENS: { valor: string; rotulo: string }[] = [
  { valor: "RELEVANCIA", rotulo: "Relevância" },
  { valor: "MAIS_VENDIDOS", rotulo: "Mais vendidos" },
  { valor: "MENOR_PRECO", rotulo: "Menor preço" },
  { valor: "MAIOR_PRECO", rotulo: "Maior preço" },
  { valor: "MELHOR_AVALIADOS", rotulo: "Melhor avaliados" },
  { valor: "LANCAMENTOS", rotulo: "Lançamentos" },
  { valor: "MAIOR_DESCONTO", rotulo: "Maior desconto" },
];

/** Ordenação: formulário GET que reenvia os filtros atuais (campos ocultos) e troca "ordem". */
export function OrdenaSelect({ atual, ocultos }: { atual: string; ocultos: [string, string][] }): ReactNode {
  return (
    <form method="get" action="/produtos" className="ordena" onChange={(e) => e.currentTarget.requestSubmit()}>
      {ocultos.map(([k, v], i) => (
        <input key={i} type="hidden" name={k} value={v} />
      ))}
      <label htmlFor="ordem">Ordenar por</label>
      <select id="ordem" name="ordem" defaultValue={atual}>
        {ORDENS.map((o) => (
          <option key={o.valor} value={o.valor}>{o.rotulo}</option>
        ))}
      </select>
      <noscript><button type="submit" className="botao sec">OK</button></noscript>
    </form>
  );
}
