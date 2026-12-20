import type { MetadataRoute } from "next";
import { vitrine } from "@/lib/api";
import { tema } from "@/lib/tema";
import { temaLoja } from "@/lib/tema-loja";

export const dynamic = "force-dynamic";

/** PWA básico: instalável no celular, com o nome e a cor da loja. */
export default async function manifest(): Promise<MetadataRoute.Manifest> {
  let nome = "Loja";
  let cor = "#0f766e";
  let fundo = "#ffffff";
  let semFavicon = true;
  try {
    const [loja, t] = await Promise.all([vitrine.loja(), temaLoja()]);
    nome = loja.nome;
    const base = t.cores.primaria ?? loja.corPrimaria;
    semFavicon = !t.favicon;
    fundo = t.cores.fundo ?? "#ffffff";
    if (base && tema(base)) cor = base;
  } catch {
    // API fora do ar: manifest genérico
  }
  return {
    name: nome,
    short_name: nome.length > 12 ? nome.slice(0, 12) : nome,
    description: `Compre online na ${nome}.`,
    id: "/",
    start_url: "/",
    scope: "/",
    display: "standalone",
    orientation: "portrait",
    lang: "pt-BR",
    background_color: fundo,
    theme_color: cor,
    // com favicon próprio da loja ele é o ícone "any"; o ícone gerado (inicial sobre a cor) segue para as demais finalidades
    icons: [
      ...(semFavicon ? [] : [{ src: "/favicon-loja", sizes: "any", purpose: "any" as const }]),
      { src: "/icones/192", sizes: "192x192", type: "image/png", purpose: "any" },
      { src: "/icones/512", sizes: "512x512", type: "image/png", purpose: "any" },
      { src: "/icones/maskable-512", sizes: "512x512", type: "image/png", purpose: "maskable" },
    ],
  };
}
