// Qual loja atende esta requisição. Com LOJA_DOMINIO_BASE, "azul.lojas.com.br" é a loja "azul"; sem ele, a
// instalação é de uma loja só (LOJA_SUBDOMINIO).
import { headers } from "next/headers";

const PADRAO = process.env.LOJA_SUBDOMINIO ?? "demo";
const BASE = process.env.LOJA_DOMINIO_BASE?.toLowerCase();
const API = process.env.LOJA_API_URL ?? "http://localhost:8092";
const SUB = /^[a-z0-9][a-z0-9-]*$/;

// Domínios próprios fixos por ambiente: LOJA_DOMINIOS="www.azul.com.br=azul,loja.verde.com=verde"
const FIXOS = new Map(
  (process.env.LOJA_DOMINIOS ?? "").split(",").flatMap((p) => {
    const [h, sub] = p.split("=").map((x) => x?.trim().toLowerCase());
    return h && sub && SUB.test(sub) ? [[h, sub] as const] : [];
  }),
);
// Resultado da consulta de domínio próprio à API (positivo ou negativo), guardado por 60 s para não consultar a cada requisição.
const consultados = new Map<string, { sub: string | null; ate: number }>();

async function porDominioProprio(host: string): Promise<string | null> {
  const fixo = FIXOS.get(host);
  if (fixo) return fixo;
  const c = consultados.get(host);
  if (c && c.ate > Date.now()) return c.sub;
  let sub: string | null = null;
  try {
    const r = await fetch(`${API}/api/v1/vitrine/dominio/${encodeURIComponent(host)}`, { signal: AbortSignal.timeout(3000), cache: "no-store" });
    if (r.ok) {
      const j = (await r.json()) as { subdominio?: string };
      sub = j.subdominio && SUB.test(j.subdominio) ? j.subdominio : null;
    }
  } catch {
    // API fora do ar: cai no padrão
  }
  if (consultados.size > 500) consultados.clear();
  consultados.set(host, { sub, ate: Date.now() + 60_000 });
  return sub;
}

/** Loja desta requisição: domínio próprio > subdomínio da base (LOJA_DOMINIO_BASE) > `dica` > LOJA_SUBDOMINIO.
 *  `dica` (?l=) existe porque o otimizador de imagens do Next busca /imagens/N internamente SEM o cabeçalho Host: sem ela,
 *  toda loja além da padrão receberia 404 nas fotos. Só vale quando o host não identifica a loja (nunca sobrepõe o host). */
export async function subdominio(dica?: string | null): Promise<string> {
  const porHost = await subdominioDoHost();
  if (porHost) return porHost;
  return dica && SUB.test(dica) ? dica : PADRAO;
}

async function subdominioDoHost(): Promise<string | null> {
  // O Host vem do cliente e vira parte da URL da API: só passa o formato esperado.
  // x-forwarded-host primeiro: em Server Actions o Host chega como localhost (sem ele a loja cairia na padrão).
  const h = await headers();
  const host = (h.get("x-forwarded-host") ?? h.get("host") ?? "").split(",")[0].trim().toLowerCase().split(":")[0];
  if (!/^[a-z0-9.-]+$/.test(host)) return null;
  if (BASE && host.endsWith(`.${BASE}`)) {
    const rotulo = host.slice(0, -(BASE.length + 1));
    return SUB.test(rotulo) ? rotulo : PADRAO;
  }
  if (host === "localhost" || host === BASE || /^[\d.]+$/.test(host)) return null;
  return porDominioProprio(host);
}

/** Endereço público do site nesta requisição, para URLs absolutas (SEO). */
export async function origem(): Promise<string> {
  const h = await headers();
  const host = h.get("host") ?? "localhost:3000";
  const protocolo = h.get("x-forwarded-proto") === "https" ? "https" : "http";
  return /^[a-z0-9.:\[\]-]+$/i.test(host) ? `${protocolo}://${host}` : "http://localhost:3000";
}
