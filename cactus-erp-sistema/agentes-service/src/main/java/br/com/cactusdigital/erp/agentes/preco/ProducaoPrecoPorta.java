package br.com.cactusdigital.erp.agentes.preco;

import java.math.BigDecimal;
import java.util.List;

/** Alertas de margem das fichas técnicas (producao-service), com o token de quem pediu. */
public interface ProducaoPrecoPorta {

    record Item(Long fichaId, String descricao, Long produtoId, BigDecimal custoUnitario, BigDecimal precoAtual,
            BigDecimal precoSugerido, BigDecimal margemAtualPercentual, BigDecimal lucroAlvoPercentual) {
    }

    record Alertas(int avaliadas, int naoAvaliadas, boolean truncado, List<Item> itens) {
    }

    Alertas alertas(Long perfilId);
}
