package br.com.cactusdigital.erp.loja.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * @param freteGratisAcima limite da loja; null quando não há frete grátis
 * @param faltaParaFreteGratis quanto falta no subtotal para atingir o limite; 0 quando já atingiu; null sem limite
 */
public record CotacaoFreteVitrineResponse(
        String cep, BigDecimal subtotal, BigDecimal freteGratisAcima, BigDecimal faltaParaFreteGratis, List<Opcao> opcoes) {

    /**
     * {@code valorOriginal} é o do provedor; {@code valor} já com o frete grátis aplicado.
     * {@code gratisPorCupom}: verdadeiro só quando o cupom FRETE_GRATIS foi o motivo do frete grátis; falso para
     * frete grátis por valor mínimo e para retirada.
     */
    public record Opcao(String servico, String nome, BigDecimal valor, BigDecimal valorOriginal, int prazoDias, boolean gratis,
            boolean gratisPorCupom) {
    }
}
