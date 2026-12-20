"use client";
import { useEffect, useRef, useState, type ReactNode } from "react";
import { IcFechar, IcFiltro } from "@/components/Icones";

/**
 * Casca dos filtros: sidebar no desktop (envia sozinho ao mudar), bottom sheet no celular (envia em "Ver resultados").
 * O conteúdo é HTML de servidor dentro de um <form method="get">; sem JavaScript, o botão "Aplicar" resolve.
 */
export function PainelFiltros({ children, ativos, total }: { children: ReactNode; ativos: number; total: number }) {
  const [aberto, setAberto] = useState(false);
  const form = useRef<HTMLFormElement>(null);
  const espera = useRef<ReturnType<typeof setTimeout>>(undefined);

  useEffect(() => {
    if (!aberto) return;
    const antes = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    const tecla = (e: KeyboardEvent) => e.key === "Escape" && setAberto(false);
    window.addEventListener("keydown", tecla);
    return () => {
      document.body.style.overflow = antes;
      window.removeEventListener("keydown", tecla);
    };
  }, [aberto]);

  function mudou(e: React.FormEvent<HTMLFormElement>) {
    // No celular o comprador marca várias opções e aplica de uma vez.
    if (window.matchMedia("(max-width: 960px)").matches) return;
    const alvo = e.target as HTMLInputElement;
    clearTimeout(espera.current);
    espera.current = setTimeout(() => form.current?.requestSubmit(), alvo.type === "number" || alvo.type === "text" ? 700 : 80);
  }

  return (
    <div className="filtros-col">
      <button type="button" className="botao sec abre-filtros" onClick={() => setAberto(true)} aria-haspopup="dialog">
        <IcFiltro width={18} height={18} /> Filtros{ativos > 0 ? ` (${ativos})` : ""}
      </button>
      <div className={`cortina-painel${aberto ? " aberto" : ""}`} onClick={() => setAberto(false)} aria-hidden="true" />
      <aside className={`painel${aberto ? " aberto" : ""}`} aria-label="Filtros" role={aberto ? "dialog" : undefined} aria-modal={aberto || undefined}>
        <div className="painel-cab">
          <strong>Filtros</strong>
          <button type="button" className="icone-btn painel-fecha" onClick={() => setAberto(false)} aria-label="Fechar filtros"><IcFechar /></button>
        </div>
        <form ref={form} method="get" action="/produtos" onChange={mudou} className="painel-corpo" onSubmit={() => setAberto(false)}>
          {children}
          <noscript><div style={{ padding: 18 }}><button type="submit" className="botao bloco">Aplicar filtros</button></div></noscript>
          <div className="painel-rodape">
            <button type="submit" className="botao">Ver {total} {total === 1 ? "resultado" : "resultados"}</button>
          </div>
        </form>
      </aside>
    </div>
  );
}
