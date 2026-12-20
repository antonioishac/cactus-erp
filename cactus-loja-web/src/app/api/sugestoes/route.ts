import { NextResponse } from "next/server";
import { moeda, vitrine } from "@/lib/api";

export async function GET(req: Request) {
  const q = (new URL(req.url).searchParams.get("q") ?? "").trim().slice(0, 60);
  const vazio = { produtos: [], categorias: [], marcas: [] };
  if (q.length < 2) return NextResponse.json(vazio);
  try {
    const s = await vitrine.sugestoes(q);
    return NextResponse.json({
      produtos: s.produtos.slice(0, 5).map((p) => ({
        id: p.id, nome: p.nome, marca: p.marca, categoria: p.categoriaNome, preco: p.preco !== null ? moeda(p.preco) : null, imagem: p.imagemId,
      })),
      categorias: s.categorias.slice(0, 3),
      marcas: s.marcas.map((m) => (typeof m === "string" ? m : (m.valor ?? m.nome ?? ""))).filter(Boolean).slice(0, 3),
    });
  } catch {
    return NextResponse.json(vazio);
  }
}
