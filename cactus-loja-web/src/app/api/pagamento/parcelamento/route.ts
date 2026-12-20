import { NextResponse } from "next/server";
import { COOKIE_PEDIDO, ErroApi, chamar, lerCookie } from "@/lib/carrinho";
import type { Parcelamento } from "@/lib/pagamento";

export async function GET() {
  const t = await lerCookie(COOKIE_PEDIDO);
  if (!t) return NextResponse.json({ erro: "Nenhum pedido neste navegador." }, { status: 404 });
  try {
    return NextResponse.json(await chamar<Parcelamento>("GET", `/carrinhos/${encodeURIComponent(t)}/pagamento/parcelamento`), {
      headers: { "Cache-Control": "no-store" },
    });
  } catch (e) {
    return NextResponse.json({ erro: e instanceof ErroApi ? e.message : "Indisponível." }, { status: 422 });
  }
}
