import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { Breadcrumb } from "@/components/Breadcrumb";
import { CartaoProduto } from "@/components/CartaoProdutoLoja";
import { CompraProduto } from "@/components/CompraProduto";
import { Estrelas } from "@/components/Estrelas";
import { Galeria } from "@/components/Galeria";
import { IcCaminhao, IcEscudo, IcPix, IcTroca } from "@/components/Icones";
import { VistosRecentemente } from "@/components/ProdutosSalvos";
import { VistoRegistro } from "@/components/VistoRegistro";
import { ApiError, Produto, vitrine } from "@/lib/api";
import { origemPublica } from "@/lib/tema-loja";
import { nota1 } from "@/lib/produto-util";

interface Props {
  params: Promise<{ id: string }>;
  searchParams?: Promise<{ nota?: string; avals?: string }>;
}

export async function generateMetadata({ params }: Props): Promise<Metadata> {
  const produtoId = Number((await params).id);
  if (!Number.isInteger(produtoId)) return {};
  try {
    const produto = await vitrine.produto(produtoId);
    const description = produto.descricao?.slice(0, 160) ?? `${produto.nome} — ${produto.categoriaNome}`;
    const images = produto.imagens.length > 0 ? [`/imagens/${produto.imagens[0]}`] : undefined;
    return {
      title: produto.nome,
      description,
      alternates: { canonical: `/produtos/${produto.id}` },
      openGraph: { title: produto.nome, description, images, type: "website" },
      twitter: { card: images ? "summary_large_image" : "summary" },
    };
  } catch {
    return {};
  }
}

const ORDENS_AVAL = [
  { v: "RECENTES", r: "Mais recentes" },
  { v: "MELHORES", r: "Melhores" },
  { v: "PIORES", r: "Piores" },
];

export default async function ProdutoPage({ params, searchParams }: Props) {
  const { id } = await params;
  const q = (await searchParams) ?? {};
  const filtroNota = [1, 2, 3, 4, 5].includes(Number(q.nota)) ? Number(q.nota) : 0;
  const ordemAval = ORDENS_AVAL.some((o) => o.v === q.avals) ? q.avals! : "RECENTES";
  const produtoId = Number(id);
  if (!Number.isInteger(produtoId)) notFound();

  let produto: Produto;
  try {
    produto = await vitrine.produto(produtoId);
  } catch (e) {
    if (e instanceof ApiError && e.status === 404) notFound();
    throw e;
  }

  const [avaliacoes, resumo, relacionados, tambem, categorias, lojaCfg] = await Promise.all([
    produto.totalAvaliacoes > 0
      ? vitrine.avaliacoes(produto.id, { tamanho: 10, nota: filtroNota || undefined, ordem: ordemAval }).then((r) => r.conteudo).catch(() => [])
      : Promise.resolve([]),
    produto.totalAvaliacoes > 0 ? vitrine.resumoAvaliacoes(produto.id).catch(() => null) : Promise.resolve(null),
    vitrine.relacionados(produto.id).then((l) => l.slice(0, 4)).catch(() => []),
    vitrine.quemComprouTambem(produto.id).then((l) => l.slice(0, 4)).catch(() => []),
    vitrine.categorias().catch(() => []),
    vitrine.loja().catch(() => null),
  ]);

  const cat = categorias.find((c) => c.id === produto.categoriaId);
  const pai = cat?.categoriaPaiId ? categorias.find((c) => c.id === cat.categoriaPaiId) : undefined;
  const distribuicao = [5, 4, 3, 2, 1].map((n) => ({ n, q: resumo?.distribuicao?.[String(n)] ?? 0 }));
  const baseDist = resumo?.total || produto.totalAvaliacoes || 1;
  const linkAval = (nota: number, ordem: string) => `/produtos/${produto.id}?${nota ? `nota=${nota}&` : ""}${ordem !== "RECENTES" ? `avals=${ordem}&` : ""}`.replace(/[?&]$/, "") + "#avaliacoes";

  // ficha técnica: atributos que variam + dados básicos
  const ficha: [string, string][] = [];
  if (produto.marca) ficha.push(["Marca", produto.marca]);
  ficha.push(["Categoria", produto.categoriaNome]);
  const mapa = new Map<string, Set<string>>();
  for (const v of produto.variantes) for (const a of v.atributos) mapa.set(a.atributoCategoriaNome, (mapa.get(a.atributoCategoriaNome) ?? new Set()).add(a.valor));
  for (const [k, vs] of mapa) ficha.push([k, [...vs].join(", ")]);
  const pesos = produto.variantes.map((v) => v.pesoKg).filter((p): p is number => p !== null);
  if (pesos.length) ficha.push(["Peso", `${Math.min(...pesos).toLocaleString("pt-BR")} kg`]);
  if (produto.variantes.length === 1) ficha.push(["Código (SKU)", produto.variantes[0].sku]);

  const base = await origemPublica();
  const trilha = [
    { nome: "Início", url: `${base}/` },
    { nome: "Produtos", url: `${base}/produtos` },
    ...(pai ? [{ nome: pai.nome, url: `${base}/produtos?categoria=${pai.id}` }] : []),
    { nome: produto.categoriaNome, url: `${base}/produtos?categoria=${produto.categoriaId}` },
    { nome: produto.nome, url: `${base}/produtos/${produto.id}` },
  ];
  const ldTrilha = {
    "@context": "https://schema.org",
    "@type": "BreadcrumbList",
    itemListElement: trilha.map((t, i) => ({ "@type": "ListItem", position: i + 1, name: t.nome, item: t.url })),
  };
  const ld = {
    "@context": "https://schema.org",
    "@type": "Product",
    name: produto.nome,
    description: produto.descricao ?? undefined,
    brand: produto.marca ? { "@type": "Brand", name: produto.marca } : undefined,
    url: `${base}/produtos/${produto.id}`,
    sku: produto.variantes[0]?.sku,
    image: produto.imagens.map((i) => `${base}/imagens/${i}`),
    aggregateRating: produto.notaMedia !== null && produto.totalAvaliacoes > 0 ? { "@type": "AggregateRating", ratingValue: produto.notaMedia, reviewCount: produto.totalAvaliacoes } : undefined,
    offers: produto.precoAPartirDe !== null ? { "@type": "Offer", url: `${base}/produtos/${produto.id}`, priceCurrency: "BRL", price: produto.precoAPartirDe, availability: produto.disponivel ? "https://schema.org/InStock" : "https://schema.org/OutOfStock" } : undefined,
  };

  return (
    <article>
      <script type="application/ld+json" dangerouslySetInnerHTML={{ __html: JSON.stringify(ld).replace(/</g, "\\u003c") }} />
      <script type="application/ld+json" dangerouslySetInnerHTML={{ __html: JSON.stringify(ldTrilha).replace(/</g, "\\u003c") }} />
      <VistoRegistro id={produto.id} />
      <Breadcrumb
        trilha={[
          { nome: "Produtos", href: "/produtos" },
          ...(pai ? [{ nome: pai.nome, href: `/produtos?categoria=${pai.id}` }] : []),
          { nome: produto.categoriaNome, href: `/produtos?categoria=${produto.categoriaId}` },
          { nome: produto.nome },
        ]}
      />
      <div className="produto-topo">
        <Galeria imagens={produto.imagens} nome={produto.nome} />
        <div className="produto-info">
          <div style={{ display: "grid", gap: 8 }}>
            {produto.marca && <span className="marca-p">{produto.marca}</span>}
            <h1>{produto.nome}</h1>
            <a href="#avaliacoes" style={{ width: "fit-content" }}>
              <Estrelas nota={produto.notaMedia} total={produto.totalAvaliacoes} mostrarNota />
            </a>
          </div>
          <CompraProduto grupos={await vitrine.opcoes(produto.id).catch(() => [])} produtoId={produto.id} nome={produto.nome} variantes={produto.variantes} parcelasSemJuros={lojaCfg?.parcelasSemJuros ?? 0} parcelaMinima={lojaCfg?.parcelaMinima ?? 0} />
          <div className="garantias">
            <div><IcEscudo /> Compra protegida do pedido à entrega</div>
            <div><IcCaminhao /> Entrega acompanhada com rastreio</div>
            <div><IcTroca /> Troca em até 7 dias</div>
            <div><IcPix /> Pague com PIX, cartão ou boleto</div>
          </div>
        </div>
      </div>

      <div className="abas">
        {produto.descricao && (
          <section id="descricao" aria-labelledby="desc-t">
            <h2 id="desc-t" style={{ marginBottom: 14 }}>Descrição</h2>
            <p className="descricao">{produto.descricao}</p>
          </section>
        )}
        <section id="ficha" aria-labelledby="ficha-t">
          <h2 id="ficha-t" style={{ marginBottom: 14 }}>Ficha técnica</h2>
          <dl className="ficha">
            {ficha.map(([k, v]) => (
              <div key={k} style={{ display: "contents" }}><dt>{k}</dt><dd>{v}</dd></div>
            ))}
          </dl>
        </section>

        <section id="avaliacoes" aria-labelledby="aval-t">
          <h2 id="aval-t" style={{ marginBottom: 14 }}>Avaliações de quem comprou</h2>
          {produto.notaMedia === null || produto.totalAvaliacoes === 0 ? (
            <div className="vazio">
              <h3>Este produto ainda não tem avaliações</h3>
              <p>Quem comprar poderá avaliar pela página Meus pedidos.</p>
            </div>
          ) : (
            <>
              <div className="aval-resumo">
                <div style={{ display: "grid", gap: 6, justifyItems: "start" }}>
                  <span className="nota">{nota1(produto.notaMedia)}</span>
                  <Estrelas nota={produto.notaMedia} total={produto.totalAvaliacoes} />
                  <span className="suave">{produto.totalAvaliacoes} {produto.totalAvaliacoes === 1 ? "avaliação" : "avaliações"}</span>
                </div>
                <div style={{ display: "grid", gap: 8 }}>
                  {distribuicao.map(({ n, q }) => (
                    <Link key={n} href={linkAval(filtroNota === n ? 0 : n, ordemAval)} className="barra-nota" aria-label={`${n} ★ ${q}: ver avaliações de ${n} estrelas`} aria-current={filtroNota === n || undefined}>
                      <span>{n} ★</span>
                      <span className="trilha"><i style={{ width: `${(q / baseDist) * 100}%` }} /></span>
                      <span>{q}</span>
                    </Link>
                  ))}
                </div>
              </div>
              <div className="linha" style={{ marginBottom: 6 }} role="group" aria-label="Ordenar avaliações">
                <span className="suave">Ordenar:</span>
                {ORDENS_AVAL.map((o) => (
                  <Link key={o.v} href={linkAval(filtroNota, o.v)} className={`chip${ordemAval === o.v ? "" : " neutro"}`} aria-current={ordemAval === o.v || undefined}>{o.r}</Link>
                ))}
                {filtroNota > 0 && <Link href={linkAval(0, ordemAval)} className="chip">{filtroNota} estrelas <i aria-hidden="true">×</i></Link>}
              </div>
              {avaliacoes.length === 0 && <p className="suave">Nenhuma avaliação com esse filtro.</p>}
              {avaliacoes.map((a, i) => (
                <div key={i} className="aval">
                  <div className="linha" style={{ justifyContent: "space-between", maxWidth: "80ch" }}>
                    <strong>{a.autor}</strong>
                    <span className="suave">{new Date(a.data).toLocaleDateString("pt-BR", { timeZone: "America/Sao_Paulo" })}</span>
                  </div>
                  <Estrelas nota={a.nota} total={1} semTotal />
                  {a.comentario && <p>{a.comentario}</p>}
                  {a.resposta && <p className="resp"><strong>Resposta da loja:</strong> {a.resposta}</p>}
                </div>
              ))}
            </>
          )}
        </section>

        {relacionados.length > 0 && (
          <section aria-labelledby="rel-t">
            <h2 id="rel-t" style={{ marginBottom: 18 }}>Produtos relacionados</h2>
            <div className="grade">{relacionados.map((p) => <CartaoProduto key={p.id} p={p} />)}</div>
          </section>
        )}
        {tambem.length > 0 && (
          <section aria-labelledby="tb-t">
            <h2 id="tb-t" style={{ marginBottom: 18 }}>Quem comprou, levou também</h2>
            <div className="grade">{tambem.map((p) => <CartaoProduto key={p.id} p={p} />)}</div>
          </section>
        )}
        <VistosRecentemente excluir={produto.id} />
      </div>
    </article>
  );
}
