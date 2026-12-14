import Link from "next/link";
import { ApiError, moeda, vitrine } from "@/lib/api";

interface Props {
  searchParams: Promise<{ categoria?: string; busca?: string; pagina?: string }>;
}

function link(params: Record<string, string | undefined>) {
  const q = new URLSearchParams();
  for (const [k, v] of Object.entries(params)) if (v) q.set(k, v);
  const s = q.toString();
  return s ? `/?${s}` : "/";
}

export default async function Home({ searchParams }: Props) {
  const { categoria, busca, pagina } = await searchParams;
  const paginaAtual = Math.max(0, Number(pagina ?? 0) || 0);

  let categorias, produtos;
  try {
    [categorias, produtos] = await Promise.all([
      vitrine.categorias(),
      vitrine.produtos({ categoriaId: categoria ? Number(categoria) : undefined, busca, pagina: paginaAtual }),
    ]);
  } catch (e) {
    if (e instanceof ApiError && e.status === 404) {
      return <p className="vazio">Esta loja não está disponível.</p>;
    }
    throw e;
  }

  return (
    <>
      <nav className="categorias" aria-label="Categorias">
        <Link href={link({ busca })} className={!categoria ? "ativa" : ""}>Todas</Link>
        {categorias.map((c) => (
          <Link key={c.id} href={link({ categoria: String(c.id), busca })} className={categoria === String(c.id) ? "ativa" : ""}>
            {c.nome}
          </Link>
        ))}
      </nav>

      {produtos.conteudo.length === 0 ? (
        <p className="vazio">Nenhum produto encontrado.</p>
      ) : (
        <section className="grade">
          {produtos.conteudo.map((p) => (
            <Link key={p.id} href={`/produtos/${p.id}`} className="cartao">
              {p.imagens.length > 0 ? (
                <img src={`/imagens/${p.imagens[0]}`} alt={p.nome} className="foto" loading="lazy" />
              ) : (
                <div className="foto" aria-hidden="true" />
              )}
              <h3>{p.nome}</h3>
              <span className="suave">{p.marca ?? p.categoriaNome}</span>
              {p.precoAPartirDe !== null && <span className="preco">a partir de {moeda(p.precoAPartirDe)}</span>}
              {!p.disponivel && <span className="esgotado">Indisponível</span>}
            </Link>
          ))}
        </section>
      )}

      {produtos.totalPaginas > 1 && (
        <nav className="paginacao" aria-label="Paginação">
          {!produtos.primeiraPagina && <Link href={link({ categoria, busca, pagina: String(paginaAtual - 1) })}>← Anterior</Link>}
          <span className="suave">Página {produtos.paginaAtual + 1} de {produtos.totalPaginas}</span>
          {!produtos.ultimaPagina && <Link href={link({ categoria, busca, pagina: String(paginaAtual + 1) })}>Próxima →</Link>}
        </nav>
      )}
    </>
  );
}
