import { subdominio } from "@/lib/loja-do-host";

const API = process.env.LOJA_API_URL ?? "http://localhost:8092";

export async function GET() {
  const resposta = await fetch(`${API}/api/v1/vitrine/${await subdominio()}/logo`, { cache: "no-store" });
  if (!resposta.ok) return new Response(null, { status: resposta.status === 404 ? 404 : 502 });
  return new Response(resposta.body, {
    headers: {
      "Content-Type": resposta.headers.get("Content-Type") ?? "application/octet-stream",
      // a URL leva ?v=<versão>, então pode ficar em cache
      "Cache-Control": "public, max-age=86400",
      "X-Content-Type-Options": "nosniff",
    },
  });
}
