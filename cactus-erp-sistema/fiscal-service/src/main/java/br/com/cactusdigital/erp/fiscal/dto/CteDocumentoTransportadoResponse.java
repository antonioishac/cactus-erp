package br.com.cactusdigital.erp.fiscal.dto;

import br.com.cactusdigital.erp.fiscal.entity.TipoDocumentoTransportado;
import java.math.BigDecimal;
import java.time.LocalDate;

public record CteDocumentoTransportadoResponse(
        Long id,
        TipoDocumentoTransportado tipo,
        String chaveNfe,
        String tipoDocumento,
        String descricao,
        String numero,
        BigDecimal valor,
        LocalDate dataEmissao) {
}
