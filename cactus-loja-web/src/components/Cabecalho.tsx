import Link from "next/link";
import { Suspense } from "react";
import type { Categoria, Loja, Personalizacao } from "@/lib/api";
import type { Carrinho } from "@/lib/carrinho";
import { BuscaTopo } from "@/components/BuscaTopo";
import { CarrinhoGaveta } from "@/components/CarrinhoGaveta";
import { FavoritosLink } from "@/components/FavoritosLink";
import { IcCaminhao, IcCartao, IcEscudo, IcUsuario } from "@/components/Icones";
import { MenuMobile } from "@/components/MenuMobile";
import { TemaBotao } from "@/components/TemaBotao";

export function Cabecalho({ loja, categorias, carrinho, pers }: { loja: Loja; categorias: Categoria[]; carrinho: Carrinho | null; pers: Personalizacao | null }) {
  const raiz = categorias.filter((c) => c.categoriaPaiId === null);
  const itens = (carrinho?.itens ?? []).map((i) => ({
    id: i.id,
    nome: i.nomeProduto,
    sku: i.skuVariante,
    quantidade: i.quantidade,
    precoUnitario: i.precoUnitario,
    valorTotal: i.valorTotal,
  }));
  return (
    <>
      <a href="#conteudo" className="pular">Ir para o conteúdo</a>
      <div className="faixa-topo">
        <div className="miolo">
          {pers?.textoAnuncio ? (
            <span>{pers.textoAnuncio}</span>
          ) : (
            <>
              <span><IcCaminhao width={16} height={16} /> Entrega para todo o Brasil com rastreio</span>
              <span className="so-desk"><IcCartao width={16} height={16} /> PIX, cartão e boleto</span>
              <span className="so-desk"><IcEscudo width={16} height={16} /> Compra 100% segura</span>
            </>
          )}
        </div>
      </div>
      <header className="topo">
        <div className="miolo">
          <MenuMobile nome={loja.nome} categorias={raiz} />
          <Link href="/" className="marca" aria-label={`${loja.nome} — página inicial`}>
            {loja.logo ? (
              <img src={`/logo?v=${encodeURIComponent(loja.logo)}`} alt={loja.nome} className="logo" />
            ) : (
              <>
                <span className="monograma" aria-hidden="true">{loja.nome.charAt(0).toUpperCase()}</span>
                <span>{loja.nome}</span>
              </>
            )}
          </Link>
          <BuscaTopo />
          <div className="acoes-topo">
            <Link href="/meus-pedidos" className="conta" aria-label="Minha conta e pedidos">
              <IcUsuario />
              <span>Entrar</span>
            </Link>
            <FavoritosLink />
            <TemaBotao />
            <Suspense fallback={null}>
              <CarrinhoGaveta itens={itens} />
            </Suspense>
          </div>
        </div>
        {raiz.length > 0 && (
          <nav className="nav-cats" aria-label="Categorias">
            <div className="miolo">
              <Link href="/produtos">Todos</Link>
              <Link href="/produtos?promocao=1">Ofertas</Link>
              {raiz.slice(0, 12).map((c) => (
                <Link key={c.id} href={`/produtos?categoria=${c.id}`}>{c.nome}</Link>
              ))}
            </div>
          </nav>
        )}
      </header>
    </>
  );
}
