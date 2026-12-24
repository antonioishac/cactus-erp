package br.com.cactusdigital.erp.producao.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.producao.exception.ProducaoErrorCode;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Fator entre a unidade escrita na ficha e a unidade de estoque do insumo. Unidade errada distorce todo o custo. */
@Component
public class ConversorUnidade {

    private record Medida(String grandeza, BigDecimal base) {
    }

    private static final Map<String, Medida> PADRAO = Map.ofEntries(
            massa("MG", "0.000001"), massa("G", "0.001"), massa("GR", "0.001"), massa("KG", "1"), massa("T", "1000"),
            volume("ML", "0.001"), volume("L", "1"), volume("LT", "1"), volume("M3", "1000"),
            comprimento("MM", "0.001"), comprimento("CM", "0.01"), comprimento("M", "1"), comprimento("MT", "1"));

    private static Map.Entry<String, Medida> massa(String sigla, String base) {
        return Map.entry(sigla, new Medida("MASSA", new BigDecimal(base)));
    }

    private static Map.Entry<String, Medida> volume(String sigla, String base) {
        return Map.entry(sigla, new Medida("VOLUME", new BigDecimal(base)));
    }

    private static Map.Entry<String, Medida> comprimento(String sigla, String base) {
        return Map.entry(sigla, new Medida("COMPRIMENTO", new BigDecimal(base)));
    }

    public BigDecimal fator(String unidadeFicha, String unidadeEstoque, BigDecimal informado) {
        String de = unidadeFicha.trim().toUpperCase();
        String para = unidadeEstoque.trim().toUpperCase();
        BigDecimal padrao = null;
        if (de.equals(para)) {
            padrao = BigDecimal.ONE;
        } else {
            Medida origem = PADRAO.get(de);
            Medida destino = PADRAO.get(para);
            if (origem != null && destino != null && origem.grandeza().equals(destino.grandeza())) {
                padrao = origem.base().divide(destino.base(), MathContext.DECIMAL64);
            }
        }
        if (padrao == null) {
            if (informado == null) {
                throw new BusinessException(ProducaoErrorCode.UNIDADE_SEM_CONVERSAO,
                        "Informe quantos " + para + " equivalem a 1 " + de);
            }
            return informado;
        }
        if (informado != null && informado.compareTo(padrao) != 0) {
            throw new BusinessException(ProducaoErrorCode.UNIDADE_FATOR_INCOMPATIVEL,
                    "1 " + de + " = " + padrao.stripTrailingZeros().toPlainString() + " " + para);
        }
        return padrao;
    }
}
