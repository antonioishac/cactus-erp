package br.com.cactusdigital.erp.loja.dto;

import br.com.cactusdigital.erp.loja.entity.FormaPagamentoLoja;
import br.com.cactusdigital.erp.loja.entity.SituacaoPagamento;
import br.com.cactusdigital.erp.loja.entity.SituacaoPedido;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Pagamento do pedido no Checkout v2. {@code pix}, {@code boleto} e {@code cartao} vêm preenchidos conforme a forma;
 * {@code codigoPagamento} continua devolvendo o copia-e-cola / linha digitável (compatível com a v1).
 */
public record PagamentoResponse(
        Long id,
        Long pedidoId,
        String gateway,
        String referenciaExterna,
        FormaPagamentoLoja formaPagamento,
        BigDecimal valor,
        SituacaoPagamento situacao,
        String codigoPagamento,
        Instant expiraEm,
        SituacaoPedido situacaoPedido,
        String motivoRecusa,
        BigDecimal valorReembolsado,
        Pix pix,
        Boleto boleto,
        Cartao cartao) {

    /** PIX: {@code copiaECola} é o BR Code; {@code qrCodeSvg} é o desenho pronto; {@code qrCodePngUrl} serve para {@code <img>}. */
    public record Pix(String copiaECola, String qrCodeSvg, String qrCodePngUrl) {
    }

    public record Boleto(String linhaDigitavel, String codigoBarras, LocalDate vencimento) {
    }

    public record Cartao(String bandeira, String finalCartao, int parcelas, BigDecimal valorParcela, BigDecimal valorJuros) {
    }
}
