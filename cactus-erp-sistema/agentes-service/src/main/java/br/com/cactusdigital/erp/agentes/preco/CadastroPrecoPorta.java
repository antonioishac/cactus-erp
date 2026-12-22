package br.com.cactusdigital.erp.agentes.preco;

import java.math.BigDecimal;

/** Escrita de preço no cadastro-base. Sempre com o token do usuário que aceitou (ele precisa de CADASTRO_PRODUTO_EDITAR). */
public interface CadastroPrecoPorta {

    /** PATCH /produtos/{id}/preco-venda. Lança exceção se o cadastro recusar. */
    void atualizarPrecoVenda(Long produtoId, BigDecimal novoPreco);
}
