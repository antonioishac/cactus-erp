package br.com.cactusdigital.erp.loja.dto;

import br.com.cactusdigital.erp.loja.entity.PlanoAssinatura;
import br.com.cactusdigital.erp.loja.entity.SituacaoMensalidade;
import java.math.BigDecimal;
import java.time.LocalDate;

public record MensalidadeResponse(
        Long id,
        Long lojaId,
        String competencia,
        PlanoAssinatura plano,
        BigDecimal valor,
        LocalDate vencimento,
        SituacaoMensalidade situacaoCobranca,
        LocalDate dataPagamento) {
}
