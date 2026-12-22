// Regras puras de "qual loja atende este host" (sem next/headers, para teste). O uso real está em loja-do-host.ts.
export const SUB = /^[a-z0-9][a-z0-9-]*$/;

export type ConfigHost = {
  padrao: string;
  base?: string;
  /** Domínios próprios fixos: host -> subdomínio. */
  fixos: Map<string, string>;
  confiarProxy: boolean;
};

/** Host sem porta, minúsculo e só com o formato esperado; senão null. */
export function normalizarHost(bruto: string | null | undefined): string | null {
  const host = (bruto ?? "").split(",")[0].trim().toLowerCase().split(":")[0];
  return /^[a-z0-9.-]+$/.test(host) && host ? host : null;
}

/** Host de uma loja conhecida sem consultar a API: subdomínio da base ou domínio fixo. */
export function hostConhecido(host: string, c: ConfigHost): boolean {
  return c.fixos.has(host) || (!!c.base && host.endsWith(`.${c.base}`));
}

/**
 * Host efetivo. x-forwarded-host só vale com LOJA_CONFIAR_PROXY=1 (atrás do Caddy) ou quando aponta para uma loja
 * conhecida (as Server Actions chegam com Host localhost e o domínio real em x-forwarded-host). Qualquer outro valor
 * vindo do cliente é ignorado: não dá para forçar consulta à API nem trocar de loja com um cabeçalho forjado.
 */
export function hostEfetivo(host: string | null, forwarded: string | null, c: ConfigHost): string | null {
  const h = normalizarHost(host);
  const f = normalizarHost(forwarded);
  if (f && (c.confiarProxy || hostConhecido(f, c))) return f;
  return h;
}

/** Loja pelo host quando dá para saber sem a API; "consultar" quando só a API sabe; null = host genérico (localhost/IP). */
export function resolverLocal(host: string, c: ConfigHost): { sub: string } | "consultar" | null {
  const fixo = c.fixos.get(host);
  if (fixo) return { sub: fixo };
  if (c.base && host.endsWith(`.${c.base}`)) {
    const rotulo = host.slice(0, -(c.base.length + 1));
    return { sub: SUB.test(rotulo) ? rotulo : c.padrao };
  }
  if (host === "localhost" || host === c.base || /^[\d.]+$/.test(host)) return null;
  return "consultar";
}

/** Cache com TTL e despejo do mais antigo (LRU simples, via ordem de inserção do Map). */
export class CacheLru<V> {
  private m = new Map<string, { v: V; ate: number }>();
  constructor(private max: number, private agora: () => number = Date.now) {}
  get(k: string): { v: V } | undefined {
    const e = this.m.get(k);
    if (!e) return undefined;
    if (e.ate <= this.agora()) {
      this.m.delete(k);
      return undefined;
    }
    this.m.delete(k);
    this.m.set(k, e);
    return { v: e.v };
  }
  set(k: string, v: V, ttlMs: number) {
    this.m.delete(k);
    this.m.set(k, { v, ate: this.agora() + ttlMs });
    while (this.m.size > this.max) this.m.delete(this.m.keys().next().value as string);
  }
  get size() {
    return this.m.size;
  }
}

/** Cabeçalhos de cache de uma resposta que depende da loja. Com ?l= a URL já identifica a loja (cache compartilhado ok);
 *  sem ele a loja vem do Host, então a resposta é privada e varia por Host/X-Forwarded-Host. */
export function cacheDaImagem(comL: boolean, segundos: number, imutavel = false): Record<string, string> {
  const ext = imutavel ? ", immutable" : "";
  return comL
    ? { "Cache-Control": `public, max-age=${segundos}${ext}` }
    : { "Cache-Control": `private, max-age=${segundos}${ext}`, Vary: "Host, X-Forwarded-Host" };
}
