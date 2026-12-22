"use client";
import { useCallback, useState } from "react";
import { ImagemLoja } from "@/components/ImagemLoja";
import { IcImagem, IcSeta } from "@/components/Icones";

/** Galeria com miniaturas, setas, teclado e zoom que segue o mouse (toque: toca para ampliar). */
export function Galeria({ imagens, nome }: { imagens: number[]; nome: string }) {
  const [i, setI] = useState(0);
  const [zoom, setZoom] = useState(false);
  const [origem, setOrigem] = useState("50% 50%");
  const n = imagens.length;
  const ir = useCallback((d: number) => setI((a) => (a + d + n) % n), [n]);

  if (n === 0) {
    return (
      <div className="galeria" style={{ gridTemplateColumns: "1fr" }}>
        <div className="palco" style={{ cursor: "default" }}><div className="foto-vazia" role="img" aria-label={`${nome} (sem foto)`}><IcImagem /></div></div>
      </div>
    );
  }

  return (
    <div className="galeria" aria-roledescription="galeria de imagens">
      {n > 1 && (
        <div className="miniaturas" role="tablist" aria-label="Fotos do produto">
          {imagens.map((id, k) => (
            <button key={id} type="button" role="tab" aria-selected={k === i} aria-current={k === i} aria-label={`Foto ${k + 1} de ${n}`} onClick={() => { setI(k); setZoom(false); }}>
              <ImagemLoja src={`/imagens/${id}`} alt="" width={76} height={76} sizes="76px" />
            </button>
          ))}
        </div>
      )}
      <div
        className={`palco${zoom ? " zoom" : ""}`}
        onClick={() => setZoom((z) => !z)}
        onMouseMove={(e) => {
          if (!zoom) return;
          const r = e.currentTarget.getBoundingClientRect();
          setOrigem(`${((e.clientX - r.left) / r.width) * 100}% ${((e.clientY - r.top) / r.height) * 100}%`);
        }}
        onMouseLeave={() => setZoom(false)}
        onKeyDown={(e) => {
          if (e.key === "ArrowRight") ir(1);
          if (e.key === "ArrowLeft") ir(-1);
          if (e.key === "Enter" || e.key === " ") { e.preventDefault(); setZoom((z) => !z); }
        }}
        tabIndex={0}
        role="button"
        aria-label={`${nome}: foto ${i + 1} de ${n}. ${zoom ? "Ative para reduzir." : "Passe o mouse ou toque para ampliar"}`}
      >
        <ImagemLoja src={`/imagens/${imagens[i]}`} alt="" style={{ transformOrigin: origem }} width={720} height={720} sizes="(max-width: 900px) 100vw, 640px" priority quality={85} />
        {!zoom && <span className="dica">Passe o mouse ou toque para ampliar</span>}
        {n > 1 && (
          <>
            <span className="seta ant" role="presentation" onClick={(e) => { e.stopPropagation(); ir(-1); }}><IcSeta dir="e" width={20} height={20} /></span>
            <span className="seta prox" role="presentation" onClick={(e) => { e.stopPropagation(); ir(1); }}><IcSeta width={20} height={20} /></span>
          </>
        )}
      </div>
    </div>
  );
}
