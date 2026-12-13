package br.com.cactusdigital.erp.financeiro.dto;

import br.com.cactusdigital.erp.financeiro.entity.ModalidadeRecebivel;
import java.math.BigDecimal;

public record TaxaAdquirenciaResponse(
        Long id,
        Long empresaId,
        String bandeira,
        ModalidadeRecebivel modalidade,
        BigDecimal percentualTaxa,
        Integer prazoDias,
        boolean ativo) {
}
