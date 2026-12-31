package br.com.cactusdigital.erp.fiscal.sefaz;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Texto do {@code infCpl}, o mesmo no XML e no DANFE. Para ME/EPP e MEI (CRT 1 e 4) leva as expressões obrigatórias da
 * Resolução CGSN 140/2018 (arts. 59 e 60).
 */
public final class InformacoesComplementaresNfe {

    private static final Locale PT_BR = Locale.of("pt", "BR");

    private InformacoesComplementaresNfe() {
    }

    /** {@code null} quando não há nada a informar (o grupo {@code infAdic} não pode sair vazio). */
    public static String montar(String crt, BigDecimal creditoSn, BigDecimal percentualCreditoSn, String chaveReferenciada,
                                Long pedidoId) {
        List<String> frases = new ArrayList<>();
        if ("1".equals(crt) || "4".equals(crt)) {
            frases.add("DOCUMENTO EMITIDO POR ME OU EPP OPTANTE PELO SIMPLES NACIONAL.");
            frases.add("NÃO GERA DIREITO A CRÉDITO FISCAL DE IPI.");
            if (creditoSn != null && creditoSn.signum() > 0 && percentualCreditoSn != null) {
                frases.add("PERMITE O APROVEITAMENTO DO CRÉDITO DE ICMS NO VALOR DE R$ " + decimal(creditoSn)
                        + ", CORRESPONDENTE À ALÍQUOTA DE " + decimal(percentualCreditoSn)
                        + "%, NOS TERMOS DO ART. 23 DA LC 123/2006.");
            }
        }
        if (chaveReferenciada != null && !chaveReferenciada.isBlank()) {
            frases.add("Devolução referente à NF-e de chave " + chaveReferenciada + ".");
        }
        if (pedidoId != null) {
            frases.add("Pedido da loja virtual #" + pedidoId + ".");
        }
        return frases.isEmpty() ? null : String.join(" ", frases);
    }

    private static String decimal(BigDecimal valor) {
        NumberFormat formato = NumberFormat.getNumberInstance(PT_BR);
        formato.setMinimumFractionDigits(2);
        formato.setMaximumFractionDigits(2);
        formato.setRoundingMode(RoundingMode.HALF_UP);
        return formato.format(valor);
    }
}
