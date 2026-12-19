package br.com.cactusdigital.erp.agentes.imagem;

/** Uma foto achada numa fonte, com a licença (registrada na proposta) e o que a fonte diz que o produto é. */
public record CandidataImagem(String fonte, String licenca, String urlImagem, String nomeNaFonte, String marcaNaFonte,
        String paginaOrigem, boolean porGtin) {
}
