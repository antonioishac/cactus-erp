import { ImagemLoja } from "@/components/ImagemLoja";
import Link from "next/link";
import { adicionar } from "@/lib/acoes";
import type { Produto } from "@/lib/api";
import { moeda, precoDe, textoParcelas, variantesDisponiveis } from "@/lib/produto-util";
import { Estrelas } from "@/components/Estrelas";
import { FavoritoBotao } from "@/components/FavoritoBotao";
import { IcCarrinho, IcImagem } from "@/components/Icones";

/** Vista pura (sem busca de dados): serve a Server e a Client Components. Quem tem a loja passa `parcelasSemJuros`. */
export function CartaoProdutoVista({ p, prioridade = false, parcelasSemJuros = 0, parcelaMinima = 0, nivel = 3 }: { p: Produto; prioridade?: boolean; parcelasSemJuros?: number; parcelaMinima?: number; nivel?: 2 | 3 }) {
  const Titulo = nivel === 2 ? "h2" : "h3";
  const { atual, de, desconto } = precoDe(p);
  const parcelado = atual !== null && parcelasSemJuros > 0 ? textoParcelas(atual, parcelasSemJuros, parcelaMinima) : null;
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
          <ImagemLoja
            src={`/imagens/${p.imagemPrincipalId ?? p.imagens[0]}`}
            alt=""
            className="foto"
            priority={prioridade}
            sizes="(max-width: 640px) 50vw, (max-width: 1100px) 33vw, 290px"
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
        <Titulo><Link href={`/produtos/${p.id}`}>{p.nome}</Link></Titulo>
        <Estrelas nota={p.notaMedia} total={p.totalAvaliacoes} />
        <div className="preco-bloco">
          {de && <span className="de"><span className="so-leitor">De </span>{moeda(de)}</span>}
          {atual !== null && <span className="por"><span className="so-leitor">Por </span>{moeda(atual)}</span>}
          {parcelado && p.disponivel && <span className="parcela">ou {parcelado}</span>}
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
