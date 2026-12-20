"use client";
import Link from "next/link";
import { createPortal } from "react-dom";
import { useEffect, useRef, useState } from "react";
import { IcFechar, IcMenu } from "@/components/Icones";
import { TemaBotao } from "@/components/TemaBotao";

export function MenuMobile({ nome, categorias }: { nome: string; categorias: { id: number; nome: string }[] }) {
  const [aberto, setAberto] = useState(false);
  const [montado, setMontado] = useState(false);
  useEffect(() => setMontado(true), []);
  const fechar = useRef<HTMLButtonElement>(null);

  useEffect(() => {
    if (!aberto) return;
    fechar.current?.focus();
    const antes = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    const tecla = (e: KeyboardEvent) => e.key === "Escape" && setAberto(false);
    window.addEventListener("keydown", tecla);
    return () => {
      document.body.style.overflow = antes;
      window.removeEventListener("keydown", tecla);
    };
  }, [aberto]);

  const sai = () => setAberto(false);
  return (
    <>
      <button type="button" className="icone-btn so-mobile" aria-label="Abrir menu" aria-expanded={aberto} onClick={() => setAberto(true)}>
        <IcMenu />
      </button>
      {aberto && montado && createPortal(
        <>
          <div className="cortina" onClick={sai} aria-hidden="true" />
          <aside className="gaveta esq" role="dialog" aria-modal="true" aria-label="Menu">
            <header>
              <strong style={{ fontSize: "1.1rem" }}>{nome}</strong>
              <button ref={fechar} type="button" className="icone-btn" onClick={sai} aria-label="Fechar menu"><IcFechar /></button>
            </header>
            <nav className="corpo menu-lista" aria-label="Menu principal">
              <Link href="/" onClick={sai}>Início</Link>
              <Link href="/produtos" onClick={sai}>Todos os produtos</Link>
              <Link href="/produtos?promocao=1" onClick={sai}>Ofertas</Link>
              <p className="rotulo suave" style={{ padding: "18px 4px 4px", fontSize: ".75rem", textTransform: "uppercase", letterSpacing: ".06em", fontWeight: 700 }}>Categorias</p>
              {categorias.map((c) => (
                <Link key={c.id} href={`/produtos?categoria=${c.id}`} onClick={sai}>{c.nome}</Link>
              ))}
              <p className="rotulo suave" style={{ padding: "18px 4px 4px", fontSize: ".75rem", textTransform: "uppercase", letterSpacing: ".06em", fontWeight: 700 }}>Minha conta</p>
              <Link href="/meus-pedidos" onClick={sai}>Meus pedidos</Link>
              <Link href="/favoritos" onClick={sai}>Favoritos</Link>
              <TemaBotao className="nu" rotulo />
            </nav>
          </aside>
        </>,
        document.body,
      )}
    </>
  );
}
