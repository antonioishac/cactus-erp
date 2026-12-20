import Link from "next/link";
import { redirect } from "next/navigation";
import { BannerHero } from "@/components/BannerHero";
import { CartaoProduto } from "@/components/CartaoProduto";
import { IcCaminhao, IcCartao, IcEscudo, IcEtiqueta, IcPacote, IcTroca } from "@/components/Icones";
import { VistosRecentemente } from "@/components/ProdutosSalvos";
import { ApiError, OpcoesProdutos, Produto, Promocao, vitrine } from "@/lib/api";
import { moeda } from "@/lib/produto-util";

interface Props {
  searchParams: Promise<Record<string, string | string[] | undefined>>;
}

const faixa = (opcoes: OpcoesProdutos): Promise<Produto[]> =>
  vitrine.produtos({ ...opcoes, tamanho: 8, disponiveis: true }).then((r) => r.conteudo).catch(() => []);

function textoPromocao(p: Promocao) {
  const valor = p.tipo === "PERCENTUAL" ? `${p.valor.toLocaleString("pt-BR")}% OFF` : `${moeda(p.valor)} OFF`;
  const onde = p.escopoNome ? ` em ${p.escopoNome}` : "";
  const minimo = p.valorMinimo ? ` acima de ${moeda(p.valorMinimo)}` : "";
  return { valor, detalhe: `${onde}${minimo}`.trim() || "no pedido todo", ate: p.validoAte ? p.validoAte.split("-").reverse().join("/") : null };
}

export default async function Home({ searchParams }: Props) {
  // Links antigos (/?busca=…, /?categoria=…) seguem funcionando: vão para a listagem.
  const q = await searchParams;
  if (Object.keys(q).length > 0) {
    const s = new URLSearchParams();
    for (const [k, v] of Object.entries(q)) for (const i of [v].flat()) if (i) s.append(k, i);
    redirect(`/produtos?${s}`);
  }

  let loja, categorias;
  try {
    [loja, categorias] = await Promise.all([vitrine.loja(), vitrine.categorias()]);
  } catch (e) {
    if (e instanceof ApiError && e.status === 404) {
      return (
        <div className="vazio">
          <h1>Esta loja não está disponível</h1>
          <p>Confira o endereço digitado ou volte mais tarde.</p>
        </div>
      );
    }
    throw e;
  }
  const [banners, pers, promocoes, destaque, vendidos, ofertas, novidades, avaliados] = await Promise.all([
    vitrine.banners().catch(() => []),
    vitrine.personalizacao().catch(() => null),
    vitrine.promocoes().catch(() => []),
    faixa({}),
    faixa({ ordem: "MAIS_VENDIDOS" }),
    faixa({ ordem: "MAIOR_DESCONTO", emPromocao: true }),
    faixa({ ordem: "LANCAMENTOS" }),
    faixa({ ordem: "MELHOR_AVALIADOS" }),
  ]);

  const herois = banners.filter((b) => b.posicao === "HERO");
  const faixasBanner = banners.filter((b) => b.posicao === "FAIXA");
  const raiz = categorias.filter((c) => c.categoriaPaiId === null);
  const principal = promocoes[0] ? textoPromocao(promocoes[0]) : null;
  const secundarias = promocoes.slice(1, 3).map(textoPromocao);

  // Faixas sem produtos (ou repetidas da vitrine toda) não aparecem: nada de seção vazia.
  const faixas = [
    { id: "vendidos", titulo: "Mais vendidos", itens: vendidos, ver: "/produtos?ordem=MAIS_VENDIDOS" },
    { id: "ofertas", titulo: "Ofertas imperdíveis", itens: ofertas, ver: "/produtos?promocao=1" },
    { id: "novidades", titulo: "Novidades", itens: novidades, ver: "/produtos?ordem=LANCAMENTOS" },
    { id: "avaliados", titulo: "Mais bem avaliados", itens: avaliados.filter((p) => (p.notaMedia ?? 0) >= 4), ver: "/produtos?ordem=MELHOR_AVALIADOS&nota=4" },
  ].filter((f) => f.itens.length > 0);

  return (
    <>
      <section className="hero" aria-label="Destaques">
        {herois.length > 0 ? (
          <><h1 className="so-leitor">{loja.nome}</h1><BannerHero banners={herois} /></>
        ) : (
          <div className="hero-principal">
          <span className="kicker">{principal ? "Oferta ativa" : `Bem-vindo à ${loja.nome}`}</span>
          <h1>{principal ? `${principal.valor} ${principal.detalhe !== "no pedido todo" ? principal.detalhe : "em toda a loja"}` : "Tudo o que você procura, com entrega rápida e segura"}</h1>
          <p>
            {principal
              ? `Desconto aplicado automaticamente no checkout${principal.ate ? `, válido até ${principal.ate}` : ""}.`
              : (pers?.slogan ?? "Pague com PIX, cartão ou boleto e acompanhe seu pedido até a porta de casa.")}
          </p>
          <Link href={principal ? "/produtos?promocao=1" : "/produtos"} className="botao grande">{principal ? "Aproveitar ofertas" : "Ver todos os produtos"}</Link>
          </div>
        )}
        <div className="hero-lado">
          {secundarias.length > 0 ? (
            secundarias.map((s, i) => (
              <Link key={i} href="/produtos?promocao=1" className="banner-mini">
                <span className="ic"><IcEtiqueta /></span>
                <strong>{s.valor} {s.detalhe}</strong>
                <span className="suave">{s.ate ? `Até ${s.ate}` : "Aplicado automaticamente"}</span>
              </Link>
            ))
          ) : (
            <>
              <Link href="/produtos?frete=1" className="banner-mini">
                <span className="ic"><IcCaminhao /></span>
                <strong>Produtos com frete grátis</strong>
                <span className="suave">Veja o que chega sem custo de envio</span>
              </Link>
              <Link href="/produtos?ordem=LANCAMENTOS" className="banner-mini">
                <span className="ic"><IcPacote /></span>
                <strong>Acabou de chegar</strong>
                <span className="suave">Confira as novidades da semana</span>
              </Link>
            </>
          )}
        </div>
      </section>

      {faixasBanner.length > 0 && (
        <section className="faixas-banner" aria-label="Campanhas">
          {faixasBanner.map((b) => {
            const conteudo = (
              <>
                {b.temImagem && <img src={`/banner/${b.id}?v=${encodeURIComponent(b.versaoImagem ?? "")}`} alt="" loading="lazy" decoding="async" />}
                <strong>{b.titulo}</strong>
                {b.subtitulo && <span>{b.subtitulo}</span>}
                {b.textoBotao && <span style={{ fontWeight: 700, textDecoration: "underline" }}>{b.textoBotao} →</span>}
              </>
            );
            return b.link && /^https?:\/\//i.test(b.link) ? (
              <a key={b.id} href={b.link} className="faixa-card" rel="noreferrer">{conteudo}</a>
            ) : (
              <Link key={b.id} href={b.link ?? "/produtos"} className="faixa-card">{conteudo}</Link>
            );
          })}
        </section>
      )}

      <section className="confianca" aria-label="Vantagens">
        <div><IcCaminhao /><p><strong>Entrega para todo o Brasil</strong><span>Rastreio do pedido até a porta</span></p></div>
        <div><IcCartao /><p><strong>PIX, cartão ou boleto</strong><span>Parcele no cartão</span></p></div>
        <div><IcEscudo /><p><strong>Compra segura</strong><span>Dados protegidos e criptografados</span></p></div>
        <div><IcTroca /><p><strong>Troca facilitada</strong><span>7 dias após o recebimento</span></p></div>
      </section>

      {raiz.length > 0 && (
        <section className="secao" aria-labelledby="cats-t">
          <div className="secao-cab"><h2 id="cats-t">Compre por categoria</h2><Link href="/produtos">Ver tudo →</Link></div>
          <div className="cats-destaque">
            {raiz.slice(0, 12).map((c) => (
              <Link key={c.id} href={`/produtos?categoria=${c.id}`} className="cat-card">
                <span className="ic"><IcEtiqueta /></span>
                {c.nome}
              </Link>
            ))}
          </div>
        </section>
      )}

      {faixas.map((f) => (
        <section key={f.id} className="secao" aria-labelledby={`${f.id}-t`}>
          <div className="secao-cab"><h2 id={`${f.id}-t`}>{f.titulo}</h2><Link href={f.ver}>Ver todos →</Link></div>
          <div className="trilho">
            {f.itens.map((p) => <CartaoProduto key={p.id} p={p} />)}
          </div>
        </section>
      ))}

      {faixas.length === 0 && destaque.length > 0 && (
        <section className="secao" aria-labelledby="dest-t">
          <div className="secao-cab"><h2 id="dest-t">Destaques</h2><Link href="/produtos">Ver todos →</Link></div>
          <div className="grade">{destaque.map((p) => <CartaoProduto key={p.id} p={p} />)}</div>
        </section>
      )}

      {faixas.length === 0 && destaque.length === 0 && (
        <div className="vazio">
          <h2>Estamos preparando a vitrine</h2>
          <p>Em breve, novos produtos por aqui.</p>
        </div>
      )}

      <VistosRecentemente />
    </>
  );
}
