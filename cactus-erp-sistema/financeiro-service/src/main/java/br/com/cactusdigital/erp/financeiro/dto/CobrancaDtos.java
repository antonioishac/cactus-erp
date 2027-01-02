package br.com.cactusdigital.erp.financeiro.dto;

import br.com.cactusdigital.erp.financeiro.entity.CanalCobranca;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public final class CobrancaDtos {

    private CobrancaDtos() {
    }

    public record RegistroRequest(
            @NotNull CanalCobranca canal,
            @NotBlank @Size(max = 500) String observacao,
            @FutureOrPresent(message = "A promessa de pagamento não pode ser em data passada") LocalDate promessaPara) {
    }

    public record EmailRequest(
            @NotBlank @jakarta.validation.constraints.Email @Size(max = 150) String destinatario,
            @Size(max = 1000) String mensagem) {
    }

    public record RegistroResponse(Long id, LocalDate dataContato, CanalCobranca canal, String observacao,
            LocalDate promessaPara, String registradoPor) {
    }

    /** {@code pendente}: falta contato nesta etapa, ou a promessa de pagamento venceu. */
    public record ItemFila(Long contaReceberId, Long clienteId, String numeroDocumento, LocalDate dataVencimento,
            int diasAtraso, BigDecimal valorAtualizado, String etapa, LocalDate ultimoContato,
            LocalDate promessaPara, boolean pendente) {
    }
}
