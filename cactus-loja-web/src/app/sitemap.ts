import type { MetadataRoute } from "next";
import { vitrine } from "@/lib/api";
import { origemPublica } from "@/lib/tema-loja";

export const dynamic = "force-dynamic";

// Limite de um arquivo de sitemap é 50 mil URLs; acima disso será preciso dividir.
const POR_PAGINA = 500;
const MAXIMO_PAGINAS = 100;

export default async function sitemap(): Promise<MetadataRoute.Sitemap> {
  const base = await origemPublica();
  const urls: MetadataRoute.Sitemap = [{ url: `${base}/` }];
  for (let pagina = 0; pagina < MAXIMO_PAGINAS; pagina++) {
    const resultado = await vitrine.produtos({ pagina, tamanho: POR_PAGINA });
    urls.push(...resultado.conteudo.map((p) => ({ url: `${base}/produtos/${p.id}` })));
    if (resultado.ultimaPagina) break;
  }
  return urls;
}
