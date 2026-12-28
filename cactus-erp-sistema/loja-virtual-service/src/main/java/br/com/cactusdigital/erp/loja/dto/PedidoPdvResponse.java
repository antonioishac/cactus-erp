package br.com.cactusdigital.erp.loja.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Pedido da loja visto pelo caixa/cozinha. {@code proximaEtapa} é o que o botão "avançar" deve enviar. */
public record PedidoPdvResponse(Long id, Instant dataCriacao, String status, String proximaEtapa, boolean retirada,
        String clienteNome, String telefone, String endereco, String formaPagamento, boolean receberNaEntrega,
        BigDecimal trocoPara, BigDecimal valorTotal, List<Item> itens) {

    public record Item(BigDecimal quantidade, String descricao, String observacao) {}
}
