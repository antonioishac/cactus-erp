import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { ApiError, vitrine } from "@/lib/api";

export const dynamic = "force-dynamic";
type Props = { params: Promise<{ slug: string }> };

async function carregar(slug: string) {
  if (!/^[a-z0-9][a-z0-9-]{0,79}$/.test(slug)) return null;
  try {
    return await vitrine.pagina(slug);
  } catch (e) {
    if (e instanceof ApiError && e.status === 404) return null;
    throw e;
  }
}

export async function generateMetadata({ params }: Props): Promise<Metadata> {
  const p = await carregar((await params).slug).catch(() => null);
  return p ? { title: p.titulo, description: p.descricao ?? undefined, alternates: { canonical: `/p/${p.slug}` } } : { title: "Página não encontrada" };
}

/** Página institucional: o conteúdo é texto puro do lojista (parágrafos por linha em branco), nunca HTML. */
export default async function PaginaInstitucional({ params }: Props) {
  const p = await carregar((await params).slug);
  if (!p) notFound();
  const blocos = p.conteudo.split(/\n{2,}/).map((b) => b.trim()).filter(Boolean);
  return (
    <article className="pagina-inst">
      <h1>{p.titulo}</h1>
      <div className="texto">
        {blocos.map((b, i) => <p key={i} style={{ whiteSpace: "pre-line" }}>{b}</p>)}
      </div>
    </article>
  );
}
