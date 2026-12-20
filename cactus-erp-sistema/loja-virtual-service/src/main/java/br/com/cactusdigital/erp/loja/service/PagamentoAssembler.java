package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.loja.dto.PagamentoResponse;
import br.com.cactusdigital.erp.loja.entity.FormaPagamentoLoja;
import br.com.cactusdigital.erp.loja.entity.PagamentoPedido;
import br.com.cactusdigital.erp.loja.entity.SituacaoPedido;
import br.com.cactusdigital.erp.loja.pagamento.boleto.BoletoBancario;
import br.com.cactusdigital.erp.loja.pagamento.qr.QrCode;
import br.com.cactusdigital.erp.loja.pagamento.qr.QrCodeRenderer;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.ZoneId;
import org.springframework.stereotype.Component;

/** Monta o {@link PagamentoResponse} do Checkout v2: QR Code do PIX gerado aqui, código de barras do boleto derivado da linha. */
@Component
public class PagamentoAssembler {

    private static final ZoneId BRASIL = ZoneId.of("America/Sao_Paulo");

    /** @param tokenCarrinho usado para montar a URL do PNG do QR; {@code null} (visão do lojista) deixa a URL vazia */
    public PagamentoResponse montar(PagamentoPedido p, SituacaoPedido situacaoPedido, String tokenCarrinho) {
        PagamentoResponse.Pix pix = null;
        PagamentoResponse.Boleto boleto = null;
        PagamentoResponse.Cartao cartao = null;
        if (p.getFormaPagamento() == FormaPagamentoLoja.PIX && p.getCodigoPagamento() != null) {
            String svg = null;
            try {
                svg = QrCodeRenderer.svg(QrCode.codificar(p.getCodigoPagamento()));
            } catch (IllegalArgumentException semQr) {
                // código maior que o QR suporta (gateway real com URL longa): o copia-e-cola continua valendo
            }
            pix = new PagamentoResponse.Pix(p.getCodigoPagamento(), svg,
                    tokenCarrinho == null ? null : "/api/v1/carrinhos/" + tokenCarrinho + "/pagamento/qrcode.png");
        } else if (p.getFormaPagamento() == FormaPagamentoLoja.BOLETO && p.getCodigoPagamento() != null) {
            String barras = p.getCodigoPagamento().replaceAll("[\\s.]", "").length() == 47
                    ? BoletoBancario.codigoBarrasDe(p.getCodigoPagamento()) : null;
            boleto = new PagamentoResponse.Boleto(p.getCodigoPagamento(), barras,
                    p.getExpiraEm() == null ? null : p.getExpiraEm().atZone(BRASIL).toLocalDate());
        } else if (p.getFormaPagamento() == FormaPagamentoLoja.CARTAO_CREDITO) {
            BigDecimal parcela = p.getValor().divide(BigDecimal.valueOf(Math.max(p.getParcelas(), 1)), 2, RoundingMode.HALF_UP);
            cartao = new PagamentoResponse.Cartao(p.getCartaoBandeira(), p.getCartaoFinal(), p.getParcelas(), parcela,
                    p.getValorJuros());
        }
        return new PagamentoResponse(p.getId(), p.getPedidoId(), p.getGateway(), p.getReferenciaExterna(), p.getFormaPagamento(),
                p.getValor(), p.getSituacao(), p.getCodigoPagamento(), p.getExpiraEm(), situacaoPedido, p.getMotivoRecusa(),
                p.getValorReembolsado(), pix, boleto, cartao);
    }
}
