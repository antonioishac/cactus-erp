package br.com.cactusdigital.erp.agentes.dto;

import java.util.List;

/** {@code byokHabilitado=false}: o ambiente não aceita chave própria (a tela mostra o aviso em vez do formulário). */
public record CredenciaisResponse(boolean byokHabilitado, List<CredencialResponse> credenciais) {
}
