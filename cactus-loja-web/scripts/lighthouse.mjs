// Mede home, listagem e produto com Lighthouse (mobile) contra um build de produção em outra porta:
//   NEXT_DIST_DIR=.next-prod npx next build && NEXT_DIST_DIR=.next-prod LOJA_COOKIE_INSEGURO=1 npx next start -p 3100
//   CHROME_PATH="C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe" npm run lighthouse
import { execFileSync } from "node:child_process";
import { mkdirSync, readFileSync } from "node:fs";

const base = process.env.LH_URL ?? "http://localhost:3100";
const produto = process.env.LH_PRODUTO ?? "61";
mkdirSync(".lh", { recursive: true });
for (const [nome, caminho] of [["home", "/"], ["lista", "/produtos"], ["produto", `/produtos/${produto}`]]) {
  const saida = `.lh/${process.env.LH_PREFIXO ?? "atual"}-${nome}.json`;
  execFileSync("npx", ["lighthouse", base + caminho, "--output=json", `--output-path=${saida}`, "--chrome-flags=--headless=new --no-sandbox", "--quiet"], { stdio: "inherit", shell: true });
  const r = JSON.parse(readFileSync(saida, "utf8"));
  const a = r.audits, c = r.categories;
  console.log(`${nome}: perf ${Math.round(c.performance.score * 100)} a11y ${Math.round(c.accessibility.score * 100)} bp ${Math.round(c["best-practices"].score * 100)} seo ${Math.round(c.seo.score * 100)} | LCP ${a["largest-contentful-paint"].displayValue} CLS ${a["cumulative-layout-shift"].displayValue} TBT ${a["total-blocking-time"].displayValue}`);
}
