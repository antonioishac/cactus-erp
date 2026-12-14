import Link from "next/link";
import { moeda } from "@/lib/api";
import { Acompanhamento, COOKIE_PEDIDO, ErroApi, Pagamento, chamar, lerCookie } from "@/lib/carrinho";

const SITUACAO: Record<string, string> = {
  AGUARDANDO_PAGAMENTO: "Aguardando pagamento",
  PAGO: "Pagamento confirmado",
  EM_SEPARACAO: "Em separação",
  ENVIADO: "Enviado",
  ENTREGUE: "Entregue",
  CANCELADO: "Cancelado",
};

export const metadata = { title: "Meu pedido", robots: { index: false } };

export default async function PedidoPage() {
  const token = await lerCookie(COOKIE_PEDIDO);
  let pedido: Acompanhamento | null = null;
  if (token) {
    try {
      pedido = await chamar<Acompanhamento>("GET", `/carrinhos/${encodeURIComponent(token)}/acompanhamento`);
    } catch (e) {
      if (!(e instanceof ErroApi && e.status === 404)) throw e;
    }
  }
  if (!token || !pedido) {
    return (
      <div className="vazio">
        <p>Nenhum pedido recente neste navegador.</p>
        <Link href="/" className="botao">Ver produtos</Link>
      </div>
    );
  }

  // A cobrança é idempotente no backend: recarregar a página devolve a mesma.
  let pagamento: Pagamento | null = null;
  let erroPagamento = "";
  if (pedido.situacao === "AGUARDANDO_PAGAMENTO") {
    try {
      pagamento = await chamar<Pagamento>("POST", `/carrinhos/${encodeURIComponent(token)}/pagamento`);
    } catch (e) {
      if (!(e instanceof ErroApi)) throw e;
      erroPagamento = e.message;
    }
  }

  return (
    <div className="detalhe">
      <h1>Pedido #{pedido.pedidoId}</h1>
      <p>
        Situação: <strong>{SITUACAO[pedido.situacao] ?? pedido.situacao}</strong>
      </p>
      <p className="preco">Total: {moeda(pedido.valorTotal)}</p>

      {pagamento?.codigoPagamento && (
        <div>
          <p>Código para pagamento:</p>
          <code className="codigo">{pagamento.codigoPagamento}</code>
        </div>
      )}
      {erroPagamento && <p className="esgotado">{erroPagamento}</p>}

      {pedido.prazoFreteDias != null && pedido.prazoFreteDias > 0 && (
        <p className="suave">Prazo de entrega: {pedido.prazoFreteDias} dia(s)</p>
      )}
      {pedido.codigoRastreio && (
        <p>
          Rastreio{pedido.transportadora ? ` (${pedido.transportadora})` : ""}: <code>{pedido.codigoRastreio}</code>
        </p>
      )}
      <p className="suave">Enviamos as atualizações para o seu e-mail.</p>
      <Link href="/pedido" className="suave">Atualizar situação</Link>
    </div>
  );
}
