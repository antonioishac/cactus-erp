package br.com.cactusdigital.erp.fiscal.dto;

import br.com.cactusdigital.erp.fiscal.entity.TipoDocumentoTransportado;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * NFE exige {@code chaveNfe} (44 dígitos). OUTROS exige {@code tipoDocumento} (00, 10, 59, 65 ou 99) e, no 99,
 * {@code descricao}. A coerência entre tipo e campos é validada no serviço.
 */
public record GerarCteDocumentoRequest(
        @NotNull TipoDocumentoTransportado tipo,
        @Pattern(regexp = "\\d{44}", message = "chaveNfe deve ter 44 dígitos") String chaveNfe,
        @Pattern(regexp = "00|10|59|65|99", message = "tipoDocumento deve ser 00, 10, 59, 65 ou 99") String tipoDocumento,
        @Size(max = 100) String descricao,
        @Size(max = 20) String numero,
        BigDecimal valor,
        LocalDate dataEmissao) {
}
