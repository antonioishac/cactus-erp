// Contrato de pagamento do loja-virtual-service (Checkout v2). Credencial = token do pedido (cookie httpOnly).
export interface PagamentoResposta {
  id: number;
  pedidoId: number;
  formaPagamento: "PIX" | "BOLETO" | "CARTAO_CREDITO" | string;
  valor: number;
  situacao: "PENDENTE" | "EM_ANALISE" | "APROVADO" | "RECUSADO" | "EXPIRADO" | "CANCELADO" | "REEMBOLSADO";
  situacaoPedido: string;
  expiraEm: string | null;
  motivoRecusa: string | null;
  pix?: { copiaECola: string; qrCodePngUrl?: string } | null;
  boleto?: { linhaDigitavel: string; codigoBarras: string; vencimento: string } | null;
  cartao?: { bandeira: string; finalCartao: string; parcelas: number; valorParcela: number; valorJuros: number } | null;
}

export interface OpcaoParcela {
  parcelas: number;
  valorParcela: number;
  total: number;
  juros: number;
  semJuros: boolean;
}

export interface Parcelamento {
  totalPedido: number;
  opcoes: OpcaoParcela[];
}
