package br.com.cactusdigital.erp.cadastro.dto;

/** Par id/nome devolvido pelos endpoints de lookup em lote ({@code /nomes}). */
public record NomeItem(Long id, String nome) {
}
