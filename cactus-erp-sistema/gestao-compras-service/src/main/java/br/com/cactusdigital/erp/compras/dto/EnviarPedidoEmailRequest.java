package br.com.cactusdigital.erp.compras.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

/** Sem destinatário, vai para o e-mail do cadastro do fornecedor. */
public record EnviarPedidoEmailRequest(@Email @Size(max = 150) String destinatario, @Size(max = 1000) String mensagem) {
}
