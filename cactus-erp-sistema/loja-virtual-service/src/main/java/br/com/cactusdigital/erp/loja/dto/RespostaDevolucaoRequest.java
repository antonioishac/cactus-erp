package br.com.cactusdigital.erp.loja.dto;

import jakarta.validation.constraints.Size;

/** Mensagem da loja ao comprador; obrigatória só na recusa. */
public record RespostaDevolucaoRequest(@Size(max = 250) String resposta) {
}
