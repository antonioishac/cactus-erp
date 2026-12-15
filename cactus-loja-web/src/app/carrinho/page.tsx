import Link from "next/link";
import { alterarItem, salvarContato } from "@/lib/acoes";
import { moeda } from "@/lib/api";
import { carrinhoAtual } from "@/lib/carrinho";

export const metadata = { title: "Carrinho", robots: { index: false } };

export default async function CarrinhoPage() {
  const carrinho = await carrinhoAtual();

  if (!carrinho || carrinho.itens.length === 0) {
    return (
      <div className="vazio">
        <p>Seu carrinho está vazio.</p>
        <Link href="/" className="botao">Ver produtos</Link>
      </div>
    );
  }

  return (
    <div className="detalhe">
      <h1>Carrinho</h1>
      <div className="variantes">
        {carrinho.itens.map((item) => (
          <div key={item.id} className="variante">
            <span>
              {item.nomeProduto} <span className="suave">{item.skuVariante}</span>
              <br />
              <span className="suave">{moeda(item.precoUnitario)} cada</span>
            </span>
            <form action={alterarItem} className="linha">
              <input type="hidden" name="itemId" value={item.id} />
              <input type="number" name="quantidade" min={0} defaultValue={item.quantidade} className="qtd" aria-label={`Quantidade de ${item.nomeProduto}`} />
              <button type="submit">Atualizar</button>
            </form>
            <form action={alterarItem}>
              <input type="hidden" name="itemId" value={item.id} />
              <input type="hidden" name="quantidade" value={0} />
              <button type="submit" className="discreto">Remover</button>
            </form>
            <span className="preco">{moeda(item.valorTotal)}</span>
          </div>
        ))}
      </div>
      {/* O total vem da soma dos itens: o valorTotal do carrinho só é consolidado no pedido. */}
      <p className="preco total">Subtotal: {moeda(carrinho.itens.reduce((s, i) => s + i.valorTotal, 0))}</p>
      <div className="linha">
        <Link href="/">Continuar comprando</Link>
        <Link href="/checkout" className="botao">Finalizar compra</Link>
      </div>

      <form action={salvarContato} className="linha">
        <label htmlFor="email" className="suave">Quer terminar depois? Informe seu e-mail:</label>
        <input id="email" name="email" type="email" required maxLength={120} />
        <button type="submit" className="discreto">Salvar carrinho</button>
        <small className="suave">
          Usamos o e-mail só para guardar seu carrinho e enviar, no máximo, um lembrete sobre ele. Sem lista de ofertas.
        </small>
      </form>
    </div>
  );
}
