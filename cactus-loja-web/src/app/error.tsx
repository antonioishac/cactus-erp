"use client";
import { IcAlerta } from "@/components/Icones";

export default function Erro({ reset }: { error: Error; reset: () => void }) {
  return (
    <div className="vazio" role="alert" style={{ marginTop: 24 }}>
      <span className="ilustra"><IcAlerta /></span>
      <h1 style={{ fontSize: "1.6rem" }}>Não conseguimos carregar agora</h1>
      <p>Foi um problema momentâneo do nosso lado. Seus itens do carrinho continuam guardados.</p>
      <button type="button" className="botao grande" onClick={reset}>Tentar de novo</button>
    </div>
  );
}
