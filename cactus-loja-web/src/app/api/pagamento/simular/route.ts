import { NextResponse } from "next/server";
import { COOKIE_PEDIDO, ErroApi, chamar, lerCookie } from "@/lib/carrinho";

/** "Já paguei" de demonstração: só com LOJA_PAGAMENTO_DEMO=1 e provedor simulado na API. */
export async function POST() {
  if (process.env.LOJA_PAGAMENTO_DEMO !== "1") return NextResponse.json({ erro: "Indisponível." }, { status: 404 });
  const t = await lerCookie(COOKIE_PEDIDO);
  if (!t) return NextResponse.json({ erro: "Nenhum pedido neste navegador." }, { status: 404 });
  try {
    await chamar("POST", `/carrinhos/${encodeURIComponent(t)}/pagamento/simular-confirmacao`);
    return NextResponse.json({ ok: true });
  } catch (e) {
    return NextResponse.json({ erro: e instanceof ErroApi ? e.message : "Indisponível." }, { status: 422 });
  }
}
