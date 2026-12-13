package br.com.cactuserp.pdv.service.tef;

import br.com.cactuserp.pdv.entity.TipoTransacaoTef;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Regra de parcelamento do crédito no TEF: máximo de parcelas e valor mínimo por parcela, ambos configuráveis
 * ({@code cactus.pdv.tef.parcelas.maximo}, {@code cactus.pdv.tef.parcelas.valor-minimo}). Débito e PIX são sempre à vista.
 *
 * <p>O contrato {@link ClienteTef.Solicitacao} só carrega o número de parcelas — não distingue parcelado loja de
 * parcelado emissor. A escolha da modalidade, quando o provedor exigir, é do PIN pad/provedor.
 */
@Component
public class TefParcelamentoPolicy {

    private final int maximo;
    private final BigDecimal valorMinimoParcela;

    @Autowired
    public TefParcelamentoPolicy(@Value("${cactus.pdv.tef.parcelas.maximo:12}") int maximo,
                                 @Value("${cactus.pdv.tef.parcelas.valor-minimo:5.00}") BigDecimal valorMinimoParcela) {
        this.maximo = Math.max(1, maximo);
        this.valorMinimoParcela = valorMinimoParcela == null || valorMinimoParcela.signum() < 0
                ? BigDecimal.ZERO : valorMinimoParcela;
    }

    public static TefParcelamentoPolicy padrao() {
        return new TefParcelamentoPolicy(12, new BigDecimal("5.00"));
    }

    public int maximo() {
        return maximo;
    }

    public BigDecimal valorMinimoParcela() {
        return valorMinimoParcela;
    }

    /** Quantidades de parcelas permitidas para o valor (sempre inclui 1). */
    public List<Integer> opcoes(BigDecimal valor) {
        List<Integer> opcoes = new ArrayList<>();
        opcoes.add(1);
        if (valor == null) {
            return opcoes;
        }
        for (int n = 2; n <= maximo; n++) {
            if (valor.compareTo(valorMinimoParcela.multiply(BigDecimal.valueOf(n))) >= 0) {
                opcoes.add(n);
            }
        }
        return opcoes;
    }

    /** Valor aproximado de cada parcela (arredondado para baixo; a diferença fica na última, como as adquirentes fazem). */
    public static BigDecimal valorParcela(BigDecimal valor, int parcelas) {
        return valor.divide(BigDecimal.valueOf(Math.max(1, parcelas)), 2, java.math.RoundingMode.DOWN);
    }

    /** @throws TefException se o parcelamento não é permitido para a modalidade/valor */
    public void validar(TipoTransacaoTef tipo, BigDecimal valor, int parcelas) {
        if (parcelas < 1) {
            throw new TefException("Número de parcelas inválido: " + parcelas + ".");
        }
        if (parcelas == 1) {
            return;
        }
        if (tipo != TipoTransacaoTef.CREDITO) {
            throw new TefException("Parcelamento só é permitido no crédito.");
        }
        if (parcelas > maximo) {
            throw new TefException("Máximo de " + maximo + " parcelas.");
        }
        if (valor == null || valor.compareTo(valorMinimoParcela.multiply(BigDecimal.valueOf(parcelas))) < 0) {
            throw new TefException("Parcela mínima de R$ " + valorMinimoParcela.toPlainString() + ": " + parcelas
                    + "x não é permitido para este valor.");
        }
    }
}
