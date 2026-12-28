package br.com.cactusdigital.erp.estoque.dto;

import java.util.List;

/** Produto que vale contar antes: pontos (maior = mais chance de erro ou perda) e o porquê. Sem saldo: a contagem pode ser cega. */
public record ContagemSugeridaResponse(Long produtoId, String produtoNome, int pontos, List<String> motivos) {
}
