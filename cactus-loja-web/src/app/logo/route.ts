import { cacheDaImagem } from "@/lib/host-loja";
import { subdominio } from "@/lib/loja-do-host";

const API = process.env.LOJA_API_URL ?? "http://localhost:8092";

/** Logo da loja. `?m=escuro` serve a variante para o modo escuro (do /tema, ou /marca/logo-escuro da API). */
export async function GET(req: Request) {
  const escuro = new URL(req.url).searchParams.get("m") === "escuro";
  const sub = await subdominio(new URL(req.url).searchParams.get("l"));
  let alvo = `${API}/api/v1/vitrine/${sub}/logo`;
  // direto da rota de marca da loja (não do /tema: o otimizador de imagens não envia o Host, o tema seria o da loja padrão)
  if (escuro) alvo = `${API}/api/v1/vitrine/${sub}/marca/logo-escuro`;
  const resposta = await fetch(alvo, { cache: "no-store" });
  if (!resposta.ok) return new Response(null, { status: resposta.status === 404 ? 404 : 502 });
  return new Response(resposta.body, {
    headers: {
      "Content-Type": resposta.headers.get("Content-Type") ?? "application/octet-stream",
      ...cacheDaImagem(new URL(req.url).searchParams.has("l"), 86400),
      "X-Content-Type-Options": "nosniff",
    },
  });
}
