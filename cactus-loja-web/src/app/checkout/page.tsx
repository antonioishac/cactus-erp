import { redirect } from "next/navigation";
import { finalizar } from "@/lib/acoes";
import { moeda } from "@/lib/api";
import { ErroApi, OpcaoFrete, carrinhoAtual, chamar, rascunho } from "@/lib/carrinho";

interface Props {
  searchParams: Promise<{ cep?: string }>;
}

export const metadata = { title: "Finalizar compra", robots: { index: false } };

export default async function CheckoutPage({ searchParams }: Props) {
  const carrinho = await carrinhoAtual();
  if (!carrinho || carrinho.itens.length === 0) redirect("/carrinho");

  const cep = ((await searchParams).cep ?? "").replace(/\D/g, "");
  let opcoes: OpcaoFrete[] = [];
  let erroFrete = "";
  if (cep) {
    try {
      opcoes = await chamar<OpcaoFrete[]>("GET", `/carrinhos/${carrinho.token}/frete?cep=${cep}`);
    } catch (e) {
      if (!(e instanceof ErroApi)) throw e;
      erroFrete = e.message;
    }
  }
  const digitado = await rascunho();
  const forma = digitado.formaPagamento || "PIX";
  const subtotal = carrinho.itens.reduce((s, i) => s + i.valorTotal, 0);

  return (
    <div className="detalhe">
      <h1>Finalizar compra</h1>
      <p className="suave">
        {carrinho.itens.length} item(ns) · subtotal <strong>{moeda(subtotal)}</strong>
      </p>

      <form action="/checkout" className="linha">
        <label htmlFor="cep">CEP de entrega</label>
        <input id="cep" name="cep" defaultValue={cep} inputMode="numeric" maxLength={9} required />
        <button type="submit">Calcular frete</button>
      </form>
      {erroFrete && <p className="esgotado">{erroFrete}</p>}

      {opcoes.length > 0 && (
        <form action={finalizar} className="formulario">
          <input type="hidden" name="cep" value={cep} />

          <fieldset>
            <legend>Entrega</legend>
            {opcoes.map((o) => (
              <label key={o.servico} className="opcao">
                <input type="radio" name="servicoFrete" value={o.servico} defaultChecked={digitado.servicoFrete === o.servico} required />
                <span>
                  {o.nome}
                  {o.prazoDias > 0 && <span className="suave"> · {o.prazoDias} dia(s)</span>}
                </span>
                <span className="preco">{o.valor === 0 ? "Grátis" : moeda(o.valor)}</span>
              </label>
            ))}
          </fieldset>

          <fieldset>
            <legend>Seus dados</legend>
            <label>Nome<input name="nome" defaultValue={digitado.nome} required maxLength={120} autoComplete="name" /></label>
            <label>E-mail<input name="email" defaultValue={digitado.email} type="email" required maxLength={120} autoComplete="email" /></label>
            <label>CPF<input name="cpf" defaultValue={digitado.cpf} inputMode="numeric" maxLength={14} /></label>
            <label>Telefone<input name="telefone" defaultValue={digitado.telefone} maxLength={20} autoComplete="tel" /></label>
          </fieldset>

          <fieldset>
            <legend>Endereço (dispensado na retirada)</legend>
            <label>Rua<input name="logradouro" defaultValue={digitado.logradouro} maxLength={150} autoComplete="address-line1" /></label>
            <label>Número<input name="numero" defaultValue={digitado.numero} maxLength={20} /></label>
            <label>Complemento<input name="complemento" defaultValue={digitado.complemento} maxLength={60} autoComplete="address-line2" /></label>
            <label>Bairro<input name="bairro" defaultValue={digitado.bairro} maxLength={80} /></label>
            <label>Cidade<input name="municipio" defaultValue={digitado.municipio} maxLength={80} autoComplete="address-level2" /></label>
            <label>UF<input name="uf" defaultValue={digitado.uf} maxLength={2} autoComplete="address-level1" /></label>
          </fieldset>

          <fieldset>
            <legend>Pagamento</legend>
            <label className="opcao"><input type="radio" name="formaPagamento" value="PIX" defaultChecked={forma === "PIX"} /> PIX</label>
            <label className="opcao"><input type="radio" name="formaPagamento" value="BOLETO" defaultChecked={forma === "BOLETO"} /> Boleto</label>
            <label className="opcao"><input type="radio" name="formaPagamento" value="CARTAO_CREDITO" defaultChecked={forma === "CARTAO_CREDITO"} /> Cartão de crédito</label>
            <label>Cupom de desconto<input name="cupom" defaultValue={digitado.cupom} maxLength={30} /></label>
          </fieldset>

          <button type="submit">Confirmar pedido</button>
        </form>
      )}
    </div>
  );
}
