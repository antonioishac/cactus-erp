package br.com.cactusdigital.erp.loja.dto;

import java.time.Instant;

public record AvaliacaoResponse(
        Long id, Long lojaId, Long produtoLojaId, String produtoNome, String clienteNome, Long pedidoId, int nota,
        String comentario, boolean oculta, String resposta, Instant dataCriacao, boolean aguardandoAprovacao) {
}
