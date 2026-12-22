import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { Breadcrumb } from "@/components/Breadcrumb";
import { CartaoProduto } from "@/components/CartaoProdutoLoja";
import { IcLupa } from "@/components/Icones";
import { OrdenaSelect } from "@/components/OrdenaSelect";
import { PainelFiltros } from "@/components/PainelFiltros";
import { ApiError, Categoria, vitrine } from "@/lib/api";
import { corHex, ehCor } from "@/lib/produto-util";
import { moeda } from "@/lib/produto-util";

type Q = Record<string, string | string[] | undefined>;
interface Props {
  searchParams: Promise<Q>;
}

const um = (v: string | string[] | undefined) => (Array.isArray(v) ? v[0] : v);
const varios = (v: string | string[] | undefined) => [v ?? []].flat().filter(Boolean) as string[];

/** Aceita "1.234,50" ou "1234.50"; qualquer outra coisa é ignorada. */
function preco(texto?: string) {
  if (!texto) return undefined;
  const limpo = texto.includes(",") ? texto.replace(/\./g, "").replace(",", ".") : texto;
  return /^\d+(\.\d{1,2})?$/.test(limpo.trim()) ? limpo.trim() : undefined;
}

function href(params: Q) {
  const q = new URLSearchParams();
  for (const [k, v] of Object.entries(params)) for (const item of [v].flat()) if (item) q.append(k, item);
  const s = q.toString();
  return s ? `/produtos?${s}` : "/produtos";
}

export async function generateMetadata({ searchParams }: Props): Promise<Metadata> {
  const busca = um((await searchParams).busca);
  const q = await searchParams;
  // Busca e páginas além da primeira não entram no índice (conteúdo duplicado); a categoria sim.
  const categoria = um(q.categoria);
  const filtrada = Boolean(busca) || Object.keys(q).some((k) => !["categoria"].includes(k));
  return {
    title: busca ? `Resultados para “${busca}”` : "Produtos",
    alternates: { canonical: categoria && /^\d+$/.test(categoria) ? `/produtos?categoria=${categoria}` : "/produtos" },
    robots: filtrada ? { index: false, follow: true } : undefined,
  };
}

const FAIXAS = [
  { rotulo: "Até R$ 100", min: undefined, max: "100" },
  { rotulo: "R$ 100 a R$ 300", min: "100", max: "300" },
  { rotulo: "R$ 300 a R$ 1.000", min: "300", max: "1000" },
  { rotulo: "R$ 1.000 a R$ 3.000", min: "1000", max: "3000" },
  { rotulo: "Acima de R$ 3.000", min: "3000", max: undefined },
];

const NOTAS = [4, 3, 2];

export default async function Produtos({ searchParams }: Props) {
  const q = await searchParams;
  const busca = um(q.busca)?.trim() || undefined;
  const categoria = um(q.categoria);
  const categoriaId = categoria && /^\d+$/.test(categoria) ? Number(categoria) : undefined;
  const min = um(q.min);
  const max = um(q.max);
  const disponiveis = um(q.disponiveis) === "1";
  const promocao = um(q.promocao) === "1";
  const freteGratis = um(q.frete) === "1";
  const nota = Number(um(q.nota)) || 0;
  const marcas = varios(q.marca);
  const atributos = varios(q.atributo);
  const ordem = um(q.ordem) || "RELEVANCIA";
  const paginaAtual = Math.max(0, Number(um(q.pagina) ?? 0) || 0);

  let categorias: Categoria[], produtos, facetas;
  try {
    [categorias, produtos, facetas] = await Promise.all([
      vitrine.categorias(),
      vitrine.produtos({
        categoriaId, busca, pagina: paginaAtual, tamanho: 16, precoMinimo: preco(min), precoMaximo: preco(max),
        disponiveis, atributos, ordem: ordem === "RELEVANCIA" ? undefined : ordem, marca: marcas,
        notaMinima: nota || undefined, freteGratis, emPromocao: promocao,
      }),
      vitrine.facetas({ categoriaId, busca }),
    ]);
  } catch (e) {
    if (e instanceof ApiError && e.status === 404) notFound();
    throw e;
  }

  const catAtual = categorias.find((c) => c.id === categoriaId);
  const base: Q = { busca, categoria, min, max, disponiveis: disponiveis ? "1" : undefined, promocao: promocao ? "1" : undefined,
    frete: freteGratis ? "1" : undefined, nota: nota ? String(nota) : undefined, marca: marcas, atributo: atributos, ordem: ordem === "RELEVANCIA" ? undefined : ordem };
  const sem = (chaves: string[], extra: Q = {}) => href({ ...base, ...Object.fromEntries(chaves.map((c) => [c, undefined])), ...extra, pagina: undefined });

  // chips dos filtros ativos, cada um com o link que o remove
  const chips: { rotulo: string; remover: string }[] = [];
  if (busca) chips.push({ rotulo: `Busca: ${busca}`, remover: sem(["busca"]) });
  if (catAtual) chips.push({ rotulo: catAtual.nome, remover: sem(["categoria"]) });
  if (min || max) chips.push({ rotulo: `${min ? moeda(Number(preco(min) ?? 0)) : "R$ 0"} – ${max ? moeda(Number(preco(max) ?? 0)) : "sem limite"}`, remover: sem(["min", "max"]) });
  for (const m of marcas) chips.push({ rotulo: m, remover: sem([], { marca: marcas.filter((x) => x !== m) }) });
  for (const a of atributos) chips.push({ rotulo: a.replace(":", ": "), remover: sem([], { atributo: atributos.filter((x) => x !== a) }) });
  if (nota) chips.push({ rotulo: `${nota}★ ou mais`, remover: sem(["nota"]) });
  if (freteGratis) chips.push({ rotulo: "Frete grátis", remover: sem(["frete"]) });
  if (promocao) chips.push({ rotulo: "Em promoção", remover: sem(["promocao"]) });
  if (disponiveis) chips.push({ rotulo: "Só disponíveis", remover: sem(["disponiveis"]) });

  const titulo = busca ? `Resultados para “${busca}”` : catAtual ? catAtual.nome : promocao ? "Ofertas" : "Produtos";
  const total = produtos.totalRegistros;
  const ocultosOrdem: [string, string][] = [];
  for (const [k, v] of Object.entries(base)) if (k !== "ordem") for (const i of [v].flat()) if (i) ocultosOrdem.push([k, i]);

  const raiz = categorias.filter((c) => c.categoriaPaiId === null);
  const contagemCat = new Map((facetas.categorias ?? []).map((c) => [c.id, c.total]));
  const filhas = (id: number) => categorias.filter((c) => c.categoriaPaiId === id);
  const contagemNota = new Map((facetas.notas ?? []).map((n) => [n.estrelasOuMais, n.total]));

  return (
    <>
      <Breadcrumb trilha={[{ nome: "Produtos", href: "/produtos" }, ...(catAtual ? [{ nome: catAtual.nome }] : [])]} />
      <div className="lista-cab">
        <div>
          <h1>{titulo}</h1>
          <p className="resultado" role="status" aria-live="polite">
            {total === 0 ? "Nenhum produto" : `Mostrando ${total} ${total === 1 ? "produto" : "produtos"}`}
            {busca ? ` para “${busca}”` : ""}
          </p>
        </div>
        <OrdenaSelect atual={ordem} ocultos={ocultosOrdem} />
      </div>

      <div className="lista-layout">
        <PainelFiltros ativos={chips.length - (busca ? 1 : 0)} total={total}>
          {busca && <input type="hidden" name="busca" value={busca} />}
          {ordem !== "RELEVANCIA" && <input type="hidden" name="ordem" value={ordem} />}

          <details className="filtro" open>
            <summary>Categoria</summary>
            <div className="conteudo-filtro">
              <label className="check"><input type="radio" name="categoria" value="" defaultChecked={!categoriaId} /> Todas</label>
              {raiz.map((c) => {
                const abertaPai = categoriaId === c.id || filhas(c.id).some((f) => f.id === categoriaId);
                return (
                  <div key={c.id}>
                    <label className="check">
                      <input type="radio" name="categoria" value={c.id} defaultChecked={categoriaId === c.id} /> {c.nome}
                      {contagemCat.has(c.id) && <span className="n">{contagemCat.get(c.id)}</span>}
                    </label>
                    {abertaPai && filhas(c.id).map((f) => (
                      <label key={f.id} className="check" style={{ marginLeft: 22 }}>
                        <input type="radio" name="categoria" value={f.id} defaultChecked={categoriaId === f.id} /> {f.nome}
                        {contagemCat.has(f.id) && <span className="n">{contagemCat.get(f.id)}</span>}
                      </label>
                    ))}
                  </div>
                );
              })}
            </div>
          </details>

          <details className="filtro" open>
            <summary>Preço</summary>
            <div className="conteudo-filtro">
              {FAIXAS.map((f) => {
                const ativa = (f.min ?? "") === (min ?? "") && (f.max ?? "") === (max ?? "");
                return (
                  <Link key={f.rotulo} href={ativa ? sem(["min", "max"]) : sem([], { min: f.min, max: f.max })} className="check" aria-current={ativa || undefined}>
                    <input type="checkbox" checked={ativa} readOnly tabIndex={-1} aria-hidden="true" /> {f.rotulo}
                  </Link>
                );
              })}
              <div className="faixa-preco">
                <input name="min" inputMode="decimal" defaultValue={min} placeholder={facetas.precoMinimo !== null ? `R$ ${Math.floor(facetas.precoMinimo)}` : "Mín."} aria-label="Preço mínimo" />
                <span className="suave">até</span>
                <input name="max" inputMode="decimal" defaultValue={max} placeholder={facetas.precoMaximo !== null ? `R$ ${Math.ceil(facetas.precoMaximo)}` : "Máx."} aria-label="Preço máximo" />
              </div>
            </div>
          </details>

          {(facetas.marcas ?? []).length > 0 && (
            <details className="filtro" open>
              <summary>Marca</summary>
              <div className="conteudo-filtro">
                {facetas.marcas!.map((m) => (
                  <label key={m.valor} className="check">
                    <input type="checkbox" name="marca" value={m.valor} defaultChecked={marcas.includes(m.valor)} /> {m.valor}
                    <span className="n">{m.total}</span>
                  </label>
                ))}
              </div>
            </details>
          )}

          {facetas.atributos.map((a) => (
            <details key={a.nome} className="filtro" open>
              <summary>{a.nome}</summary>
              <div className="conteudo-filtro">
                {ehCor(a.nome) ? (
                  <div className="cores">
                    {a.valores.map((v) => {
                      const hex = corHex(v.valor);
                      return (
                        <label key={v.valor} className="cor" title={`${v.valor} (${v.total})`}>
                          <input type="checkbox" name="atributo" value={`${a.nome}:${v.valor}`} defaultChecked={atributos.includes(`${a.nome}:${v.valor}`)} aria-label={`${v.valor}, ${v.total} produtos`} />
                          <span className="bola" style={{ background: hex ?? "conic-gradient(#f43f5e,#f59e0b,#22c55e,#3b82f6,#a855f7,#f43f5e)" }} />
                        </label>
                      );
                    })}
                  </div>
                ) : (
                  a.valores.map((v) => (
                    <label key={v.valor} className="check">
                      <input type="checkbox" name="atributo" value={`${a.nome}:${v.valor}`} defaultChecked={atributos.includes(`${a.nome}:${v.valor}`)} /> {v.valor}
                      <span className="n">{v.total}</span>
                    </label>
                  ))
                )}
              </div>
            </details>
          ))}

          <details className="filtro" open>
            <summary>Avaliação</summary>
            <div className="conteudo-filtro">
              {NOTAS.map((n) => (
                <label key={n} className="check">
                  <input type="radio" name="nota" value={n} defaultChecked={nota === n} />
                  <span aria-hidden="true" style={{ color: "var(--estrela)", letterSpacing: 1 }}>{"★".repeat(n)}<span style={{ color: "var(--borda)" }}>{"★".repeat(5 - n)}</span></span>
                  <span>{`${n} ou mais`}</span>
                  {contagemNota.has(n) && <span className="n">{contagemNota.get(n)}</span>}
                </label>
              ))}
              <label className="check"><input type="radio" name="nota" value="" defaultChecked={!nota} /> Qualquer nota</label>
            </div>
          </details>

          <details className="filtro" open>
            <summary>Entrega e ofertas</summary>
            <div className="conteudo-filtro">
              <label className="check"><input type="checkbox" name="frete" value="1" defaultChecked={freteGratis} /> Frete grátis{facetas.freteGratis !== undefined && <span className="n">{facetas.freteGratis}</span>}</label>
              <label className="check"><input type="checkbox" name="promocao" value="1" defaultChecked={promocao} /> Em promoção{facetas.emPromocao !== undefined && <span className="n">{facetas.emPromocao}</span>}</label>
              <label className="check"><input type="checkbox" name="disponiveis" value="1" defaultChecked={disponiveis} /> Só disponíveis{facetas.disponiveis !== undefined && <span className="n">{facetas.disponiveis}</span>}</label>
            </div>
          </details>
        </PainelFiltros>

        <section aria-label="Resultados">
          {chips.length > 0 && (
            <div className="chips" aria-label="Filtros ativos">
              {chips.map((c, i) => (
                <Link key={i} href={c.remover} className="chip" aria-label={`Remover filtro ${c.rotulo}`}>{c.rotulo}<i aria-hidden="true">×</i></Link>
              ))}
              <Link href={busca ? href({ busca }) : "/produtos"} className="limpar">Limpar tudo</Link>
            </div>
          )}

          {produtos.conteudo.length === 0 ? (
            <div className="vazio">
              <span className="ilustra"><IcLupa /></span>
              <h2>Nenhum produto encontrado</h2>
              <p>{chips.length ? "Tente remover alguns filtros ou buscar por outro termo." : "Ainda não há produtos nesta categoria."}</p>
              {chips.length > 0 && <Link href="/produtos" className="botao">Limpar filtros</Link>}
            </div>
          ) : (
            <div className="grade tres">
              {produtos.conteudo.map((p, i) => <CartaoProduto key={p.id} p={p} prioridade={i < 4} nivel={2} />)}
            </div>
          )}

          {produtos.totalPaginas > 1 && <Paginacao atual={paginaAtual} total={produtos.totalPaginas} base={base} />}
        </section>
      </div>
    </>
  );
}

function Paginacao({ atual, total, base }: { atual: number; total: number; base: Q }) {
  const paginas = new Set([0, total - 1, atual - 1, atual, atual + 1]);
  const lista = [...paginas].filter((p) => p >= 0 && p < total).sort((a, b) => a - b);
  const alvo = (p: number) => href({ ...base, pagina: p ? String(p) : undefined });
  return (
    <nav className="paginacao" aria-label="Paginação">
      {atual > 0 && <Link href={alvo(atual - 1)} rel="prev">← Anterior</Link>}
      {lista.map((p, i) => (
        <span key={p} style={{ display: "contents" }}>
          {i > 0 && p - lista[i - 1] > 1 && <span className="suave" aria-hidden="true">…</span>}
          {p === atual ? <span className="pg atual" aria-current="page">{p + 1}</span> : <Link href={alvo(p)} aria-label={`Página ${p + 1}`}>{p + 1}</Link>}
        </span>
      ))}
      {atual < total - 1 && <Link href={alvo(atual + 1)} rel="next">Próxima →</Link>}
    </nav>
  );
}
