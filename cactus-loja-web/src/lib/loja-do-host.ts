// Qual loja atende esta requisição. Com LOJA_DOMINIO_BASE, "azul.lojas.com.br" é a loja "azul"; sem ele, a
// instalação é de uma loja só (LOJA_SUBDOMINIO).
import { headers } from "next/headers";

const PADRAO = process.env.LOJA_SUBDOMINIO ?? "demo";
const BASE = process.env.LOJA_DOMINIO_BASE?.toLowerCase();

export async function subdominio(): Promise<string> {
  if (!BASE) return PADRAO;
  const host = ((await headers()).get("host") ?? "").toLowerCase().split(":")[0];
  if (!host.endsWith(`.${BASE}`)) return PADRAO;
  const rotulo = host.slice(0, -(BASE.length + 1));
  // O Host vem do cliente e vira parte da URL da API: só passa o formato de um subdomínio.
  return /^[a-z0-9][a-z0-9-]*$/.test(rotulo) ? rotulo : PADRAO;
}

/** Endereço público do site nesta requisição, para URLs absolutas (SEO). */
export async function origem(): Promise<string> {
  const h = await headers();
  const host = h.get("host") ?? "localhost:3000";
  const protocolo = h.get("x-forwarded-proto") === "https" ? "https" : "http";
  return /^[a-z0-9.:\[\]-]+$/i.test(host) ? `${protocolo}://${host}` : "http://localhost:3000";
}
