package br.com.cactusdigital.erp.loja.dto;

import br.com.cactusdigital.erp.loja.entity.SituacaoDevolucao;
import java.math.BigDecimal;
import java.time.Instant;

public record DevolucaoResponse(
        Long id,
        Long pedidoId,
        Long lojaId,
        String clienteNome,
        BigDecimal valorPedido,
        SituacaoDevolucao situacao,
        String motivo,
        String resposta,
        BigDecimal valorReembolsado,
        Instant dataCriacao) {
}
