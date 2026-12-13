package br.com.cactusdigital.erp.contabilidade.dto;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.contabilidade.entity.EventoContabil;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Informe o par {@code contaDebitoId}/{@code contaCreditoId} (modo simples) OU a lista {@code partidas} (múltiplas partidas/rateio). */
public record RegraContabilizacaoRequest(
        @NotNull Long empresaId,
        @NotNull EventoContabil evento,
        @Size(max = 150) String descricao,
        Long contaDebitoId,
        Long contaCreditoId,
        Long centroCustoId,
        @NotBlank @Size(max = 250) String historicoModelo,
        Situacao situacao,
        @Valid List<@NotNull RegraPartidaRequest> partidas) {

    /** Forma simples (par débito/crédito, sem partidas) — mantida para clientes e testes existentes. */
    public RegraContabilizacaoRequest(Long empresaId, EventoContabil evento, String descricao, Long contaDebitoId,
                                      Long contaCreditoId, Long centroCustoId, String historicoModelo, Situacao situacao) {
        this(empresaId, evento, descricao, contaDebitoId, contaCreditoId, centroCustoId, historicoModelo, situacao, null);
    }
}
