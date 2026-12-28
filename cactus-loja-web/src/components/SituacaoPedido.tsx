"use client";
import { useEffect, useState } from "react";
import { EVENTO_PAGAMENTO, rotuloSituacao, situacaoExibida } from "@/lib/situacao";

/** Situação do pedido no cabeçalho; atualiza na hora quando o pagamento é aprovado, sem esperar o refresh do servidor. */
export function SituacaoPedido({ situacao, pagamento, etapa, retirada, naEntrega }: { naEntrega?: boolean; situacao: string; pagamento?: string | null; etapa?: string | null; retirada?: boolean }) {
  const [pg, setPg] = useState<string | null>(pagamento ?? null);
  useEffect(() => setPg(pagamento ?? null), [pagamento, situacao]);
  useEffect(() => {
    const ouvir = (e: Event) => setPg((e as CustomEvent<string>).detail);
    window.addEventListener(EVENTO_PAGAMENTO, ouvir);
    return () => window.removeEventListener(EVENTO_PAGAMENTO, ouvir);
  }, []);
  const atual = situacaoExibida(situacao, pg);
  return <strong style={{ color: "var(--texto)" }}>{naEntrega && atual === "PAGO" && !etapa ? "Confirmado" : rotuloSituacao(atual, etapa, retirada)}</strong>;
}
