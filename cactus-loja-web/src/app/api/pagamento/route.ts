import { NextResponse } from "next/server";
import { COOKIE_PEDIDO, ErroApi, chamar, lerCookie } from "@/lib/carrinho";
import type { PagamentoResposta } from "@/lib/pagamento";

const semCache = { headers: { "Cache-Control": "no-store" } };

/** Pagamento mais recente do pedido (a tela do PIX consulta a cada poucos segundos). */
export async function GET() {
  const t = await lerCookie(COOKIE_PEDIDO);
  if (!t) return NextResponse.json({ erro: "Nenhum pedido neste navegador." }, { status: 404 });
  try {
    return NextResponse.json(await chamar<PagamentoResposta>("GET", `/carrinhos/${encodeURIComponent(t)}/pagamento`), semCache);
  } catch (e) {
    if (e instanceof ErroApi) return NextResponse.json({ erro: e.message }, { status: e.status === 404 ? 404 : 422 });
    return NextResponse.json({ erro: "Não foi possível consultar o pagamento agora." }, { status: 502 });
  }
}

interface Corpo {
  forma?: string;
  chave?: string;
  parcelas?: number;
  cartao?: { numero: string; titular: string; validadeMes: number; validadeAno: number; cvv: string };
}

/**
 * Inicia o pagamento. Cartão: tokeniza na API (número e CVV só passam por aqui em trânsito, nunca são gravados nem
 * registrados) e usa só o token na cobrança. A chave de idempotência vem do navegador (uma por tentativa).
 */
export async function POST(req: Request) {
  const t = await lerCookie(COOKIE_PEDIDO);
  if (!t) return NextResponse.json({ erro: "Nenhum pedido neste navegador." }, { status: 404 });
  let corpo: Corpo;
  try {
    corpo = await req.json();
  } catch {
    return NextResponse.json({ erro: "Requisição inválida." }, { status: 400 });
  }
  const chave = /^[\w-]{8,80}$/.test(corpo.chave ?? "") ? corpo.chave! : crypto.randomUUID();
  try {
    const envio: Record<string, unknown> = {};
    if (corpo.forma) envio.formaPagamento = corpo.forma;
    if (corpo.cartao) {
      const tk = await chamar<{ token: string }>("POST", "/pagamentos/cartao/tokens", corpo.cartao);
      envio.cartaoToken = tk.token;
      envio.parcelas = Math.max(1, Math.trunc(Number(corpo.parcelas) || 1));
    }
    const r = await chamar<PagamentoResposta>(
      "POST",
      `/carrinhos/${encodeURIComponent(t)}/pagamento`,
      Object.keys(envio).length ? envio : undefined,
      { "Idempotency-Key": chave },
    );
    return NextResponse.json(r, semCache);
  } catch (e) {
    if (e instanceof ErroApi) return NextResponse.json({ erro: e.message }, { status: 422 });
    return NextResponse.json({ erro: "Não foi possível processar o pagamento agora. Tente novamente." }, { status: 502 });
  }
}
