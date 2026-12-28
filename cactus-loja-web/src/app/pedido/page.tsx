import Link from "next/link";
import { AtualizarPedido } from "@/components/AtualizarPedido";
import { Breadcrumb } from "@/components/Breadcrumb";
import { IcPacote } from "@/components/Icones";
import { PagamentoPedido } from "@/components/PagamentoPedido";
import { moeda } from "@/lib/api";
import { Acompanhamento, COOKIE_PEDIDO, ErroApi, chamar, lerCookie } from "@/lib/carrinho";
import type { PagamentoResposta } from "@/lib/pagamento";
import { SituacaoPedido } from "@/components/SituacaoPedido";

export const metadata = { title: "Meu pedido", robots: { index: false } };

const NOME_FRETE: Record<string, string> = { RETIRADA_NA_LOJA: "Retirada na loja", ECONOMICO: "Econômico", PADRAO: "Padrão", EXPRESSO: "Expresso", ENTREGA_BAIRRO: "Entrega no bairro" };
const PASSOS = ["AGUARDANDO_PAGAMENTO", "PAGO", "EM_SEPARACAO", "ENVIADO", "ENTREGUE"];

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
      <>
        <Breadcrumb trilha={[{ nome: "Meu pedido" }]} />
        <div className="vazio">
          <span className="ilustra"><IcPacote /></span>
          <h1 style={{ fontSize: "1.5rem" }}>Nenhum pedido recente neste navegador</h1>
          <p>Para ver pedidos antigos, entre com o e-mail da compra.</p>
          <div className="linha" style={{ justifyContent: "center" }}>
            <Link href="/meus-pedidos" className="botao">Meus pedidos</Link>
            <Link href="/produtos" className="botao sec">Ver produtos</Link>
          </div>
        </div>
      </>
    );
  }

  // GET não cria nem altera nada; quem inicia a cobrança é o checkout ou o botão da tela de pagamento.
  let pagamento: PagamentoResposta | null = null;
  if (pedido.situacao === "AGUARDANDO_PAGAMENTO") {
    try {
      pagamento = await chamar<PagamentoResposta>("GET", `/carrinhos/${encodeURIComponent(token)}/pagamento`);
    } catch (e) {
      if (!(e instanceof ErroApi)) throw e;
    }
  }
  const naEntrega = pedido.formaPagamento === "DINHEIRO" || pedido.formaPagamento === "MAQUININHA";
  const passo = PASSOS.indexOf(pedido.situacao);
  const cancelado = pedido.situacao === "CANCELADO" || pedido.situacao === "DEVOLVIDO";

  return (
    <>
      <Breadcrumb trilha={[{ nome: "Meu pedido" }]} />
      <div className="duas-col">
        <div style={{ display: "grid", gap: 18 }}>
          <div>
            <h1>Pedido #{pedido.pedidoId}</h1>
            <p className="suave">
              Situação: <SituacaoPedido situacao={pedido.situacao} pagamento={pagamento?.situacao} etapa={pedido.etapa} naEntrega={naEntrega} retirada={pedido.servicoFrete === "RETIRADA_NA_LOJA"} />. Enviamos as atualizações para o seu e-mail.
            </p>
            {!cancelado && pedido.situacao !== "ENTREGUE" && (
              <>
                {pedido.tempoEstimadoMin != null && <p>Tempo estimado: <strong>{pedido.tempoEstimadoMin} min</strong></p>}
                <AtualizarPedido />
              </>
            )}
          </div>

          {naEntrega && !cancelado && pedido.situacao !== "ENTREGUE" && (
            <p className="aviso">Pagamento na entrega: {pedido.formaPagamento === "DINHEIRO" ? "dinheiro" : "cartão na maquininha"}
              {pedido.trocoPara ? ` (troco para ${moeda(pedido.trocoPara)})` : ""}.</p>
          )}

          {!cancelado && pedido.entregadorNome && (
            <p className="aviso">Entregador: {pedido.entregadorNome}.{pedido.codigoEntrega ? ` Informe o código ${pedido.codigoEntrega} ao receber.` : ""}</p>
          )}

          {!cancelado && (
            <ol className="etapas" aria-label="Andamento do pedido">
              {["Pedido feito", naEntrega ? "Confirmado" : "Pago", "Separação", "Enviado", "Entregue"].map((n, i) => (
                <li key={n} className={i < Math.max(passo, 0) ? "feita" : i === Math.max(passo, 0) ? "atual" : ""}>
                  <span className="num">{i + 1}</span>
                  <span className="rot">{n}</span>
                </li>
              ))}
            </ol>
          )}

          {pedido.situacao === "AGUARDANDO_PAGAMENTO" && (
            <PagamentoPedido inicial={pagamento} total={pedido.valorTotal} formaEscolhida={pagamento?.formaPagamento ?? (await lerCookie("formapag")) ?? ""} demo={process.env.LOJA_PAGAMENTO_DEMO === "1"} />
          )}

          {(pedido.codigoRastreio || (pedido.prazoFreteDias ?? 0) > 0) && (
            <div className="caixa">
              <h2 style={{ fontSize: "1.1rem" }}>Entrega</h2>
              {pedido.prazoFreteDias != null && pedido.prazoFreteDias > 0 && <p className="suave">Prazo estimado: até {pedido.prazoFreteDias} dia(s) útil(eis) após a postagem.</p>}
              {pedido.codigoRastreio && <p>Rastreio{pedido.transportadora ? ` (${pedido.transportadora})` : ""}: <code>{pedido.codigoRastreio}</code></p>}
            </div>
          )}
        </div>

        <aside className="resumo" aria-label="Resumo">
          <div className="caixa">
            <h2 style={{ fontSize: "1.15rem" }}>Resumo</h2>
            <dl>
              {pedido.servicoFrete && <div><dt>Entrega</dt><dd>{NOME_FRETE[pedido.servicoFrete] ?? pedido.servicoFrete}</dd></div>}
              <div className="tot"><dt>Total</dt><dd>{moeda(pedido.valorTotal)}</dd></div>
            </dl>
            <Link href="/meus-pedidos" className="botao sec bloco">Ver todos os meus pedidos</Link>
            <Link href="/produtos" className="suave" style={{ textAlign: "center", textDecoration: "underline" }}>Continuar comprando</Link>
          </div>
        </aside>
      </div>
    </>
  );
}
