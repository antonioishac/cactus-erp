import { COOKIE_CONTA, ErroApi, chamar, lerCookie } from "@/lib/carrinho";
import { subdominio } from "@/lib/loja-do-host";

/** Baixa tudo o que a loja guarda do comprador (LGPD). Só com a sessão do próprio comprador. */
export async function GET(requisicao: Request) {
  const sessao = await lerCookie(COOKIE_CONTA);
  if (!sessao) return Response.redirect(new URL("/entrar", requisicao.url), 303);
  try {
    const dados = await chamar("GET", `/vitrine/${await subdominio()}/meus-dados`, undefined, { "X-Sessao-Cliente": sessao });
    return new Response(JSON.stringify(dados, null, 2), {
      headers: {
        "Content-Type": "application/json; charset=utf-8",
        "Content-Disposition": 'attachment; filename="meus-dados.json"',
        "Cache-Control": "no-store",
      },
    });
  } catch (e) {
    if (e instanceof ErroApi && e.status === 422) return Response.redirect(new URL("/entrar", requisicao.url), 303);
    throw e;
  }
}
