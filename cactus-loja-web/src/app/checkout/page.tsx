import { redirect } from "next/navigation";
import { Breadcrumb } from "@/components/Breadcrumb";
import { CheckoutFluxo } from "@/components/CheckoutFluxo";
import { COOKIE_CONTA, ErroApi, carrinhoAtual, chamar, lerCookie, rascunho } from "@/lib/carrinho";
import { programaFidelidade, saldoFidelidade } from "@/lib/fidelidade";
import { vitrine, type Cotacao, type OpcaoCotacao } from "@/lib/api";
import { detalheItem } from "@/lib/produto-util";
import { cupomNormalizado } from "@/lib/frete-cupom";
import { subdominio } from "@/lib/loja-do-host";

interface Props {
  searchParams: Promise<{ cep?: string }>;
}

export const metadata = { title: "Finalizar compra", robots: { index: false } };

export default async function CheckoutPage({ searchParams }: Props) {
  const carrinho = await carrinhoAtual();
  if (!carrinho || carrinho.itens.length === 0) redirect("/carrinho");

  const cep = ((await searchParams).cep ?? "").replace(/\D/g, "");
  const cupomInicial = cupomNormalizado((await rascunho()).cupom);
  let opcoes: OpcaoCotacao[] = [];
  let erroFrete = "";
  if (cep) {
    try {
      opcoes = (await chamar<Cotacao>("POST", `/vitrine/${await subdominio()}/frete/cotacao`, { cep, itens: carrinho.itens.map((i) => ({ varianteId: i.varianteProdutoLojaId, quantidade: i.quantidade })), ...(cupomInicial ? { cupom: cupomInicial } : {}) })).opcoes;
    } catch (e) {
      if (!(e instanceof ErroApi)) throw e;
      erroFrete = e.message;
    }
  }
  const digitado = await rascunho();
  const loja = await vitrine.loja().catch(() => null);
  const aberta = loja?.aberta !== false;
  const subtotal = carrinho.itens.reduce((s, i) => s + i.valorTotal, 0);

  const sessao = await lerCookie(COOKIE_CONTA);
  const programa = await programaFidelidade();
  const credito = sessao ? (await saldoFidelidade(sessao))?.credito ?? 0 : 0;

  return (
    <>
      <Breadcrumb trilha={[{ nome: "Carrinho", href: "/carrinho" }, { nome: "Finalizar compra" }]} />
      <noscript>
        <form action="/checkout" className="caixa linha" style={{ marginBottom: 16 }}>
          <label htmlFor="cep-simples">CEP de entrega</label>
          <input id="cep-simples" name="cep" defaultValue={cep} inputMode="numeric" maxLength={9} required />
          <button type="submit" className="botao sec">Calcular frete</button>
        </form>
      </noscript>
      <CheckoutFluxo
        fechada={!aberta}
        entrega={loja?.entrega}
        naEntrega={loja?.pagamentoNaEntrega}
        itens={carrinho.itens.map((i) => ({ id: i.id, detalhe: detalheItem(i), nome: i.nomeProduto, sku: i.skuVariante, quantidade: i.quantidade, valorTotal: i.valorTotal }))}
        subtotal={subtotal}
        combo={carrinho.descontoCombos ?? 0}
        digitado={digitado}
        cepInicial={cep}
        opcoesIniciais={opcoes}
        erroFrete={erroFrete}
        credito={credito}
        indicacao={programa?.indicacaoAtivo}
      />
    </>
  );
}
