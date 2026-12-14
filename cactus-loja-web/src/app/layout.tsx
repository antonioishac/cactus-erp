import type { Metadata } from "next";
import Link from "next/link";
import type { ReactNode } from "react";
import { COOKIE_AVISO, lerCookie } from "@/lib/carrinho";
import { vitrine } from "@/lib/api";
import { origem } from "@/lib/loja-do-host";
import { tema } from "@/lib/tema";
import "./globals.css";

// Preço e estoque vêm da API a cada requisição: nada é pré-renderizado (o build não depende da API no ar).
export const dynamic = "force-dynamic";

export async function generateMetadata(): Promise<Metadata> {
  const metadataBase = new URL(await origem());
  try {
    const { nome } = await vitrine.loja();
    return {
      metadataBase,
      title: { default: nome, template: `%s — ${nome}` },
      description: `Loja online ${nome}`,
      openGraph: { siteName: nome, locale: "pt_BR", type: "website" },
    };
  } catch {
    return { metadataBase, title: "Loja" };
  }
}

export default async function RootLayout({ children }: { children: ReactNode }) {
  let nome = "Loja";
  let cor: string | null = null;
  let logo: string | null = null;
  try {
    ({ nome, corPrimaria: cor, logo } = await vitrine.loja());
  } catch {
    // API fora do ar ou loja inexistente: o cabeçalho usa o nome genérico; a página trata o erro.
  }
  const aviso = await lerCookie(COOKIE_AVISO);
  return (
    <html lang="pt-BR">
      <body style={tema(cor)}>
        <header className="topo">
          <Link href="/" className="marca">
            {logo ? <img src={`/logo?v=${encodeURIComponent(logo)}`} alt={nome} className="logo" /> : nome}
          </Link>
          <form action="/" className="busca">
            <input name="busca" placeholder="Buscar produtos" aria-label="Buscar produtos" />
            <button type="submit">Buscar</button>
          </form>
          <nav className="linha">
            <Link href="/meus-pedidos">Meus pedidos</Link>
            <Link href="/carrinho">Carrinho</Link>
          </nav>
        </header>
        <main className="conteudo">
          {aviso && <p className="aviso" role="status">{aviso}</p>}
          {children}
        </main>
        <footer className="rodape">© {new Date().getFullYear()} {nome}</footer>
      </body>
    </html>
  );
}
