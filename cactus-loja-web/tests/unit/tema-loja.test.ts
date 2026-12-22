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

  it("entende o contrato real do GET /tema (estilo aninhado, homeSecoes {secao, ativa}, logo escuro, domínio próprio)", () => {
    const t = normalizarTema({
      logoClaro: "/api/v1/vitrine/x/logo?v=1", logoEscuroUrl: "/api/v1/vitrine/x/marca/logo-escuro?v=2", faviconUrl: "/api/v1/vitrine/x/marca/favicon?v=3",
      dominioProprio: "www.x.com.br", cores: { primaria: "#7f1d3a", fundoEscuro: "#1a0e12" },
      estilo: { fonte: "Playfair Display", raioBorda: 0, estiloBotao: "QUADRADO", estiloCard: "PLANO", densidade: "ESPACOSA", modoTema: "AUTOMATICO", colunasGrade: 3 },
      homeSecoes: [{ secao: "BANNERS", ativa: true }, { secao: "DESTAQUES", ativa: true }, { secao: "MARCAS", ativa: false }, { secao: "NEWSLETTER", ativa: false }],
      menuCabecalho: [{ rotulo: "Sobre", link: "/p/sobre" }],
    });
    expect(t.fonte).toBe("Playfair Display");
    expect(t.estiloBotao).toBe("quadrado");
    expect(t.raio).toBe(0);
    expect(t.colunas).toBe(3);
    expect(t.secoes).toEqual([{ id: "banners", ativa: true }, { id: "destaques", ativa: true }, { id: "marcas", ativa: false }]);
    expect(t.logoEscuro).toContain("logo-escuro");
    expect(t.dominio).toBe("www.x.com.br");
    expect(t.menuCabecalho).toEqual([{ rotulo: "Sobre", url: "/p/sobre" }]);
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
