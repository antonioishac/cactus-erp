import Link from "next/link";
import { notFound } from "next/navigation";
import { adicionar } from "@/lib/acoes";
import { ApiError, moeda, vitrine } from "@/lib/api";

interface Props {
  params: Promise<{ id: string }>;
}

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

  return (
    <article className="detalhe">
      <Link href="/" className="suave">← Voltar</Link>
      <h1>{produto.nome}</h1>
      <span className="suave">{[produto.marca, produto.categoriaNome].filter(Boolean).join(" · ")}</span>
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
    </article>
  );
}
