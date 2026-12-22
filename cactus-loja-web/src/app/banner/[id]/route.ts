import { cacheDaImagem } from "@/lib/host-loja";
import { subdominio } from "@/lib/loja-do-host";

const API = process.env.LOJA_API_URL ?? "http://localhost:8092";

/** Repassa a imagem de um banner da API: o navegador só conversa com o site. */
export async function GET(requisicao: Request, { params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  if (!/^\d+$/.test(id)) return new Response(null, { status: 404 });
  const resposta = await fetch(`${API}/api/v1/vitrine/${await subdominio(new URL(requisicao.url).searchParams.get("l"))}/banners/${id}/imagem`, { cache: "no-store" });
  if (!resposta.ok) return new Response(null, { status: resposta.status === 404 ? 404 : 502 });
  return new Response(resposta.body, {
    headers: {
      "Content-Type": resposta.headers.get("Content-Type") ?? "application/octet-stream",
      // a URL carrega a versão (?v=), então pode ser cacheada por muito tempo
      ...cacheDaImagem(new URL(requisicao.url).searchParams.has("l"), 604800, true),
      "X-Content-Type-Options": "nosniff",
    },
  });
}
