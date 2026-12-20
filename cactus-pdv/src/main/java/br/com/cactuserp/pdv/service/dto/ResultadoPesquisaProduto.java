package br.com.cactuserp.pdv.service.dto;

import java.util.List;

/**
 * Resultado limitado da tela de pesquisa de produto. {@code truncado} = existem mais produtos que o limite;
 * a tela mostra "refine a busca" em vez de carregar tudo.
 */
public record ResultadoPesquisaProduto(List<PesquisarProdutoDTO> itens, boolean truncado) {
}
