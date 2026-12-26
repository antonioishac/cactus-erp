package br.com.cactusdigital.erp.estoque.dto;

import br.com.cactusdigital.erp.estoque.entity.SituacaoTransferencia;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * O que a NF-e de transferência vai precisar. Nada é emitido automaticamente (decisão do contador pendente).
 * O CFOP depende das UFs dos estabelecimentos, que este serviço não conhece: quem emitir escolhe.
 */
public record TransferenciaDadosFiscaisResponse(
        Long transferenciaId,
        boolean exigeNfe,
        Long empresaOrigemId,
        Long empresaDestinoId,
        String cfopMesmaUf,
        String cfopOutraUf,
        Long produtoId,
        Long loteId,
        BigDecimal quantidade,
        BigDecimal custoUnitario,
        BigDecimal valorTotal,
        SituacaoTransferencia situacao,
        Instant dataEnvio) {
}
