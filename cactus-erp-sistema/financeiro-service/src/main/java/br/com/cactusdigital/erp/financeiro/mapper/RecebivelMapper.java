package br.com.cactusdigital.erp.financeiro.mapper;

import br.com.cactusdigital.erp.financeiro.dto.RecebivelCartaoResponse;
import br.com.cactusdigital.erp.financeiro.dto.TaxaAdquirenciaResponse;
import br.com.cactusdigital.erp.financeiro.entity.RecebivelCartao;
import br.com.cactusdigital.erp.financeiro.entity.TaxaAdquirencia;
import org.mapstruct.Mapper;

/** Mapper de recebíveis de cartão/PIX e taxas de adquirência (todos os campos batem por nome). */
@Mapper(componentModel = "spring")
public interface RecebivelMapper {

    RecebivelCartaoResponse toResponse(RecebivelCartao recebivel);

    TaxaAdquirenciaResponse toResponse(TaxaAdquirencia taxa);
}
