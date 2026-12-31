package br.com.cactusdigital.erp.compras.service;

import br.com.cactusdigital.erp.compras.entity.IndicadorPagamentoNfe;
import br.com.cactusdigital.erp.compras.entity.PedidoCompra;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.regex.Pattern;

/**
 * Leva para o pedido o que o fornecedor vencedor informou em texto livre na cotação: "30/60/90" vira as parcelas
 * (só quando o intervalo é regular) e "10 dias" vira a previsão de entrega. O texto das condições sempre vai na
 * observação, para nada se perder quando o formato não é reconhecido.
 */
final class CondicaoCotada {

    private static final Pattern VENCIMENTOS =
            Pattern.compile("\\s*(\\d{1,3}(?:\\s*/\\s*\\d{1,3})*)\\s*(?:dias|dd)?\\s*", Pattern.CASE_INSENSITIVE);
    private static final Pattern PRAZO = Pattern.compile("\\s*(\\d{1,3})\\s*(?:dias?)?\\s*", Pattern.CASE_INSENSITIVE);

    private CondicaoCotada() {
    }

    static void aplicar(PedidoCompra pedido, String condicoes, String prazoEntrega) {
        LocalDate base = pedido.getDataPedido() != null ? pedido.getDataPedido() : LocalDate.now();
        if (prazoEntrega != null) {
            var dias = PRAZO.matcher(prazoEntrega);
            if (dias.matches()) {
                pedido.setDataPrevistaEntrega(base.plusDays(Integer.parseInt(dias.group(1))));
            } else if (prazoEntrega.matches("\\d{4}-\\d{2}-\\d{2}")) {
                pedido.setDataPrevistaEntrega(LocalDate.parse(prazoEntrega));
            }
        }
        if (condicoes == null || condicoes.isBlank()) {
            return;
        }
        pedido.setObservacao("Condições cotadas: " + condicoes.trim());
        var vencimentos = VENCIMENTOS.matcher(condicoes);
        if (!vencimentos.matches()) {
            return;
        }
        int[] dias = Arrays.stream(vencimentos.group(1).split("/")).mapToInt(d -> Integer.parseInt(d.trim())).toArray();
        int intervalo = dias.length > 1 ? dias[1] - dias[0] : 30;
        for (int i = 1; i < dias.length; i++) {
            if (intervalo <= 0 || dias[i] - dias[i - 1] != intervalo) {
                return; // intervalo irregular: o comprador define as parcelas
            }
        }
        pedido.setIndicadorPagamento(dias.length == 1 && dias[0] == 0 ? IndicadorPagamentoNfe.A_VISTA
                : IndicadorPagamentoNfe.A_PRAZO);
        pedido.setQuantidadeParcelas(dias.length);
        pedido.setDiaPrimeiroVencimento(dias[0]);
        pedido.setIntervaloEntreParcelas(intervalo);
    }
}
