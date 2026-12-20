import type { CSSProperties } from "react";

type RGB = [number, number, number];

const paraRgb = (cor: string): RGB => [1, 3, 5].map((i) => parseInt(cor.slice(i, i + 2), 16)) as RGB;
const paraHex = ([r, g, b]: RGB) => "#" + [r, g, b].map((c) => Math.round(c).toString(16).padStart(2, "0")).join("");
const luminancia = ([r, g, b]: RGB) => {
  const [lr, lg, lb] = [r, g, b].map((v) => {
    const c = v / 255;
    return c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4;
  });
  return 0.2126 * lr + 0.7152 * lg + 0.0722 * lb;
};
const contraste = (a: number, b: number) => (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
const escurecer = (rgb: RGB, f: number): RGB => [rgb[0] * f, rgb[1] * f, rgb[2] * f];

/** Escurece a cor até o texto branco ter o contraste mínimo pedido. */
function ateContraste(rgb: RGB, minimo: number): RGB {
  let atual = rgb;
  for (let f = 1; f > 0.15; f -= 0.03) {
    atual = escurecer(rgb, f);
    if (contraste(1, luminancia(atual)) >= minimo) break;
  }
  return atual;
}

/**
 * Variáveis de cor da loja (corPrimaria). Garante contraste AA no botão: marca clara ganha texto escuro; marca média é
 * escurecida até o texto branco ficar legível. `--marca-escura` serve a fundos grandes (hero) com texto branco.
 */
export function tema(cor: string | null): CSSProperties | undefined {
  if (!cor || !/^#[0-9a-f]{6}$/i.test(cor)) return undefined;
  const rgb = paraRgb(cor);
  const lum = luminancia(rgb);
  let marca = rgb;
  let texto = "#ffffff";
  if (contraste(1, lum) < 4.5) {
    if (contraste(lum, 0) >= 9) texto = "#0b1514"; // cor clara: texto escuro
    else marca = ateContraste(rgb, 4.5);
  }
  return {
    "--marca": paraHex(marca),
    "--texto-marca": texto,
    "--marca-escura": paraHex(ateContraste(rgb, 7)),
  } as CSSProperties;
}

const hexValido = (c: string | null): c is string => !!c && /^#[0-9a-f]{6}$/i.test(c);

/** Texto legível (branco ou quase preto) sobre o fundo dado, o de maior contraste. */
export function textoSobre(fundo: string): string {
  const l = luminancia(paraRgb(fundo));
  return contraste(1, l) >= contraste(l, 0) ? "#ffffff" : "#0b1514";
}

const AA = (a: string, b: string) => contraste(luminancia(paraRgb(a)), luminancia(paraRgb(b))) >= 4.5;
const ESPACO = { compacta: ".8", confortavel: "1", espacosa: "1.25" } as const;

/** CSS do tema da loja (cores com contraste AA, raio, estilo de botão/card, densidade e colunas), para um <style> no <head>. */
export function cssDoTema(t: import("@/lib/tema-loja").TemaLoja): string {
  const v: string[] = [];
  const base = tema(t.cores.primaria) as Record<string, string> | undefined;
  for (const [k, val] of Object.entries(base ?? {})) v.push(`${k}:${val}`);
  const raioP = Math.round(t.raio * 0.7);
  v.push(`--raio:${t.raio}px`, `--raio-p:${raioP}px`, `--colunas:${t.colunas}`, `--espaco:${ESPACO[t.densidade]}`);
  v.push(`--raio-botao:${t.estiloBotao === "pilula" ? "999px" : t.estiloBotao === "quadrado" ? "0px" : raioP + "px"}`);
  if (hexValido(t.cores.secundaria)) v.push(`--secundaria:${t.cores.secundaria}`, `--texto-secundaria:${textoSobre(t.cores.secundaria)}`);
  if (hexValido(t.cores.destaque)) v.push(`--destaque:${t.cores.destaque}`, `--texto-destaque:${textoSobre(t.cores.destaque)}`);
  let css = `:root{${v.join(";")}}`;
  // fundo/texto próprios só valem com contraste AA entre si; senão fica o padrão do design system
  const { fundo, texto, fundoEscuro, textoEscuro } = t.cores;
  if (hexValido(fundo) && hexValido(texto) && AA(fundo, texto)) css += `html:not([data-tema="escuro"]){--fundo:${fundo};--texto:${texto}}`;
  if (hexValido(fundoEscuro) && hexValido(textoEscuro) && AA(fundoEscuro, textoEscuro)) css += `html[data-tema="escuro"]{--fundo:${fundoEscuro};--texto:${textoEscuro}}`;
  return css;
}
