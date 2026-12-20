import { NextResponse } from "next/server";
import { vitrine } from "@/lib/api";

/** Produtos por id (favoritos e vistos recentemente, que moram no navegador). Máx. 24. */
export async function GET(req: Request) {
  const ids = (new URL(req.url).searchParams.get("ids") ?? "")
    .split(",")
    .map(Number)
    .filter((n) => Number.isInteger(n) && n > 0)
    .slice(0, 24);
  const achados = await Promise.all(ids.map((id) => vitrine.produto(id).catch(() => null)));
  return NextResponse.json(achados.filter((p) => p !== null));
}
