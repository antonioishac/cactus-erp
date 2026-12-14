import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { adicionar } from "@/lib/acoes";
import { ApiError, moeda, vitrine } from "@/lib/api";

interface Props {
  params: Promise<{ id: string }>;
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
      openGraph: { title: produto.nome, description, images },
    };
  } catch {
    return {};
  }
}

const estrelas = (nota: number) => "★".repeat(Math.round(nota)) + "☆".repeat(5 - Math.round(nota));

export default async function ProdutoPage({ params }: Props) {
  const { id } = await params;
  const produtoId = Number(id);
  if (!Number.isInteger(produtoId)) notFound();

  let produto;
  try {
    produto = await vitrine.produto(produtoId);
  } catch (e) {
    if (e instanceof ApiError && e.status === 404) notFound();
    throw e;
  }

  const avaliacoes = produto.totalAvaliacoes > 0 ? (await vitrine.avaliacoes(produto.id)).conteudo : [];

  return (
    <article className="detalhe">
      <Link href="/" className="suave">← Voltar</Link>
      <h1>{produto.nome}</h1>
      <span className="suave">{[produto.marca, produto.categoriaNome].filter(Boolean).join(" · ")}</span>
      {produto.notaMedia !== null && (
        <a href="#avaliacoes" className="suave">
          {estrelas(produto.notaMedia)} {produto.notaMedia.toFixed(1).replace(".", ",")} ({produto.totalAvaliacoes})
        </a>
      )}
      {produto.imagens.length > 0 && (
        <div className="galeria">
          {produto.imagens.map((imagem, i) => (
            <a key={imagem} href={`/imagens/${imagem}`} target="_blank" rel="noreferrer">
              <img src={`/imagens/${imagem}`} alt={`${produto.nome} — foto ${i + 1}`} className="foto" />
            </a>
          ))}
        </div>
      )}
      {produto.descricao && <p>{produto.descricao}</p>}

      <h2>Opções</h2>
      <div className="variantes">
        {produto.variantes.map((v) => (
          <div key={v.id} className="variante">
            <span>
              {v.sku}
              {v.atributos.length > 0 && (
                <span className="suave"> — {v.atributos.map((a) => `${a.atributoCategoriaNome}: ${a.valor}`).join(", ")}</span>
              )}
            </span>
            <span className="preco">
              {v.precoPromocional !== null && <span className="riscado">{moeda(v.precoVenda)}</span>}
              {moeda(v.precoPromocional ?? v.precoVenda)}
            </span>
            {v.disponivel ? (
              <form action={adicionar} className="linha">
                <input type="hidden" name="produtoId" value={produto.id} />
                <input type="hidden" name="varianteId" value={v.id} />
                <input type="number" name="quantidade" min={1} defaultValue={1} className="qtd" aria-label={`Quantidade de ${v.sku}`} />
                <button type="submit">Adicionar ao carrinho</button>
              </form>
            ) : (
              <span className="esgotado">Indisponível</span>
            )}
          </div>
        ))}
      </div>
      {avaliacoes.length > 0 && (
        <>
          <h2 id="avaliacoes">Avaliações de quem comprou</h2>
          <div className="variantes">
            {avaliacoes.map((a, i) => (
              <div key={i} className="variante">
                <span>
                  <strong>{a.autor}</strong> <span aria-label={`Nota ${a.nota} de 5`}>{estrelas(a.nota)}</span>
                  {a.comentario && (
                    <>
                      <br />
                      {a.comentario}
                    </>
                  )}
                  {a.resposta && (
                    <>
                      <br />
                      <span className="suave">Resposta da loja: {a.resposta}</span>
                    </>
                  )}
                </span>
              </div>
            ))}
          </div>
        </>
      )}
    </article>
  );
}
