package br.com.cactusdigital.erp.estoque.dto;

import br.com.cactusdigital.erp.estoque.entity.TipoEndereco;

import java.math.BigDecimal;

public record EnderecoResponse(Long id, Long depositoId, String codigo, String rua, String predio, String nivel,
        String posicao, TipoEndereco tipo, BigDecimal capacidade, boolean ativo) {
}
