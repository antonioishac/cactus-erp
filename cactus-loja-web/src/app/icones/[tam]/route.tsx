import { cacheDaImagem } from "@/lib/host-loja";
import { ImageResponse } from "next/og";
import { vitrine } from "@/lib/api";

/** Ícone do PWA: inicial da loja sobre a cor da marca. `maskable-512` deixa margem de segurança para o recorte do Android. */
export async function GET(_req: Request, { params }: { params: Promise<{ tam: string }> }) {
  const { tam } = await params;
  const mascara = tam.startsWith("maskable-");
  const lado = Number(tam.replace("maskable-", ""));
  if (![180, 192, 512].includes(lado)) return new Response(null, { status: 404 });

  let inicial = "L";
  let cor = "#0f766e";
  try {
    const loja = await vitrine.loja();
    inicial = (loja.nome.trim()[0] ?? "L").toUpperCase();
    if (loja.corPrimaria && /^#[0-9a-f]{6}$/i.test(loja.corPrimaria)) cor = loja.corPrimaria;
  } catch {
    // genérico
  }
  const fonte = Math.round(lado * (mascara ? 0.4 : 0.58));
  return new ImageResponse(
    (
      <div style={{ width: "100%", height: "100%", display: "flex", alignItems: "center", justifyContent: "center", background: cor, color: "#fff", fontSize: fonte, fontWeight: 800 }}>
        {inicial}
      </div>
    ),
    { width: lado, height: lado, headers: cacheDaImagem(false, 3600) },
  );
}
