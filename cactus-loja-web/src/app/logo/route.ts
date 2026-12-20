import { subdominio } from "@/lib/loja-do-host";
import { temaLoja } from "@/lib/tema-loja";

const API = process.env.LOJA_API_URL ?? "http://localhost:8092";

/** Logo da loja. `?m=escuro` serve a variante para o modo escuro (do /tema, ou /marca/logo-escuro da API). */
export async function GET(req: Request) {
  const escuro = new URL(req.url).searchParams.get("m") === "escuro";
  const sub = await subdominio();
  let alvo = `${API}/api/v1/vitrine/${sub}/logo`;
  if (escuro) {
    const t = await temaLoja();
    if (!t.logoEscuro) return new Response(null, { status: 404 });
    // URL absoluta só se for da própria API (sem SSRF por configuração); caminho relativo vale; senão, rota padrão de marca
    if (t.logoEscuro.startsWith("/")) alvo = `${API}${t.logoEscuro}`;
    else if (t.logoEscuro.startsWith(API + "/")) alvo = t.logoEscuro;
    else alvo = `${API}/api/v1/vitrine/${sub}/marca/logo-escuro`;
  }
  const resposta = await fetch(alvo, { cache: "no-store" });
  if (!resposta.ok) return new Response(null, { status: resposta.status === 404 ? 404 : 502 });
  return new Response(resposta.body, {
    headers: {
      "Content-Type": resposta.headers.get("Content-Type") ?? "application/octet-stream",
      "Cache-Control": "public, max-age=86400",
      "X-Content-Type-Options": "nosniff",
    },
  });
}
