"use client";
import { ImagemLoja } from "@/components/ImagemLoja";
import Link from "next/link";
import { useEffect, useState } from "react";
import type { Banner } from "@/lib/api";
import { IcSeta } from "@/components/Icones";

/** Banner principal da home. Vários banners viram carrossel (troca a cada 6 s, pausa ao passar o mouse ou focar). */
export function BannerHero({ banners }: { banners: Banner[] }) {
  const [i, setI] = useState(0);
  const [pausa, setPausa] = useState(false);
  // O 1º slide já nasce visível e sem fade (é o LCP); a transição só liga depois da primeira troca.
  const [animar, setAnimar] = useState(false);
  const ir = (f: (a: number) => number) => { setAnimar(true); setI(f); };
  const n = banners.length;

  useEffect(() => {
    if (n < 2 || pausa || window.matchMedia("(prefers-reduced-motion: reduce)").matches) return;
    const t = setInterval(() => { setAnimar(true); setI((a) => (a + 1) % n); }, 6000);
    return () => clearInterval(t);
  }, [n, pausa]);

  return (
    <div
      className={`hero-principal banner${animar ? " anima" : ""}`}
      onMouseEnter={() => setPausa(true)}
      onMouseLeave={() => setPausa(false)}
      onFocus={() => setPausa(true)}
      onBlur={() => setPausa(false)}
      aria-roledescription="carrossel"
      aria-label="Destaques da loja"
    >
      {banners.map((b, k) => {
        const ativo = k === i;
        const externo = b.link && /^https?:\/\//i.test(b.link);
        return (
          <div key={b.id} className={`slide${ativo ? " ativo" : ""}`} aria-hidden={!ativo} role="group" aria-label={`${k + 1} de ${n}`}>
            {b.temImagem && (
              <ImagemLoja className="slide-img" src={`/banner/${b.id}?v=${encodeURIComponent(b.versaoImagem ?? "")}`} alt="" fill sizes="(max-width: 1280px) 100vw, 1280px" priority={k === 0} fetchPriority={k === 0 ? "high" : "auto"} />
            )}
            <div className="slide-texto">
              <h2 className="titulo-hero">{b.titulo}</h2>
              {b.subtitulo && <p>{b.subtitulo}</p>}
              {b.link && b.textoBotao && (
                externo ? (
                  <a href={b.link} className="botao grande" tabIndex={ativo ? 0 : -1} rel="noreferrer">{b.textoBotao}</a>
                ) : (
                  <Link href={b.link} className="botao grande" tabIndex={ativo ? 0 : -1}>{b.textoBotao}</Link>
                )
              )}
            </div>
          </div>
        );
      })}
      {n > 1 && (
        <div className="slide-controles">
          <button type="button" className="icone-btn" aria-label="Banner anterior" onClick={() => ir((a) => (a - 1 + n) % n)}><IcSeta dir="e" /></button>
          <span className="pontos">
            {banners.map((b, k) => (
              <button key={b.id} type="button" className="nu ponto" aria-label={`Ir para o banner ${k + 1}`} aria-current={k === i} onClick={() => ir(() => k)} />
            ))}
          </span>
          <button type="button" className="icone-btn" aria-label="Próximo banner" onClick={() => ir((a) => (a + 1) % n)}><IcSeta /></button>
        </div>
      )}
    </div>
  );
}
