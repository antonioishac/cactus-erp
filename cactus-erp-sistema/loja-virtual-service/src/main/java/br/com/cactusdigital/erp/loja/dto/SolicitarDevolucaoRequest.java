package br.com.cactusdigital.erp.loja.dto;

import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** @param itens vazio ou ausente devolve o pedido inteiro */
public record SolicitarDevolucaoRequest(
        @NotBlank @Size(max = 250) String motivo,
        List<@Valid ItemDevolucaoRequest> itens) {
}
