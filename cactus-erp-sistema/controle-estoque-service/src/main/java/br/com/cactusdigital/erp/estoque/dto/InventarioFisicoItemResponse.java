package br.com.cactusdigital.erp.estoque.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** {@code quantidadeSistema} — em contagem CEGA, o app cliente decide não exibir esse
 * campo ao contador; a API não esconde, só documenta a intenção (ver {@code TipoInventario}). */
public record InventarioFisicoItemResponse(
        Long id,
        Long produtoId,
        Long loteId,
        String loteCodigo,
        LocalDate loteValidade,
        BigDecimal quantidadeSistema,
        BigDecimal quantidadeContada,
        BigDecimal quantidadeDivergencia,
        Long contadorId,
        Instant dataContagem,
        /** Só em inventário por endereço: onde mais o produto está (códigos, sem quantidades). */
        List<String> outrosEnderecos) {

    public InventarioFisicoItemResponse semSaldo() {
        return new InventarioFisicoItemResponse(id, produtoId, loteId, loteCodigo, loteValidade, null, quantidadeContada,
                null, contadorId, dataContagem, outrosEnderecos);
    }

    public InventarioFisicoItemResponse comOutrosEnderecos(List<String> enderecos) {
        return new InventarioFisicoItemResponse(id, produtoId, loteId, loteCodigo, loteValidade, quantidadeSistema, quantidadeContada,
                quantidadeDivergencia, contadorId, dataContagem, enderecos);
    }
}
