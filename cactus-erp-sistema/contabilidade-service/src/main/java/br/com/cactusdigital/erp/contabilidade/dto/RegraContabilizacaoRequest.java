package br.com.cactusdigital.erp.contabilidade.dto;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.contabilidade.entity.EventoContabil;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RegraContabilizacaoRequest(
        @NotNull Long empresaId,
        @NotNull EventoContabil evento,
        @Size(max = 150) String descricao,
        @NotNull Long contaDebitoId,
        @NotNull Long contaCreditoId,
        Long centroCustoId,
        @NotBlank @Size(max = 250) String historicoModelo,
        Situacao situacao) {
}
