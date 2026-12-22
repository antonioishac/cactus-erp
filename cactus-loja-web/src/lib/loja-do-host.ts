// Qual loja atende esta requisição. Com LOJA_DOMINIO_BASE, "azul.lojas.com.br" é a loja "azul"; sem ele, a
// instalação é de uma loja só (LOJA_SUBDOMINIO).
import { headers } from "next/headers";
import { CacheLru, SUB, hostEfetivo, resolverLocal, type ConfigHost } from "./host-loja";

const PADRAO = process.env.LOJA_SUBDOMINIO ?? "demo";
const BASE = process.env.LOJA_DOMINIO_BASE?.toLowerCase();
const API = process.env.LOJA_API_URL ?? "http://localhost:8092";

// Domínios próprios fixos por ambiente: LOJA_DOMINIOS="www.azul.com.br=azul,loja.verde.com=verde"
const FIXOS = new Map(
  (process.env.LOJA_DOMINIOS ?? "").split(",").flatMap((p) => {
    const [h, sub] = p.split("=").map((x) => x?.trim().toLowerCase());
    return h && sub && SUB.test(sub) ? [[h, sub] as const] : [];
  }),
);
// Consulta de domínio próprio à API: positivo 60 s, negativo 15 s; no máximo 500 hosts, despejando o menos recente.
const consultados = new CacheLru<string | null>(500);

const CONFIG: ConfigHost = { padrao: PADRAO, base: BASE, fixos: FIXOS, confiarProxy: process.env.LOJA_CONFIAR_PROXY === "1" };

async function porDominioProprio(host: string): Promise<string | null> {
  const c = consultados.get(host);
  if (c) return c.v;
  let sub: string | null = null;
  let ok = false;
  try {
    const r = await fetch(`${API}/api/v1/vitrine/dominio/${encodeURIComponent(host)}`, { signal: AbortSignal.timeout(3000), cache: "no-store" });
    ok = r.ok || r.status === 404;
    if (r.ok) {
      const j = (await r.json()) as { subdominio?: string };
      sub = j.subdominio && SUB.test(j.subdominio) ? j.subdominio : null;
    }
  } catch {
    // API fora do ar: cai no padrão
  }
  consultados.set(host, sub, sub ? 60_000 : ok ? 15_000 : 5_000);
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
  const h = await headers();
  const host = hostEfetivo(h.get("host"), h.get("x-forwarded-host"), CONFIG);
  if (!host) return null;
  const r = resolverLocal(host, CONFIG);
  if (r === "consultar") return porDominioProprio(host);
  return r?.sub ?? null;
}

/** Endereço público do site nesta requisição, para URLs absolutas (SEO). */
export async function origem(): Promise<string> {
  const h = await headers();
  const host = h.get("host") ?? "localhost:3000";
  const protocolo = h.get("x-forwarded-proto") === "https" ? "https" : "http";
  return /^[a-z0-9.:\[\]-]+$/i.test(host) ? `${protocolo}://${host}` : "http://localhost:3000";
}
