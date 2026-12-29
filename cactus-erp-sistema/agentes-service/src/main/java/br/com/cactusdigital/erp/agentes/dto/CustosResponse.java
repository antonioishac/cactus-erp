package br.com.cactusdigital.erp.agentes.dto;

import java.math.BigDecimal;
import java.util.List;

/** Custo do mês com a chave própria. {@code custo} nulo = modelo sem preço; o total soma só os modelos com preço. */
public record CustosResponse(String mes, List<Consumo> consumo, BigDecimal custoTotal, boolean haModeloSemPreco, List<Preco> precos) {

    public record Consumo(String modelo, long tokensEntrada, long tokensSaida, BigDecimal custo) {
    }

    public record Preco(Long id, String modelo, BigDecimal precoEntradaMilhao, BigDecimal precoSaidaMilhao) {
    }
}
