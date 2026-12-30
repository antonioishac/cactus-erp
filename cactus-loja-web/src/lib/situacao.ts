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

/** Rótulo do pedido considerando a etapa de preparo do delivery, quando a loja informa. */
export function rotuloSituacao(situacao: string, etapa?: string | null, retirada = false, naEntrega = false): string {
  // pagamento na entrega fica "PAGO" no servidor ao confirmar, mas o dinheiro ainda não entrou
  if (naEntrega && situacao === "PAGO" && !etapa) return "Confirmado";
  const preparando = situacao === "PAGO" || situacao === "EM_SEPARACAO";
  if (preparando && etapa === "EM_PREPARO") return "Em preparo";
  if (preparando && etapa === "PRONTO") return retirada ? "Pronto para retirada" : "Pronto";
  if (situacao === "EM_SEPARACAO" && etapa === "SAIU_PARA_ENTREGA") return "Saiu para entrega";
  return SITUACAO[situacao] ?? situacao;
}
