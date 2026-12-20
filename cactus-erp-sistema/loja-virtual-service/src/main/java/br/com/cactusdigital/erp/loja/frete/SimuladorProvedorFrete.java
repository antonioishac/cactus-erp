package br.com.cactusdigital.erp.loja.frete;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Cotação fictícia e determinística para desenvolvimento/testes: ECONOMICO = 15,00 + 4,00/kg (8 dias), PADRAO = 20,00 + 5,00/kg (5 dias) e
 * EXPRESSO = 25,00 + 6,00/kg (3 dias), com +20% de prazo-e-preço quando o CEP não é da região 0-3 (Sul/Sudeste
 * paulista) — só para ter variação por destino. Deve ser trocado pelo Melhor Envio.
 */
@Component
public class SimuladorProvedorFrete implements ProvedorFrete {

    public static final String NOME = "SIMULADOR";

    @Override
    public String nome() {
        return NOME;
    }

    @Override
    public List<OpcaoFrete> cotar(String cepDestino, BigDecimal pesoKgTotal, BigDecimal valorDeclarado) {
        BigDecimal fator = cepDestino.charAt(0) <= '3' ? BigDecimal.ONE : new BigDecimal("1.20");
        int extraPrazo = fator.compareTo(BigDecimal.ONE) > 0 ? 2 : 0;
        return List.of(
                new OpcaoFrete("ECONOMICO", "Econômico", preco("15.00", "4.00", pesoKgTotal, fator), 8 + extraPrazo),
                new OpcaoFrete("PADRAO", "Padrão", preco("20.00", "5.00", pesoKgTotal, fator), 5 + extraPrazo),
                new OpcaoFrete("EXPRESSO", "Expresso", preco("25.00", "6.00", pesoKgTotal, fator), 3 + extraPrazo));
    }

    private static BigDecimal preco(String base, String porKg, BigDecimal peso, BigDecimal fator) {
        return new BigDecimal(base).add(new BigDecimal(porKg).multiply(peso)).multiply(fator).setScale(2, RoundingMode.HALF_UP);
    }
}
