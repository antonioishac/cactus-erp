package br.com.cactusdigital.erp.compras.dto;

import br.com.cactusdigital.erp.compras.entity.OrigemImportacaoNfe;
import br.com.cactusdigital.erp.compras.entity.SituacaoImportacaoNfe;
import br.com.cactusdigital.erp.compras.entity.VinculoProduto;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Prévia/conferência da entrada por NF-e. {@code quantidadeEstoque} e {@code custoUnitario} usam o fator atual (IPI e ST no custo). */
public record ImportacaoNfeResponse(
        Long id, Long empresaId, String chaveAcesso, String numero, String serie, String ambiente, LocalDate dataEmissao,
        SituacaoImportacaoNfe situacao, OrigemImportacaoNfe origem, Long dfeDocumentoId,
        Emitente emitente, Long fornecedorId, Long pedidoId, BigDecimal valorProdutos, BigDecimal valorTotal,
        Instant dataConfirmacao, List<Item> itens, List<Duplicata> duplicatas, List<Divergencia> divergencias) {

    public record Emitente(String documento, String nome, String fantasia, String ie, String logradouro, String numero,
            String bairro, String municipio, String codigoIbge, String uf, String cep, String fone) {
    }

    public record Item(Long id, int numeroItem, String codigoFornecedor, String gtin, String descricao, String ncm,
            String cest, String cfop, String unidade, BigDecimal quantidade, BigDecimal valorUnitario,
            BigDecimal valorProduto, BigDecimal valorDesconto, BigDecimal valorFrete, BigDecimal valorSeguro,
            BigDecimal valorOutras, BigDecimal valorIpi, BigDecimal valorSt, Long produtoId, BigDecimal fatorConversao,
            VinculoProduto vinculo, Long depositoId, BigDecimal quantidadeEstoque, BigDecimal custoUnitario,
            List<Lote> lotes) {
    }

    public record Lote(String codigo, BigDecimal quantidade, LocalDate dataFabricacao, LocalDate dataValidade) {
    }

    public record Duplicata(String numero, LocalDate dataVencimento, BigDecimal valor) {
    }

    /** {@code tipo}: ITEM_FORA_DO_PEDIDO, QUANTIDADE ou PRECO. Valores na unidade de estoque. */
    public record Divergencia(String tipo, Long itemId, String mensagem, BigDecimal esperado, BigDecimal informado) {
    }
}
