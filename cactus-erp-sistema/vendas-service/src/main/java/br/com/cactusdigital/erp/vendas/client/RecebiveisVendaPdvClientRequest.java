package br.com.cactusdigital.erp.vendas.client;

import java.time.LocalDate;
import java.util.List;

/** Espelha {@code financeiro-service.dto.RecebiveisVendaPdvRequest} — DTO duplicado de propósito (limite de serviço). */
public record RecebiveisVendaPdvClientRequest(
        Long registroId,
        Long empresaId,
        String pdvDispositivoId,
        LocalDate dataVenda,
        String descricao,
        List<RecebivelPdvPagamentoClientRequest> pagamentos) {
}
