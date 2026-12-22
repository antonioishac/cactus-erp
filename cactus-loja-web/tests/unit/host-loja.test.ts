import { describe, expect, it } from "vitest";
import { CacheLru, cacheDaImagem, hostEfetivo, normalizarHost, resolverLocal, type ConfigHost } from "@/lib/host-loja";

const cfg = (o: Partial<ConfigHost> = {}): ConfigHost => ({ padrao: "demo", base: "lojas.com.br", fixos: new Map([["www.azul.com.br", "azul"]]), confiarProxy: false, ...o });

describe("hostEfetivo", () => {
  it("ignora x-forwarded-host forjado por padrão", () => {
    expect(hostEfetivo("azul.lojas.com.br", "evil.com", cfg())).toBe("azul.lojas.com.br");
  });
  it("aceita x-forwarded-host de loja conhecida (Server Actions chegam com Host localhost)", () => {
    expect(hostEfetivo("localhost:3000", "verde.lojas.com.br", cfg())).toBe("verde.lojas.com.br");
    expect(hostEfetivo("localhost:3000", "www.azul.com.br:443", cfg())).toBe("www.azul.com.br");
  });
  it("com LOJA_CONFIAR_PROXY aceita qualquer x-forwarded-host válido", () => {
    expect(hostEfetivo("localhost", "outro.com", cfg({ confiarProxy: true }))).toBe("outro.com");
  });
  it("rejeita formato inválido", () => {
    expect(normalizarHost("a b/c")).toBeNull();
    expect(hostEfetivo("x_y", null, cfg())).toBeNull();
  });
});

describe("resolverLocal", () => {
  it("subdomínio da base, fixo, localhost e desconhecido", () => {
    expect(resolverLocal("azul.lojas.com.br", cfg())).toEqual({ sub: "azul" });
    expect(resolverLocal("www.azul.com.br", cfg())).toEqual({ sub: "azul" });
    expect(resolverLocal("localhost", cfg())).toBeNull();
    expect(resolverLocal("lojas.com.br", cfg())).toBeNull();
    expect(resolverLocal("127.0.0.1", cfg())).toBeNull();
    expect(resolverLocal("x.com", cfg())).toBe("consultar");
    expect(resolverLocal("_x.lojas.com.br", cfg())).toEqual({ sub: "demo" });
  });
});

describe("CacheLru", () => {
  it("expira por TTL e despeja o menos recente", () => {
    let t = 0;
    const c = new CacheLru<number>(2, () => t);
    c.set("a", 1, 100);
    c.set("b", 2, 100);
    c.get("a");
    c.set("c", 3, 100);
    expect(c.get("b")).toBeUndefined();
    expect(c.get("a")?.v).toBe(1);
    expect(c.size).toBe(2);
    t = 101;
    expect(c.get("a")).toBeUndefined();
  });
  it("guarda negativo (null)", () => {
    const c = new CacheLru<string | null>(2);
    c.set("x", null, 1000);
    expect(c.get("x")).toEqual({ v: null });
  });
});

describe("cacheDaImagem", () => {
  it("com ?l= é public; sem é private com Vary", () => {
    expect(cacheDaImagem(true, 60)["Cache-Control"]).toBe("public, max-age=60");
    const h = cacheDaImagem(false, 60, true);
    expect(h["Cache-Control"]).toBe("private, max-age=60, immutable");
    expect(h.Vary).toContain("Host");
  });
});
