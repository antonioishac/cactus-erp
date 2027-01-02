package br.com.cactusdigital.erp.mobile.entity;

/** O que o usuário pode ligar ou desligar no push. */
public enum CategoriaAviso {
    ESTOQUE, FINANCEIRO, FISCAL, SINCRONIZACAO, OUTROS, RESUMO;

    public static CategoriaAviso doTipo(String tipo) {
        return switch (tipo) {
            case "reposicao", "estoque-negativo", "parados", "validade-lote" -> ESTOQUE;
            case "pagar-vencidos", "pagar-hoje", "receber-vencidos", "faltas-caixa", "margem-baixa" -> FINANCEIRO;
            case "nfe-rejeitada" -> FISCAL;
            case "sync-erro", "sync-parada" -> SINCRONIZACAO;
            default -> OUTROS;
        };
    }
}
