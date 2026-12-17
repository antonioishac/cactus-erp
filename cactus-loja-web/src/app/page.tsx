import Link from "next/link";
import { ApiError, moeda, vitrine } from "@/lib/api";

interface Props {
  searchParams: Promise<{
    categoria?: string;
    busca?: string;
    pagina?: string;
    min?: string;
    max?: string;
    disponiveis?: string;
    atributo?: string | string[];
    ordem?: string;
  }>;
}

/** Aceita "1.234,50" ou "1234.50"; qualquer outra coisa é ignorada. */
function preco(texto?: string) {
  if (!texto) return undefined;
  const limpo = texto.includes(",") ? texto.replace(/\./g, "").replace(",", ".") : texto;
  return /^\d+(\.\d{1,2})?$/.test(limpo.trim()) ? limpo.trim() : undefined;
}

function link(params: Record<string, string | string[] | undefined>) {
  const q = new URLSearchParams();
  for (const [k, v] of Object.entries(params)) for (const item of [v].flat()) if (item) q.append(k, item);
  const s = q.toString();
  return s ? `/?${s}` : "/";
}

const dinheiro = (v: number) => v.toLocaleString("pt-BR", { style: "currency", currency: "BRL" });

export default async function Home({ searchParams }: Props) {
  const { categoria, busca, pagina, min, max, disponiveis, atributo, ordem } = await searchParams;
  const paginaAtual = Math.max(0, Number(pagina ?? 0) || 0);
  const categoriaId = categoria ? Number(categoria) : undefined;
  const marcados = [atributo ?? []].flat();
  const filtros = { min, max, disponiveis, atributo: marcados, ordem };
  const filtrando = Boolean(min || max || disponiveis || marcados.length);

  // Anúncio é acessório: se falhar, a vitrine continua.
  const promocoes = await vitrine.promocoes().catch(() => []);
  let categorias, produtos, facetas;
  try {
    [categorias, produtos, facetas] = await Promise.all([
      vitrine.categorias(),
      vitrine.produtos({
        categoriaId, busca, pagina: paginaAtual, precoMinimo: preco(min), precoMaximo: preco(max),
        disponiveis: disponiveis === "1", atributos: marcados, ordem,
      }),
      vitrine.facetas({ categoriaId, busca }),
    ]);
  } catch (e) {
    if (e instanceof ApiError && e.status === 404) {
      return <p className="vazio">Esta loja não está disponível.</p>;
    }
    throw e;
  }

  return (
    <>
      {promocoes.map((p, i) => (
        <p key={i} className="promocao">
          {p.tipo === "PERCENTUAL"
            ? `${p.valor.toLocaleString("pt-BR")}% de desconto`
            : `${dinheiro(p.valor)} de desconto`}
          {p.escopoNome ? ` em “${p.escopoNome}”` : ""}
          {p.valorMinimo ? ` em compras a partir de ${dinheiro(p.valorMinimo)}` : ""}
          {p.validoAte ? `, até ${p.validoAte.split("-").reverse().join("/")}` : ""}
          . Aplicado automaticamente no checkout.
        </p>
      ))}

      <nav className="categorias" aria-label="Categorias">
        <Link href={link({ busca })} className={!categoria ? "ativa" : ""}>Todas</Link>
        {categorias.map((c) => (
          <Link key={c.id} href={link({ categoria: String(c.id), busca })} className={categoria === String(c.id) ? "ativa" : ""}>
            {c.nome}
          </Link>
        ))}
      </nav>

      <details className="filtros" open={filtrando}>
        <summary>Filtrar e ordenar</summary>
        <form method="get" className="formulario">
          {categoria && <input type="hidden" name="categoria" value={categoria} />}
          {busca && <input type="hidden" name="busca" value={busca} />}
          {facetas.atributos.map((a) => (
            <fieldset key={a.nome}>
              <legend>{a.nome}</legend>
              <div className="linha">
                {a.valores.map((v) => (
                  <label key={v.valor}>
                    <input type="checkbox" name="atributo" value={`${a.nome}:${v.valor}`}
                      defaultChecked={marcados.includes(`${a.nome}:${v.valor}`)} />{" "}
                    {v.valor} <span className="suave">({v.total})</span>
                  </label>
                ))}
              </div>
            </fieldset>
          ))}
          <div className="linha">
            <label>
              Preço de <input name="min" inputMode="decimal" className="qtd" defaultValue={min}
                placeholder={facetas.precoMinimo?.toFixed(0)} />
            </label>
            <label>
              até <input name="max" inputMode="decimal" className="qtd" defaultValue={max}
                placeholder={facetas.precoMaximo?.toFixed(0)} />
            </label>
            <label>
              <input type="checkbox" name="disponiveis" value="1" defaultChecked={disponiveis === "1"} /> Só disponíveis
            </label>
          </div>
          <div className="linha">
            <label>
              Ordenar por{" "}
              <select name="ordem" defaultValue={ordem ?? "NOME"}>
                <option value="NOME">Nome</option>
                <option value="MENOR_PRECO">Menor preço</option>
                <option value="MAIOR_PRECO">Maior preço</option>
              </select>
            </label>
            <button type="submit">Aplicar</button>
            {filtrando && <Link href={link({ categoria, busca })}>Limpar filtros</Link>}
          </div>
        </form>
      </details>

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
          {!produtos.primeiraPagina && <Link href={link({ categoria, busca, ...filtros, pagina: String(paginaAtual - 1) })}>← Anterior</Link>}
          <span className="suave">Página {produtos.paginaAtual + 1} de {produtos.totalPaginas}</span>
          {!produtos.ultimaPagina && <Link href={link({ categoria, busca, ...filtros, pagina: String(paginaAtual + 1) })}>Próxima →</Link>}
        </nav>
      )}
    </>
  );
}
