export const SITUACAO: Record<string, string> = {
  AGUARDANDO_PAGAMENTO: "Aguardando pagamento",
  PAGO: "Pagamento confirmado",
  EM_SEPARACAO: "Em separação",
  ENVIADO: "Enviado",
  ENTREGUE: "Entregue",
  CANCELADO: "Cancelado",
  DEVOLVIDO: "Devolvido",
};

/** Evento que a tela de pagamento dispara quando a cobrança muda (o cabeçalho do pedido, fora dela, escuta). */
export const EVENTO_PAGAMENTO = "loja:pagamento-situacao";

/** Situação a exibir: pagamento aprovado antes de o servidor reenviar a página já vale como "PAGO". */
export function situacaoExibida(situacaoPedido: string, situacaoPagamento?: string | null): string {
  return situacaoPedido === "AGUARDANDO_PAGAMENTO" && situacaoPagamento === "APROVADO" ? "PAGO" : situacaoPedido;
}
