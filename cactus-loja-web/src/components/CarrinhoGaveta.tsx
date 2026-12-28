"use client";
import Link from "next/link";
import { usePathname, useRouter, useSearchParams } from "next/navigation";
import { createPortal } from "react-dom";
import { useCallback, useEffect, useRef, useState } from "react";
import { alterarItem } from "@/lib/acoes";
import { IcCarrinho, IcFechar } from "@/components/Icones";
import { moeda } from "@/lib/produto-util";

export interface ItemMini {
  id: number;
  nome: string;
  sku: string;
  quantidade: number;
  precoUnitario: number;
  valorTotal: number;
  detalhe?: string;
}

/** Botão do carrinho no topo + gaveta lateral. Sem JavaScript o botão é um link para /carrinho. */
export function CarrinhoGaveta({ itens }: { itens: ItemMini[] }) {
  const [aberto, setAberto] = useState(false);
  const [montado, setMontado] = useState(false);
  const caminho = usePathname();
  const router = useRouter();
  const params = useSearchParams();
  const fechar = useRef<HTMLButtonElement>(null);
  const botao = useRef<HTMLAnchorElement>(null);
  const total = itens.reduce((s, i) => s + i.valorTotal, 0);
  const qtd = itens.reduce((s, i) => s + i.quantidade, 0);

  useEffect(() => setMontado(true), []);

  // "?mini=1" (vindo de adicionar ao carrinho) abre a gaveta e some da URL.
  useEffect(() => {
    if (params.get("mini") === "1") {
      setAberto(true);
      const p = new URLSearchParams(params.toString());
      p.delete("mini");
      const s = p.toString();
      router.replace(s ? `${caminho}?${s}` : caminho, { scroll: false });
    }
  }, [params, caminho, router]);

  const fecha = useCallback(() => {
    setAberto(false);
    botao.current?.focus();
  }, []);

  useEffect(() => {
    if (!aberto) return;
    fechar.current?.focus();
    const antes = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    // Esc fecha; Tab fica preso dentro da gaveta (WAI-ARIA dialog modal)
    const tecla = (e: KeyboardEvent) => {
      if (e.key === "Escape") return fecha();
      if (e.key !== "Tab") return;
      const gaveta = document.querySelector<HTMLElement>(".gaveta");
      const focaveis = gaveta?.querySelectorAll<HTMLElement>('a[href], button:not([disabled]), input:not([disabled]):not([type="hidden"]), select, textarea, [tabindex]:not([tabindex="-1"])');
      if (!focaveis?.length) return;
      const primeiro = focaveis[0];
      const ultimo = focaveis[focaveis.length - 1];
      const ativo = document.activeElement;
      if (!gaveta?.contains(ativo)) { e.preventDefault(); primeiro.focus(); }
      else if (e.shiftKey && ativo === primeiro) { e.preventDefault(); ultimo.focus(); }
      else if (!e.shiftKey && ativo === ultimo) { e.preventDefault(); primeiro.focus(); }
    };
    window.addEventListener("keydown", tecla);
    return () => {
      document.body.style.overflow = antes;
      window.removeEventListener("keydown", tecla);
    };
  }, [aberto, fecha]);


  return (
    <>
      <Link
        ref={botao}
        href="/carrinho"
        className="icone-btn"
        aria-label={`Carrinho, ${qtd} ${qtd === 1 ? "item" : "itens"}`}
        onClick={(e) => {
          if (montado) {
            e.preventDefault();
            setAberto(true);
          }
        }}
      >
        <IcCarrinho />
        {qtd > 0 && <span className="contador" aria-hidden="true">{qtd}</span>}
      </Link>
      {aberto && montado && createPortal(
        <>
          <div className="cortina" onClick={fecha} aria-hidden="true" />
          <aside className="gaveta" role="dialog" aria-modal="true" aria-label="Seu carrinho">
            <header>
              <h2 style={{ fontSize: "1.2rem" }}>Seu carrinho <span className="suave">({qtd})</span></h2>
              <button ref={fechar} type="button" className="icone-btn" onClick={fecha} aria-label="Fechar carrinho"><IcFechar /></button>
            </header>
            <div className="corpo">
              {itens.length === 0 ? (
                <div className="vazio" style={{ border: 0, marginTop: 24 }}>
                  <span className="ilustra"><IcCarrinho /></span>
                  <h2>Seu carrinho está vazio</h2>
                  <p>Adicione produtos para ver o resumo aqui.</p>
                  <Link href="/produtos" className="botao" onClick={fecha}>Explorar produtos</Link>
                </div>
              ) : (
                <>
                  {itens.map((i) => (
                    <form key={i.id} action={alterarItem} className="mini-item">
                      <input type="hidden" name="itemId" value={i.id} />
                      <input type="hidden" name="volta" value="origem" />
                      <span className="thumb" aria-hidden="true">{i.nome.charAt(0).toUpperCase()}</span>
                      <div style={{ display: "grid", gap: 6, minWidth: 0 }}>
                        <strong style={{ fontSize: ".95rem", lineHeight: 1.3 }}>{i.nome}</strong>
                        {i.detalhe && <span className="suave">{i.detalhe}</span>}
                        <span className="suave">{i.sku} · {moeda(i.precoUnitario)}</span>
                        <div className="linha">
                          <div className="stepper" role="group" aria-label={`Quantidade de ${i.nome}`}>
                            <button type="submit" name="quantidade" value={i.quantidade - 1} aria-label="Diminuir">−</button>
                            <input value={i.quantidade} readOnly aria-label="Quantidade" />
                            <button type="submit" name="quantidade" value={i.quantidade + 1} aria-label="Aumentar">+</button>
                          </div>
                          <button type="submit" name="quantidade" value={0} className="nu suave" style={{ textDecoration: "underline" }}>Remover</button>
                        </div>
                      </div>
                      <strong>{moeda(i.valorTotal)}</strong>
                    </form>
                  ))}
                </>
              )}
            </div>
            {itens.length > 0 && (
              <footer>
                <div className="linha" style={{ justifyContent: "space-between", fontSize: "1.1rem" }}>
                  <span>Subtotal</span>
                  <strong>{moeda(total)}</strong>
                </div>
                <p className="suave">Frete e cupom calculados no checkout.</p>
                <Link href="/checkout" className="botao grande bloco" onClick={() => setAberto(false)}>Finalizar compra</Link>
                <Link href="/carrinho" className="botao sec bloco" onClick={() => setAberto(false)}>Ver carrinho completo</Link>
              </footer>
            )}
          </aside>
        </>,
        document.body,
      )}
    </>
  );
}
