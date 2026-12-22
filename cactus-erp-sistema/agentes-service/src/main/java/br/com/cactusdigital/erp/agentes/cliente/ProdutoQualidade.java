package br.com.cactusdigital.erp.agentes.cliente;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** O pedaço do produto que o agente de qualidade avalia (o resto da resposta do cadastro é ignorado). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ProdutoQualidade(Long id, String nome, String gtin, String codigoInterno, String ncmCodigo,
        Long produtoUnidadeId, String produtoUnidadeSigla, Long produtoMarcaId, String produtoMarcaNome,
        Long produtoSubgrupoId, String produtoSubgrupoNome, Integer codigoBalanca) {
}
