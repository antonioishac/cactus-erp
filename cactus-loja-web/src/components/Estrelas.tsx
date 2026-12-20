import { nota1 } from "@/lib/produto-util";

/** Estrelas preenchidas proporcionalmente à nota; texto acessível com a nota por extenso. */
export function Estrelas({ nota, total, mostrarNota = false, semTotal = false }: { nota: number | null; total?: number; mostrarNota?: boolean; semTotal?: boolean }) {
  if (nota === null || !total) {
    return <span className="estrelas"><span className="suave" style={{ fontSize: ".82rem" }}>Sem avaliações</span></span>;
  }
  return (
    <span className="estrelas" role="img" aria-label={`Nota ${nota1(nota)} de 5, ${total} avaliações`}>
      <span className="linha-e" aria-hidden="true">
        ★★★★★
        <span style={{ width: `${(nota / 5) * 100}%` }}>★★★★★</span>
      </span>
      {mostrarNota && <strong style={{ color: "var(--texto)" }}>{nota1(nota)}</strong>}
      {!semTotal && <span aria-hidden="true">({total})</span>}
    </span>
  );
}
