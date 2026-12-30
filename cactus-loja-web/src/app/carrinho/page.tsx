import Link from "next/link";
import { Breadcrumb } from "@/components/Breadcrumb";
import { CartaoProduto } from "@/components/CartaoProdutoLoja";
import { FreteCep } from "@/components/FreteCep";
import { IcCarrinho, IcEscudo } from "@/components/Icones";
import { alterarItem, guardarCupom, salvarContato } from "@/lib/acoes";
import { carrinhoAtual, rascunho } from "@/lib/carrinho";
import { vitrine } from "@/lib/api";
import { detalheItem, moeda, textoParcelas } from "@/lib/produto-util";

export const metadata = { title: "Carrinho", robots: { index: false } };

export default async function CarrinhoPage() {
  const lojaCfg = await vitrine.loja().catch(() => null);
  const carrinho = await carrinhoAtual();

  if (!carrinho || carrinho.itens.length === 0) {
    return (
      <>
        <Breadcrumb trilha={[{ nome: "Carrinho" }]} />
        <div className="vazio">
          <span className="ilustra"><IcCarrinho /></span>
          <h1 style={{ fontSize: "1.5rem" }}>Seu carrinho está vazio</h1>
          <p>Explore a vitrine e adicione o que gostar. Seus itens ficam guardados aqui.</p>
          <Link href="/produtos" className="botao grande">Ver produtos</Link>
        </div>
      </>
    );
  }

  const { cupom } = await rascunho();
  const sugestoes = await vitrine.levaTambem(carrinho.itens.map((i) => i.varianteProdutoLojaId)).catch(() => []);
  // O total vem da soma dos itens: o valorTotal do carrinho só é consolidado no pedido.
  const subtotal = carrinho.itens.reduce((s, i) => s + i.valorTotal, 0);
  const combo = carrinho.descontoCombos ?? 0;
  const unidades = carrinho.itens.reduce((s, i) => s + i.quantidade, 0);

  return (
    <>
      <Breadcrumb trilha={[{ nome: "Carrinho" }]} />
      <h1 style={{ marginBottom: 20 }}>Carrinho <span className="suave" style={{ fontSize: "1rem", fontWeight: 500 }}>({unidades} {unidades === 1 ? "item" : "itens"})</span></h1>
      <div className="duas-col">
        <section aria-label="Itens do carrinho" className="caixa" style={{ padding: "0 20px" }}>
          {carrinho.itens.map((item) => (
            <form key={item.id} action={alterarItem} className="item-carrinho">
              <input type="hidden" name="itemId" value={item.id} />
              <span className="thumb" aria-hidden="true">{item.nomeProduto.charAt(0).toUpperCase()}</span>
              <div style={{ display: "grid", gap: 6, minWidth: 0 }}>
                <strong>{item.nomeProduto}</strong>
                {detalheItem(item) && <span className="suave">{detalheItem(item)}</span>}
                <span className="suave">Código {item.skuVariante} · {moeda(item.precoUnitario)} cada</span>
                <div className="linha">
                  <div className="stepper" role="group" aria-label={`Quantidade de ${item.nomeProduto}`}>
                    <button type="submit" name="quantidade" value={item.quantidade - 1} aria-label="Diminuir quantidade">−</button>
                    <input value={item.quantidade} readOnly aria-label="Quantidade" />
                    <button type="submit" name="quantidade" value={item.quantidade + 1} aria-label="Aumentar quantidade">+</button>
                  </div>
                  <button type="submit" name="quantidade" value={0} className="nu suave" style={{ textDecoration: "underline", cursor: "pointer" }}>Remover</button>
                </div>
              </div>
              <div className="fim" style={{ textAlign: "right" }}><strong style={{ fontSize: "1.1rem" }}>{moeda(item.valorTotal)}</strong></div>
            </form>
          ))}
          <div style={{ padding: "16px 0" }}>
            <Link href="/produtos" className="suave" style={{ textDecoration: "underline" }}>← Continuar comprando</Link>
          </div>
        </section>

        <aside className="resumo" aria-label="Resumo do pedido">
          <div className="caixa">
            <h2 style={{ fontSize: "1.15rem" }}>Resumo do pedido</h2>
            <dl>
              <div><dt>Subtotal ({unidades} {unidades === 1 ? "item" : "itens"})</dt><dd>{moeda(subtotal)}</dd></div>
              <div><dt>Frete</dt><dd className="suave">calculado abaixo</dd></div>
              {combo > 0 && <div><dt>{carrinho.combos?.join(", ")}</dt><dd>-{moeda(combo)}</dd></div>}
              <div className="tot"><dt>Total</dt><dd>{moeda(subtotal - combo)}</dd></div>
            </dl>
            <p className="suave">{lojaCfg && textoParcelas(subtotal - combo, lojaCfg.parcelasSemJuros, lojaCfg.parcelaMinima) ? `No cartão: ${textoParcelas(subtotal - combo, lojaCfg.parcelasSemJuros, lojaCfg.parcelaMinima)}. ` : ""}Também aceitamos PIX e boleto.</p>
            {lojaCfg?.aberta === false ? (
              <button type="button" className="botao grande bloco" disabled>Loja fechada agora</button>
            ) : subtotal < (lojaCfg?.entrega?.pedidoMinimo ?? 0) ? (
                <>
                  <p className="erro-campo" role="status">Pedido mínimo de {moeda(lojaCfg!.entrega!.pedidoMinimo!)}: faltam {moeda(lojaCfg!.entrega!.pedidoMinimo! - subtotal)}.</p>
                  <button type="button" className="botao grande bloco" disabled>Finalizar compra</button>
                </>
              ) : <Link href="/checkout" className="botao grande bloco">Finalizar compra</Link>}
            <p className="suave" style={{ display: "flex", gap: 8, alignItems: "center" }}><IcEscudo width={18} height={18} /> Pagamento protegido. Você revisa tudo antes de confirmar.</p>
          </div>

          <form action={guardarCupom} className="caixa">
            <label htmlFor="cupom" style={{ fontWeight: 650 }}>Cupom de desconto</label>
            <div className="cupom-form">
              <input id="cupom" name="cupom" defaultValue={cupom} maxLength={30} placeholder="Digite o código" autoComplete="off" />
              <button type="submit" className="botao sec">Aplicar</button>
            </div>
            {cupom && <p className="suave">Cupom <strong>{cupom}</strong> guardado; é conferido ao confirmar o pedido.</p>}
          </form>

          {lojaCfg?.entrega?.somenteBairro && lojaCfg.entrega.bairros.length > 0 ? (
            <div className="caixa">
              <strong>Taxa de entrega por bairro</strong>
              <dl>{lojaCfg.entrega.bairros.map((b) => <div key={b.bairro}><dt>{b.bairro}</dt><dd>{b.taxa === 0 ? "Grátis" : moeda(b.taxa)}</dd></div>)}</dl>
            </div>
          ) : <FreteCep base="/api/frete?cep=" cupom={cupom} />}

          <form action={salvarContato} className="caixa">
            <label htmlFor="email" style={{ fontWeight: 650 }}>Quer terminar depois?</label>
            <div className="cupom-form">
              <input id="email" name="email" type="email" required maxLength={120} placeholder="seu@email.com" autoComplete="email" style={{ textTransform: "none" }} />
              <button type="submit" className="botao sec">Salvar</button>
            </div>
            <small className="suave">Usamos o e-mail só para guardar seu carrinho e enviar, no máximo, um lembrete sobre ele, com link para descadastrar. Sem lista de ofertas.</small>
          </form>
        </aside>
      </div>
      {sugestoes.length > 0 && (
        <section aria-labelledby="leve-t" style={{ marginTop: 36 }}>
          <h2 id="leve-t" style={{ marginBottom: 18 }}>Leve também</h2>
          <div className="grade">{sugestoes.map((p) => <CartaoProduto key={p.id} p={p} />)}</div>
        </section>
      )}
    </>
  );
}
