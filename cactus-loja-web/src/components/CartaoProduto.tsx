import Link from "next/link";
import { adicionar } from "@/lib/acoes";
import type { Produto } from "@/lib/api";
import { PARCELAS_SEM_JUROS, moeda, precoDe, variantesDisponiveis } from "@/lib/produto-util";
import { Estrelas } from "@/components/Estrelas";
import { FavoritoBotao } from "@/components/FavoritoBotao";
import { IcCarrinho, IcImagem } from "@/components/Icones";

export function CartaoProduto({ p, prioridade = false }: { p: Produto; prioridade?: boolean }) {
  const { atual, de, desconto } = precoDe(p);
  const disp = variantesDisponiveis(p);
  const unica = disp.length === 1 ? disp[0] : null;
  return (
    <article className={`cartao${p.disponivel ? "" : " indisp"}`}>
      <div className="foto-wrap">
        <div className="selos">
          {!p.disponivel && <span className="selo esgot">Esgotado</span>}
          {p.disponivel && desconto > 0 && <span className="selo promo">-{desconto}%</span>}
          {p.disponivel && p.freteGratis && <span className="selo frete">Frete grátis</span>}
          {p.disponivel && p.novo && desconto === 0 && <span className="selo novo">Novo</span>}
        </div>
        {p.imagens.length > 0 ? (
          <img
            src={`/imagens/${p.imagemPrincipalId ?? p.imagens[0]}`}
            alt=""
            className="foto"
            loading={prioridade ? "eager" : "lazy"}
            decoding="async"
            width={400}
            height={400}
          />
        ) : (
          <div className="foto-vazia" aria-hidden="true"><IcImagem /></div>
        )}
      </div>
      <FavoritoBotao id={p.id} nome={p.nome} />
      <div className="info">
        {p.marca && <span className="marca-p">{p.marca}</span>}
        <h3><Link href={`/produtos/${p.id}`}>{p.nome}</Link></h3>
        <Estrelas nota={p.notaMedia} total={p.totalAvaliacoes} />
        <div className="preco-bloco">
          {de && <span className="de"><span className="so-leitor">De </span>{moeda(de)}</span>}
          {atual !== null && <span className="por"><span className="so-leitor">Por </span>{moeda(atual)}</span>}
          {atual !== null && p.disponivel && <span className="parcela">ou {PARCELAS_SEM_JUROS}x de {moeda(atual / PARCELAS_SEM_JUROS)} sem juros</span>}
        </div>
      </div>
      <div className="acao">
        {!p.disponivel ? (
          <Link href={`/produtos/${p.id}`} className="botao sec">Ver produto</Link>
        ) : unica ? (
          <form action={adicionar}>
            <input type="hidden" name="produtoId" value={p.id} />
            <input type="hidden" name="varianteId" value={unica.id} />
            <input type="hidden" name="destino" value="mini" />
            <button type="submit"><IcCarrinho width={18} height={18} /> Adicionar ao carrinho</button>
          </form>
        ) : (
          <Link href={`/produtos/${p.id}`} className="botao">Escolher opções</Link>
        )}
      </div>
    </article>
  );
}

export function EsqueletoCartoes({ n = 8 }: { n?: number }) {
  return (
    <div className="grade" aria-busy="true" aria-label="Carregando produtos">
      {Array.from({ length: n }, (_, i) => (
        <div key={i} className="esq-card"><div className="esq f" /><div className="esq t" style={{ width: "70%" }} /><div className="esq t" style={{ width: "40%" }} /></div>
      ))}
    </div>
  );
}
