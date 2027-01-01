package br.com.cactusdigital.erp.loja.dto;

import java.util.List;
import br.com.cactusdigital.erp.loja.entity.SituacaoDevolucao;
import br.com.cactusdigital.erp.loja.entity.FormaReembolso;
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
        Instant dataCriacao,
        BigDecimal valorDevolucao,
        List<Item> itens,
        FormaReembolso formaReembolso,
        String codigoVale,
        String codigoRastreioTroca) {

    /** O que volta; lista vazia = pedido inteiro. {@code trocaPor} só na troca. */
    public record Item(String nome, BigDecimal quantidade, String trocaPor) {
    }
}
