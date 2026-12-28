"use client";
import { useRouter } from "next/navigation";
import { useEffect } from "react";

/** Relê o acompanhamento do pedido de tempos em tempos, só com a aba visível. */
export function AtualizarPedido({ segundos = 15 }: { segundos?: number }) {
  const router = useRouter();
  useEffect(() => {
    const t = setInterval(() => { if (document.visibilityState === "visible") router.refresh(); }, segundos * 1000);
    return () => clearInterval(t);
  }, [router, segundos]);
  return null;
}
