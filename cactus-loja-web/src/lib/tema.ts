import type { CSSProperties } from "react";

/** Variáveis de cor da loja. Escolhe texto claro ou escuro conforme a luminosidade, para o botão continuar legível. */
export function tema(cor: string | null): CSSProperties | undefined {
  if (!cor || !/^#[0-9a-f]{6}$/i.test(cor)) return undefined;
  const [r, g, b] = [1, 3, 5].map((i) => {
    const c = parseInt(cor.slice(i, i + 2), 16) / 255;
    return c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4;
  });
  const luminancia = 0.2126 * r + 0.7152 * g + 0.0722 * b;
  return { "--marca": cor, "--texto-marca": luminancia > 0.179 ? "#000000" : "#ffffff" } as CSSProperties;
}
