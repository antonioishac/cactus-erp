package br.com.cactusdigital.erp.agentes.qualidade;

/** Escrita de correção de qualidade no cadastro-base. Sempre com o token do usuário que aceitou (CADASTRO_PRODUTO_EDITAR). */
public interface CadastroQualidadePorta {

    /** Campos a corrigir; nulo = não mexe. */
    record Correcao(Long ncmId, String gtin, String nome, Long produtoUnidadeId, Long produtoMarcaId, Long produtoSubgrupoId) {
    }

    /** PATCH /produtos/{id}/qualidade. Lança exceção se o cadastro recusar. */
    void corrigir(Long produtoId, Correcao correcao);
}
