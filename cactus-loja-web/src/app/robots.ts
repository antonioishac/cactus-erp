import type { MetadataRoute } from "next";
import { origem } from "@/lib/loja-do-host";

export default async function robots(): Promise<MetadataRoute.Robots> {
  return {
    rules: { userAgent: "*", allow: "/", disallow: ["/carrinho", "/checkout", "/pedido", "/meus-pedidos", "/entrar"] },
    sitemap: `${await origem()}/sitemap.xml`,
  };
}
