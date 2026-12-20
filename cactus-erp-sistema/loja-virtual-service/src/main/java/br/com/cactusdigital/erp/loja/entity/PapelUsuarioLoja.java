package br.com.cactusdigital.erp.loja.entity;

/** Papéis da equipe da loja. */
public enum PapelUsuarioLoja {
    ADMINISTRADOR("Tudo, inclusive equipe, domínio e pagamentos"),
    GERENTE("Pedidos, catálogo, marketing e relatórios; sem equipe e domínio"),
    PEDIDOS("Pedidos, devoluções e clientes"),
    CATALOGO("Produtos, categorias, estoque e imagens"),
    MARKETING("Banners, cupons, páginas, SEO e avaliações");

    private final String descricao;

    PapelUsuarioLoja(String descricao) {
        this.descricao = descricao;
    }

    public String descricao() {
        return descricao;
    }
}
