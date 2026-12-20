"use client";
import Link from "next/link";
import { IcCoracao } from "@/components/Icones";
import { useLista } from "@/lib/favoritos";

export function FavoritosLink() {
  const n = useLista("favoritos").length;
  return (
    <Link href="/favoritos" className="icone-btn so-desk" aria-label={`Favoritos${n ? `, ${n}` : ""}`}>
      <IcCoracao />
      {n > 0 && <span className="contador" aria-hidden="true">{n}</span>}
    </Link>
  );
}
