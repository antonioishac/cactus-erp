package br.com.cactusdigital.erp.financeiro.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

/** Recebíveis de cartão/PIX de uma venda do PDV fechada. {@code registroId} = {@code RegistroSincronizacao.id} da venda. */
public record RecebiveisVendaPdvRequest(
        @NotNull Long registroId,
        @NotNull Long empresaId,
        @NotBlank @Size(max = 30) String pdvDispositivoId,
        @NotNull LocalDate dataVenda,
        @Size(max = 100) String descricao,
        @NotEmpty @Valid List<RecebivelPdvPagamentoRequest> pagamentos) {
}
