package br.com.cactusdigital.erp.vendas.client;

import br.com.cactusdigital.erp.vendas.entity.VendaPdvPagamento;
import java.math.BigDecimal;

/**
 * Um pagamento de cartão/PIX que vira recebível. {@code tefTransacaoId} nulo (PDV sem TEF) é aceito: o financeiro
 * deriva a chave de idempotência do registro da venda + {@code ordem}.
 */
public record RecebivelPdvPagamentoClientRequest(
        int ordem,
        String codigoPagamentoNfce,
        BigDecimal valor,
        String tefTransacaoId,
        String bandeira,
        String adquirente,
        String nsu,
        String autorizacao,
        Integer parcelas) {

    /** tPag 03 (crédito), 04 (débito) e 17 (PIX) geram recebível; dinheiro, fiado e demais, não. */
    public static boolean geraRecebivel(String codigoPagamentoNfce) {
        return VendaPdvPagamento.TPAG_CREDITO.equals(codigoPagamentoNfce)
                || VendaPdvPagamento.TPAG_DEBITO.equals(codigoPagamentoNfce)
                || VendaPdvPagamento.TPAG_PIX.equals(codigoPagamentoNfce);
    }

    public static RecebivelPdvPagamentoClientRequest de(VendaPdvPagamento p, int ordem) {
        return new RecebivelPdvPagamentoClientRequest(ordem, p.getCodigoPagamentoNfce(), p.getValor(), p.getTefTransacaoId(),
                p.getBandeira(), p.getRede(), p.getNsu(), p.getAutorizacao(), p.getParcelas());
    }
}
