import { textoFechada } from "@/lib/produto-util";
import type { Metadata, Viewport } from "next";
import type { ReactNode } from "react";
import { Cabecalho } from "@/components/Cabecalho";
import { Rodape } from "@/components/Rodape";
import { LojaProvider } from "@/components/ImagemLoja";
import { Rastreio } from "@/components/Rastreio";
import { scriptTema } from "@/lib/script-tema";
import { fonteDaLoja } from "@/lib/fontes";
import { origemPublica, temaLoja } from "@/lib/tema-loja";
import { COOKIE_AVISO, carrinhoAtual, lerCookie } from "@/lib/carrinho";
import { Categoria, Loja, Personalizacao, vitrine } from "@/lib/api";
import { cssDoTema } from "@/lib/tema";
import "./globals.css";

// Preço e estoque vêm da API a cada requisição: nada é pré-renderizado (o build não depende da API no ar).
export const dynamic = "force-dynamic";

export const viewport: Viewport = { width: "device-width", initialScale: 1, themeColor: "#0f766e" };

export async function generateMetadata(): Promise<Metadata> {
  const metadataBase = new URL(await origemPublica());
  try {
    const [{ nome }, t] = await Promise.all([vitrine.loja(), temaLoja()]);
    const titulo = t.seo.titulo ?? nome;
    const descricao = t.seo.descricao ?? `Compre online na ${nome}: ofertas, pagamento seguro e entrega acompanhada.`;
    return {
      metadataBase,
      title: { default: titulo, template: `%s — ${nome}` },
      description: descricao,
      alternates: { canonical: "./" },
      icons: { icon: t.favicon ? "/favicon-loja" : "/icones/192", apple: "/icones/180" },
      appleWebApp: { capable: true, title: nome, statusBarStyle: "default" },
      openGraph: { siteName: nome, locale: "pt_BR", type: "website", images: ["/icones/512"] },
      twitter: { card: "summary" },
    };
  } catch {
    return { metadataBase, title: "Loja" };
  }
}

export default async function RootLayout({ children }: { children: ReactNode }) {
  let loja: Loja = { id: 0, nome: "Loja", subdominio: "", emailContato: null, telefone: null, corPrimaria: null, logo: null, parcelasSemJuros: 0, parcelasMax: 1, parcelaMinima: 0 };
  let categorias: Categoria[] = [];
  let pers: Personalizacao | null = null;
  try {
    [loja, categorias, pers] = await Promise.all([vitrine.loja(), vitrine.categorias().catch(() => []), vitrine.personalizacao().catch(() => null)]);
  } catch {
    // API fora do ar ou loja inexistente: cabeçalho genérico; a página trata o erro.
  }
  const t = await temaLoja();
  const { classe, familia } = fonteDaLoja(t.fonte);
  const aviso = await lerCookie(COOKIE_AVISO);
  const carrinho = await carrinhoAtual().catch(() => null);
  return (
    <html lang="pt-BR" suppressHydrationWarning data-scroll-behavior="smooth" className={classe} data-botao={t.estiloBotao} data-card={t.estiloCard} style={{ ["--fonte" as string]: familia }}>
      <head>
        <script dangerouslySetInnerHTML={{ __html: scriptTema(t.modo) }} />
        <style dangerouslySetInnerHTML={{ __html: cssDoTema(t) }} />
      </head>
      <body>
        <LojaProvider subdominio={loja.subdominio}>
        <Cabecalho loja={loja} categorias={categorias} carrinho={carrinho} pers={pers} tema={t} />
        <main className="conteudo" id="conteudo" tabIndex={-1}>
          {loja.aberta === false && <p className="aviso" role="status">{textoFechada(loja.proximaAbertura)}</p>}
          {aviso && <p className="aviso" role="status">{aviso}</p>}
          {children}
        </main>
        <Rodape loja={loja} categorias={categorias} pers={pers} tema={t} />
        <Rastreio analyticsId={t.analyticsId} pixelId={t.pixelId} />
        </LojaProvider>
      </body>
    </html>
  );
}
