package br.com.cactusdigital.erp.agentes.cobranca;

import br.com.cactusdigital.erp.agentes.caixa.FinanceiroClient.TituloReceber;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Quem cobrar primeiro (sem IA): junta os títulos vencidos por cliente e ordena pelo que mais pesa — valor em atraso
 * multiplicado por uma carga de dias. O modelo só redige a mensagem; a ordem é conta, não opinião.
 */
public final class PriorizadorCobranca {

    private PriorizadorCobranca() {
    }

    public record DevedorEmAtraso(Long clienteId, int titulos, BigDecimal valorAtualizado, int maiorAtrasoDias, double pontuacao) {
    }

    public static List<DevedorEmAtraso> priorizar(List<TituloReceber> titulos, int limite) {
        Map<Long, List<TituloReceber>> porCliente = new LinkedHashMap<>();
        for (TituloReceber t : titulos) {
            boolean emAberto = "ABERTA".equals(t.situacao()) || "PARCIAL".equals(t.situacao());
            if (emAberto && t.vencido() && t.clienteId() != null && t.valorAtualizado() != null && t.valorAtualizado().signum() > 0) {
                porCliente.computeIfAbsent(t.clienteId(), k -> new java.util.ArrayList<>()).add(t);
            }
        }
        return porCliente.entrySet().stream().map(e -> {
            BigDecimal total = e.getValue().stream().map(TituloReceber::valorAtualizado).reduce(BigDecimal.ZERO, BigDecimal::add);
            int maior = e.getValue().stream().mapToInt(t -> t.diasAtraso() == null ? 0 : t.diasAtraso()).max().orElse(0);
            // atraso longo pesa, mas com teto (acima de 90 dias o valor passa a mandar)
            double pontuacao = total.doubleValue() * (1 + Math.min(maior, 90) / 30.0);
            return new DevedorEmAtraso(e.getKey(), e.getValue().size(), total, maior, pontuacao);
        }).sorted(Comparator.comparingDouble(DevedorEmAtraso::pontuacao).reversed()).limit(limite).toList();
    }
}
