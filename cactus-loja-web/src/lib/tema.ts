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
