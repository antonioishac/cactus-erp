package br.com.cactusdigital.erp.compras.client;

import java.time.LocalDate;
import java.util.List;

/** Espelha {@code financeiro-service.GerarContasPagarDeNfeRequest}. */
public record GerarContasPagarNfeClientRequest(
        Long importacaoId,
        Long empresaId,
        Long fornecedorId,
        LocalDate dataEmissao,
        String numeroNota,
        List<ParcelaFinanceiroClientRequest> parcelas) {
}
