import type { Metadata, Viewport } from "next";
import type { ReactNode } from "react";
import { Cabecalho } from "@/components/Cabecalho";
import { Rodape } from "@/components/Rodape";
import { SCRIPT_TEMA } from "@/components/TemaBotao";
import { COOKIE_AVISO, carrinhoAtual, lerCookie } from "@/lib/carrinho";
import { Categoria, Loja, Personalizacao, vitrine } from "@/lib/api";
import { origem } from "@/lib/loja-do-host";
import { tema } from "@/lib/tema";
import "./globals.css";

// Preço e estoque vêm da API a cada requisição: nada é pré-renderizado (o build não depende da API no ar).
export const dynamic = "force-dynamic";

export const viewport: Viewport = { width: "device-width", initialScale: 1, themeColor: "#0f766e" };

export async function generateMetadata(): Promise<Metadata> {
  const metadataBase = new URL(await origem());
  try {
    const { nome } = await vitrine.loja();
    return {
      metadataBase,
      title: { default: nome, template: `%s — ${nome}` },
      description: `Compre online na ${nome}: ofertas, pagamento seguro e entrega acompanhada.`,
      openGraph: { siteName: nome, locale: "pt_BR", type: "website" },
    };
  } catch {
    return { metadataBase, title: "Loja" };
  }
}

export default async function RootLayout({ children }: { children: ReactNode }) {
  let loja: Loja = { id: 0, nome: "Loja", subdominio: "", emailContato: null, telefone: null, corPrimaria: null, logo: null };
  let categorias: Categoria[] = [];
  let pers: Personalizacao | null = null;
  try {
    [loja, categorias, pers] = await Promise.all([vitrine.loja(), vitrine.categorias().catch(() => []), vitrine.personalizacao().catch(() => null)]);
  } catch {
    // API fora do ar ou loja inexistente: cabeçalho genérico; a página trata o erro.
  }
  const aviso = await lerCookie(COOKIE_AVISO);
  const carrinho = await carrinhoAtual().catch(() => null);
  return (
    <html lang="pt-BR" suppressHydrationWarning data-scroll-behavior="smooth">
      <head>
        <script dangerouslySetInnerHTML={{ __html: SCRIPT_TEMA }} />
      </head>
      <body style={tema(pers?.corPrimaria ?? loja.corPrimaria)}>
        <Cabecalho loja={loja} categorias={categorias} carrinho={carrinho} pers={pers} />
        <main className="conteudo" id="conteudo" tabIndex={-1}>
          {aviso && <p className="aviso" role="status">{aviso}</p>}
          {children}
        </main>
        <Rodape loja={loja} categorias={categorias} pers={pers} />
      </body>
    </html>
  );
}
