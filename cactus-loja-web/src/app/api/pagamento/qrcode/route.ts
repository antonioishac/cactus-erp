import { COOKIE_PEDIDO, lerCookie } from "@/lib/carrinho";

const API = process.env.LOJA_API_URL ?? "http://localhost:8092";

/** PNG do QR do PIX do pedido atual (o token fica no servidor; o navegador só vê esta rota). */
export async function GET() {
  const t = await lerCookie(COOKIE_PEDIDO);
  if (!t) return new Response(null, { status: 404 });
  const r = await fetch(`${API}/api/v1/carrinhos/${encodeURIComponent(t)}/pagamento/qrcode.png`, { cache: "no-store" });
  if (!r.ok) return new Response(null, { status: r.status === 404 ? 404 : 502 });
  return new Response(r.body, { headers: { "Content-Type": "image/png", "Cache-Control": "no-store", "X-Content-Type-Options": "nosniff" } });
}
