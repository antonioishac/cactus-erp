import type { Metadata } from "next";
import Link from "next/link";
import type { ReactNode } from "react";
import { ApiError, vitrine } from "@/lib/api";
import "./globals.css";

export async function generateMetadata(): Promise<Metadata> {
  try {
    const loja = await vitrine.loja();
    return { title: loja.nome, description: `Loja online ${loja.nome}` };
  } catch {
    return { title: "Loja" };
  }
}

export default async function RootLayout({ children }: { children: ReactNode }) {
  let nome = "Loja";
  try {
    nome = (await vitrine.loja()).nome;
  } catch (e) {
    if (!(e instanceof ApiError)) throw e;
  }
  return (
    <html lang="pt-BR">
      <body>
        <header className="topo">
          <Link href="/" className="marca">
            {nome}
          </Link>
          <form action="/" className="busca">
            <input name="busca" placeholder="Buscar produtos" aria-label="Buscar produtos" />
            <button type="submit">Buscar</button>
          </form>
        </header>
        <main className="conteudo">{children}</main>
        <footer className="rodape">© {new Date().getFullYear()} {nome}</footer>
      </body>
    </html>
  );
}
