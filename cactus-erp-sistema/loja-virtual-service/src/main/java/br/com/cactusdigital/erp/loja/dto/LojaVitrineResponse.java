package br.com.cactusdigital.erp.loja.dto;

/** Dados públicos da loja para a vitrine — sem CNPJ, plano ou assinatura. */
public record LojaVitrineResponse(Long id, String nome, String subdominio, String emailContato, String telefone,
        String corPrimaria,
        /** muda a cada troca de logo (serve para furar cache); null sem logo */
        String logo) {
}
