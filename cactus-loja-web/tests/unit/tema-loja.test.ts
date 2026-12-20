import { describe, expect, it } from "vitest";
import { cssDoTema } from "@/lib/tema";
import { normalizarTema } from "@/lib/tema-loja";

describe("tema da loja (white label)", () => {
  it("normaliza o contrato do backend (enums, CSV de seções, menus por posição)", () => {
    const t = normalizarTema({
      corPrimaria: "#9f1239", fonte: "playfair display", raioBorda: 99, estiloBotao: "PILULA", estiloCard: "BORDA", modoTema: "AUTOMATICO",
      colunasGrade: 5, homeSecoes: "PROMOCOES, BANNERS,XPTO", googleAnalyticsId: "g-abc123", metaPixelId: "123456789",
      menus: [{ posicao: "RODAPE", rotulo: "FAQ", url: "/p/faq" }, { posicao: "CABECALHO", rotulo: "Mau", url: "javascript:alert(1)" }],
    });
    expect(t.fonte).toBe("Playfair Display");
    expect(t.raio).toBe(32);
    expect(t.estiloBotao).toBe("pilula");
    expect(t.modo).toBe("auto");
    expect(t.colunas).toBe(5);
    expect(t.secoes.map((s) => s.id)).toEqual(["promocoes", "banners"]);
    expect(t.analyticsId).toBe("G-ABC123");
    expect(t.menuRodape).toEqual([{ rotulo: "FAQ", url: "/p/faq" }]);
    expect(t.menuCabecalho).toEqual([]); // url javascript: descartada
  });

  it("descarta ids de rastreio e fonte fora do formato", () => {
    const t = normalizarTema({ googleAnalyticsId: "'; alert(1)//", metaPixelId: "abc", fonte: "Comic Sans" });
    expect(t.analyticsId).toBeNull();
    expect(t.pixelId).toBeNull();
    expect(t.fonte).toBe("Inter");
  });

  it("gera variáveis CSS com texto legível sobre as cores e ignora fundo/texto sem contraste AA", () => {
    const css = cssDoTema(normalizarTema({ corPrimaria: "#F59E0B", corDestaque: "#F59E0B", corFundo: "#ffffff", corTexto: "#eeeeee" }));
    expect(css).toContain("--texto-marca:#0b1514");
    expect(css).toContain("--texto-destaque:#0b1514");
    expect(css).not.toContain("--fundo:");
  });
});
