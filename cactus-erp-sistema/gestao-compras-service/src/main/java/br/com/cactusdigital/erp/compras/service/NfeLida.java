package br.com.cactusdigital.erp.compras.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Conteúdo já validado de um XML de NF-e (ver {@link NfeXmlParser}). */
public record NfeLida(
        String chaveAcesso, String numero, String serie, String ambiente, LocalDate dataEmissao,
        Emitente emitente, String documentoDestinatario,
        BigDecimal valorProdutos, BigDecimal valorTotal,
        List<Item> itens, List<Duplicata> duplicatas) {

    public record Emitente(String documento, String nome, String fantasia, String ie, String logradouro, String numero,
            String bairro, String municipio, String codigoIbge, String uf, String cep, String fone) {
    }

    public record Item(int numeroItem, String codigoFornecedor, String gtin, String gtinTributavel, String descricao,
            String ncm, String cest, String cfop, String unidade, BigDecimal quantidade, BigDecimal valorUnitario,
            String unidadeTributavel, BigDecimal quantidadeTributavel, BigDecimal valorProduto, BigDecimal desconto,
            BigDecimal frete, BigDecimal seguro, BigDecimal outras, BigDecimal ipi, BigDecimal ii, BigDecimal st,
            List<Lote> lotes) {
    }

    public record Lote(String codigo, BigDecimal quantidade, LocalDate fabricacao, LocalDate validade) {
    }

    public record Duplicata(String numero, LocalDate vencimento, BigDecimal valor) {
    }
}
