"use client";

export default function Erro({ reset }: { error: Error; reset: () => void }) {
  return (
    <div className="vazio">
      <p>Não foi possível carregar a loja agora.</p>
      <button type="button" onClick={reset}>
        Tentar de novo
      </button>
    </div>
  );
}
