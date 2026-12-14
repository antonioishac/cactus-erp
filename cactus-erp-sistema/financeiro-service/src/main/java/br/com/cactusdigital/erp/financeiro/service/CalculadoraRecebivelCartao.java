package br.com.cactusdigital.erp.financeiro.service;

import br.com.cactusdigital.erp.common.text.Moeda;
import br.com.cactusdigital.erp.financeiro.entity.ModalidadeRecebivel;
import br.com.cactusdigital.erp.financeiro.exception.FinanceiroErrorCode;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Cálculo puro (sem I/O) das parcelas de um recebível: valor bruto, taxa de adquirência, líquido e vencimento.
 *
 * <ul>
 *   <li>Dinheiro: {@link BigDecimal}, escala 2, {@link RoundingMode#HALF_UP}. A diferença de centavos (do rateio do
 *   valor e da taxa) cai sempre na <b>última</b> parcela, então a soma das parcelas fecha exatamente com o total.</li>
 *   <li>Vencimento: crédito = venda + passo × n (passo = {@code prazoDias}, padrão 30); débito = venda + prazo
 *   (padrão 1, D+1); PIX = venda + prazo (padrão 0, D+0).</li>
 *   <li>Só crédito parcela; débito e PIX são sempre 1 parcela, mesmo que o PDV mande {@code parcelas} maior.</li>
 * </ul>
 */
@Component
public class CalculadoraRecebivelCartao {

    static final int MAX_PARCELAS = 99;
    private static final BigDecimal CEM = new BigDecimal("100");

    public record ParcelaCalculada(int numero, LocalDate vencimento, BigDecimal bruto, BigDecimal taxa, BigDecimal liquido) {
    }

    public List<ParcelaCalculada> calcular(ModalidadeRecebivel modalidade, BigDecimal valor, Integer parcelasInformadas,
            LocalDate dataVenda, BigDecimal percentualTaxa, Integer prazoDias) {
        BigDecimal total = valor.setScale(2, RoundingMode.HALF_UP);
        int n = modalidade == ModalidadeRecebivel.CREDITO && parcelasInformadas != null ? parcelasInformadas : 1;
        if (n < 1 || n > MAX_PARCELAS || total.signum() <= 0 || total.compareTo(new BigDecimal("0.01").multiply(BigDecimal.valueOf(n))) < 0) {
            throw new BusinessException(FinanceiroErrorCode.RECEBIVEL_PARCELAMENTO_INVALIDO,
                    "Parcelamento inválido: " + n + " parcela(s) para " + Moeda.reais(total));
        }
        BigDecimal pct = percentualTaxa == null ? BigDecimal.ZERO : percentualTaxa;
        BigDecimal taxaTotal = total.multiply(pct).divide(CEM, 2, RoundingMode.HALF_UP);
        BigDecimal base = total.divide(BigDecimal.valueOf(n), 2, RoundingMode.HALF_UP);

        List<ParcelaCalculada> parcelas = new ArrayList<>(n);
        BigDecimal brutoAcumulado = BigDecimal.ZERO;
        BigDecimal taxaAcumulada = BigDecimal.ZERO;
        for (int i = 1; i <= n; i++) {
            boolean ultima = i == n;
            BigDecimal bruto = ultima ? total.subtract(brutoAcumulado) : base;
            BigDecimal taxa = ultima ? taxaTotal.subtract(taxaAcumulada) : bruto.multiply(pct).divide(CEM, 2, RoundingMode.HALF_UP);
            brutoAcumulado = brutoAcumulado.add(bruto);
            taxaAcumulada = taxaAcumulada.add(taxa);
            parcelas.add(new ParcelaCalculada(i, vencimento(modalidade, dataVenda, prazoDias, i), bruto, taxa, bruto.subtract(taxa)));
        }
        return parcelas;
    }

    private LocalDate vencimento(ModalidadeRecebivel modalidade, LocalDate dataVenda, Integer prazoDias, int parcela) {
        return switch (modalidade) {
            case CREDITO -> dataVenda.plusDays((long) (prazoDias != null ? prazoDias : 30) * parcela);
            case DEBITO -> dataVenda.plusDays(prazoDias != null ? prazoDias : 1);
            case PIX -> dataVenda.plusDays(prazoDias != null ? prazoDias : 0);
        };
    }
}
