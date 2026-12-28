import type { MetadataRoute } from "next";
import { origemPublica } from "@/lib/tema-loja";

export default async function robots(): Promise<MetadataRoute.Robots> {
  return {
    rules: { userAgent: "*", allow: "/", disallow: ["/carrinho", "/checkout", "/pedido", "/meus-pedidos", "/entrar", "/descadastrar"] },
    sitemap: `${await origemPublica()}/sitemap.xml`,
  };
}
