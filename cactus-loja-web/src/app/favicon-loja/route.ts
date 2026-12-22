import { cacheDaImagem } from "@/lib/host-loja";
import { subdominio } from "@/lib/loja-do-host";
import { temaLoja } from "@/lib/tema-loja";

const API = process.env.LOJA_API_URL ?? "http://localhost:8092";

/** Favicon da loja (do /tema). Sem favicon configurado: 404 e o layout usa o ícone gerado. */
export async function GET() {
  const t = await temaLoja();
  if (!t.favicon) return new Response(null, { status: 404 });
  const sub = await subdominio();
  const alvo = t.favicon.startsWith("/") ? `${API}${t.favicon}` : t.favicon.startsWith(API + "/") ? t.favicon : `${API}/api/v1/vitrine/${sub}/marca/favicon`;
  const r = await fetch(alvo, { cache: "no-store" });
  if (!r.ok) return new Response(null, { status: 404 });
  return new Response(r.body, { headers: { "Content-Type": r.headers.get("Content-Type") ?? "image/png", ...cacheDaImagem(false, 3600), "X-Content-Type-Options": "nosniff" } });
}
