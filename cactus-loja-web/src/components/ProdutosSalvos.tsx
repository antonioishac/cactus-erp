"use client";
import Link from "next/link";
import { useEffect, useState } from "react";
import { CartaoProdutoVista, EsqueletoCartoes } from "@/components/CartaoProduto";
import { IcCoracao } from "@/components/Icones";
import type { Produto } from "@/lib/api";
import { useLista } from "@/lib/favoritos";

/** Produtos que moram no navegador (favoritos/vistos): busca os dados atuais por id e desenha os cards. */
export function ProdutosSalvos({ chave, vazio, excluir, limite = 8, trilho = false }: {
  chave: "favoritos" | "vistos";
  vazio?: boolean;
  excluir?: number;
  limite?: number;
  trilho?: boolean;
}) {
  const ids = useLista(chave).filter((i) => i !== excluir).slice(0, limite);
  const chaveIds = ids.join(",");
  const [produtos, setProdutos] = useState<Produto[] | null>(null);

  useEffect(() => {
    if (!chaveIds) {
      setProdutos([]);
      return;
    }
    const c = new AbortController();
    fetch(`/api/produtos?ids=${chaveIds}`, { signal: c.signal })
      .then((r) => (r.ok ? r.json() : []))
      .then((l: Produto[]) => setProdutos(chaveIds.split(",").map((id) => l.find((p) => p.id === Number(id))).filter((p): p is Produto => !!p)))
      .catch(() => {});
    return () => c.abort();
  }, [chaveIds]);

  if (produtos === null) return ids.length ? <EsqueletoCartoes n={Math.min(ids.length, 4)} /> : null;
  if (produtos.length === 0) {
    if (!vazio) return null;
    return (
      <div className="vazio">
        <span className="ilustra"><IcCoracao /></span>
        <h2>Você ainda não favoritou nada</h2>
        <p>Toque no coração dos produtos para guardá-los aqui. Eles ficam salvos neste navegador.</p>
        <Link href="/produtos" className="botao">Explorar produtos</Link>
      </div>
    );
  }
  return (
    <div className={trilho ? "trilho" : "grade"}>
      {produtos.map((p) => <CartaoProdutoVista key={p.id} p={p} />)}
    </div>
  );
}

/** Seção que some sozinha quando não há nada salvo. */
export function VistosRecentemente({ excluir }: { excluir?: number }) {
  const n = useLista("vistos").filter((i) => i !== excluir).length;
  if (n === 0) return null;
  return (
    <section className="secao" aria-labelledby="vistos-t">
      <div className="secao-cab"><h2 id="vistos-t">Vistos recentemente</h2></div>
      <ProdutosSalvos chave="vistos" excluir={excluir} limite={8} trilho />
    </section>
  );
}
