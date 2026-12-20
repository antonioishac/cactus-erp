// Fontes da loja. O next/font precisa conhecer cada família em tempo de build, então as opções são um conjunto fechado
// preload:false evita baixar as 8 famílias em todas as páginas (eram ~600 KB disputando banda com o LCP).
// (FONTES em tema-loja.ts); só a família escolhida pela loja é aplicada (e baixada pelo navegador).
import { DM_Sans, Inter, Lora, Montserrat, Nunito, Playfair_Display, Poppins, Roboto } from "next/font/google";
import type { Fonte } from "@/lib/tema-loja";

const inter = Inter({ subsets: ["latin", "latin-ext"], display: "swap", preload: false, variable: "--f-inter" });
const poppins = Poppins({ subsets: ["latin", "latin-ext"], display: "swap", preload: false, weight: ["400", "500", "600", "700", "800"], variable: "--f-poppins" });
const montserrat = Montserrat({ subsets: ["latin", "latin-ext"], display: "swap", preload: false, variable: "--f-montserrat" });
const playfair = Playfair_Display({ subsets: ["latin", "latin-ext"], display: "swap", preload: false, variable: "--f-playfair" });
const lora = Lora({ subsets: ["latin", "latin-ext"], display: "swap", preload: false, variable: "--f-lora" });
const roboto = Roboto({ subsets: ["latin", "latin-ext"], display: "swap", preload: false, weight: ["400", "500", "700", "900"], variable: "--f-roboto" });
const nunito = Nunito({ subsets: ["latin", "latin-ext"], display: "swap", preload: false, variable: "--f-nunito" });
const dmSans = DM_Sans({ subsets: ["latin", "latin-ext"], display: "swap", preload: false, variable: "--f-dmsans" });

const MAPA: Record<Fonte, { fonte: { variable: string }; css: string }> = {
  Inter: { fonte: inter, css: "--f-inter" },
  Poppins: { fonte: poppins, css: "--f-poppins" },
  Montserrat: { fonte: montserrat, css: "--f-montserrat" },
  "Playfair Display": { fonte: playfair, css: "--f-playfair" },
  Lora: { fonte: lora, css: "--f-lora" },
  Roboto: { fonte: roboto, css: "--f-roboto" },
  Nunito: { fonte: nunito, css: "--f-nunito" },
  "DM Sans": { fonte: dmSans, css: "--f-dmsans" },
};

/** Classe que define a variável da família e o valor de `--fonte` (com fallback de sistema). */
export function fonteDaLoja(f: Fonte): { classe: string; familia: string } {
  const m = MAPA[f] ?? MAPA.Inter;
  return { classe: m.fonte.variable, familia: `var(${m.css}), ui-sans-serif, system-ui, -apple-system, "Segoe UI", Roboto, Arial, sans-serif` };
}
