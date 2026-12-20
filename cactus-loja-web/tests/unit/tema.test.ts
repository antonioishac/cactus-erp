import { describe, expect, it } from "vitest";
import { tema } from "@/lib/tema";

describe("tema da loja", () => {
  it("ignora cor inválida ou ausente", () => {
    expect(tema(null)).toBeUndefined();
    expect(tema("azul")).toBeUndefined();
    expect(tema("#12345")).toBeUndefined();
  });
  it("cor clara ganha texto escuro; cor escura mantém texto branco", () => {
    const clara = tema("#ffeb3b") as Record<string, string>;
    const escura = tema("#0f172a") as Record<string, string>;
    expect(JSON.stringify(clara)).toMatch(/#0b1514/i);
    expect(JSON.stringify(escura)).toMatch(/#ffffff/i);
  });
});
