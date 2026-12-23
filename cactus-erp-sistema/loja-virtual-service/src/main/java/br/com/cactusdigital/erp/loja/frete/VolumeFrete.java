package br.com.cactusdigital.erp.loja.frete;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Pacote a ser despachado: peso real (kg), dimensões (cm, inteiras) e valor declarado. */
public record VolumeFrete(BigDecimal pesoKg, int comprimentoCm, int larguraCm, int alturaCm, BigDecimal valorDeclarado) {

    /** Fator de cubagem rodoviária/Correios: 6000 cm³ por kg. */
    public static final int FATOR_CUBAGEM = 6000;

    public BigDecimal pesoCubadoKg() {
        return BigDecimal.valueOf((long) comprimentoCm * larguraCm * alturaCm)
                .divide(BigDecimal.valueOf(FATOR_CUBAGEM), 3, RoundingMode.HALF_UP);
    }

    /** O maior entre o peso real e o cubado — é o que as transportadoras cobram. */
    public BigDecimal pesoCobravelKg() {
        return pesoKg.max(pesoCubadoKg());
    }
}
