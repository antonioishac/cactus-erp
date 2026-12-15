package br.com.cactusdigital.erp.loja.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Tudo o que a loja guarda sobre o comprador (LGPD, direito de acesso). */
public record MeusDadosResponse(
        Cadastro cadastro,
        List<Pedido> pedidos,
        List<Avaliacao> avaliacoes,
        String observacao) {

    public record Cadastro(String nome, String email, String telefone, String cpf, Instant cadastradoEm) {
    }

    public record Pedido(Long id, Instant data, String situacao, BigDecimal valorTotal, String enderecoEntrega,
                         List<Item> itens) {
    }

    public record Item(String nome, BigDecimal quantidade, BigDecimal valorTotal) {
    }

    public record Avaliacao(Long pedidoId, int nota, String comentario, Instant data) {
    }
}
