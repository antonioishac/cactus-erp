import { describe, expect, it } from "vitest";
// @ts-expect-error módulo .mjs sem tipos
import config from "../../next.config.mjs";

describe("cabeçalhos de segurança", () => {
  it("aplica CSP e proteções a todas as rotas", async () => {
    const regras = await config.headers();
    expect(regras[0].source).toBe("/:path*");
    const h = Object.fromEntries(regras[0].headers.map((x: { key: string; value: string }) => [x.key, x.value]));
    expect(h["X-Frame-Options"]).toBe("DENY");
    expect(h["X-Content-Type-Options"]).toBe("nosniff");
    expect(h["Referrer-Policy"]).toBe("strict-origin-when-cross-origin");
    expect(h["Permissions-Policy"]).toContain("camera=()");
    expect(h["Content-Security-Policy"]).toContain("frame-ancestors 'none'");
    expect(h["Content-Security-Policy"]).toContain("https://www.googletagmanager.com");
    expect(h["Content-Security-Policy"]).toContain("object-src 'none'");
  });
});
