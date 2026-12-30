package br.com.cactusdigital.erp.loja.client;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/** As quatro chamadas do modo canal ao ERP. Erros do {@link RestClient} sobem para quem chama decidir. */
@Component
public class ErpClient {

    public record Produto(Long id, String nome, BigDecimal valorVenda, String codigoInterno, String gtin,
                          String descricao, String ncmCodigo, java.util.List<Imagem> imagens) {

        public Produto(Long id, String nome, BigDecimal valorVenda, String codigoInterno, String gtin,
                       String descricao, String ncmCodigo) {
            this(id, nome, valorVenda, codigoInterno, gtin, descricao, ncmCodigo, null);
        }

        public Produto(Long id, String nome, BigDecimal valorVenda) {
            this(id, nome, valorVenda, null, null, null, null, null);
        }
    }

    /** Foto do produto no ERP: só URL (o ERP não guarda arquivo). */
    public record Imagem(String url, boolean principal, Integer ordem, String situacao) {
    }

    public record Deposito(Long id, Long empresaId, String nome) {
    }

    public record Cliente(Long id) {
    }

    private record Saldo(BigDecimal quantidadeDisponivel) {
    }

    private final RestClient cadastro;
    private final RestClient estoque;
    private final RestClient financeiro;
    private final RestClient vendas;

    public ErpClient(RestClient erpCadastroRestClient, RestClient erpEstoqueRestClient, RestClient erpFinanceiroRestClient,
            RestClient erpVendasRestClient) {
        this.cadastro = erpCadastroRestClient;
        this.estoque = erpEstoqueRestClient;
        this.financeiro = erpFinanceiroRestClient;
        this.vendas = erpVendasRestClient;
    }

    public Optional<Produto> produto(Long id) {
        try {
            return Optional.ofNullable(cadastro.get().uri("/api/v1/produtos/{id}", id).retrieve().body(Produto.class));
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        }
    }

    /** Inativo ou excluído no cadastro; sem resposta, {@code false}. */
    public boolean inativoOuExcluido(Long id) {
        return !br.com.cactusdigital.erp.common.client.ProdutoAtivo.recusados(cadastro, java.util.List.of(id)).isEmpty();
    }

    private record Pagina(java.util.List<Produto> conteudo) {
    }

    /** Produtos ativos com o código exato. {@code campo} é {@code gtin} ou {@code codigoInterno}. */
    public java.util.List<Produto> produtosPorCodigo(String campo, String valor) {
        Pagina pagina = cadastro.get()
                .uri(u -> u.path("/api/v1/produtos").queryParam(campo, "{v}").queryParam("situacao", "ATIVO")
                        .queryParam("size", 2).build(valor))
                .retrieve().body(Pagina.class);
        return pagina == null || pagina.conteudo() == null ? java.util.List.of() : pagina.conteudo();
    }

    public Optional<Deposito> deposito(Long id) {
        try {
            return Optional.ofNullable(estoque.get().uri("/api/v1/depositos/{id}", id).retrieve().body(Deposito.class));
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        }
    }

    /** Saldo disponível no depósito; produto sem lançamento nenhum (404) vale zero. */
    public BigDecimal saldoDisponivel(Long produtoId, Long depositoId) {
        try {
            Saldo saldo = estoque.get()
                    .uri("/api/v1/saldos/produto/{p}/deposito/{d}", produtoId, depositoId)
                    .retrieve().body(Saldo.class);
            return saldo == null ? BigDecimal.ZERO : saldo.quantidadeDisponivel();
        } catch (HttpClientErrorException.NotFound e) {
            return BigDecimal.ZERO;
        }
    }

    public Optional<Cliente> cliente(Long id) {
        try {
            return Optional.ofNullable(cadastro.get().uri("/api/v1/clientes/{id}", id).retrieve().body(Cliente.class));
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        }
    }

    /** O financeiro ignora repetição do mesmo pedido. */
    public void lancarTitulo(Long pedidoId, Long empresaId, Long clienteId, BigDecimal valor, LocalDate emissao, LocalDate vencimento) {
        financeiro.post().uri("/api/v1/contas-receber/de-pedido-loja")
                .body(Map.of("pedidoId", pedidoId, "empresaId", empresaId, "clienteId", clienteId, "valor", valor,
                        "dataEmissao", emissao.toString(), "dataVencimento", vencimento.toString()))
                .retrieve().toBodilessEntity();
    }

    /** Devolução parcial: informa o valor que o título passa a ter (repetir não muda nada). */
    public void ajustarTitulo(Long pedidoId, BigDecimal valor) {
        financeiro.post().uri("/api/v1/contas-receber/de-pedido-loja/{p}/ajustar-valor", pedidoId)
                .body(Map.of("valor", valor)).retrieve().toBodilessEntity();
    }

    public void cancelarTitulo(Long pedidoId) {
        financeiro.post().uri("/api/v1/contas-receber/de-pedido-loja/{p}/cancelar", pedidoId).retrieve().toBodilessEntity();
    }

    /** Baixa o saldo do título do pedido; repetir não muda nada. */
    public void receberTitulo(Long pedidoId, Long contaBancariaId, LocalDate data) {
        financeiro.post().uri("/api/v1/contas-receber/de-pedido-loja/{p}/receber", pedidoId)
                .body(Map.of("contaBancariaId", contaBancariaId, "dataRecebimento", data.toString()))
                .retrieve().toBodilessEntity();
    }

    /** Saída da taxa do entregador; repetir não muda nada. */
    public void pagarTaxaEntregador(Long pedidoId, Long empresaId, Long contaBancariaId, BigDecimal valor, LocalDate data) {
        financeiro.post().uri("/api/v1/movimentos-caixa-banco/taxa-entregador")
                .body(Map.of("pedidoId", pedidoId, "empresaId", empresaId, "contaBancariaId", contaBancariaId,
                        "valor", valor, "dataPagamento", data.toString()))
                .retrieve().toBodilessEntity();
    }

    public record ItemVenda(Long produtoId, Long depositoId, BigDecimal quantidade, BigDecimal valorUnitario) {
    }

    public record Venda(Long pedidoId, Long empresaId, Long clienteId, Long vendedorId, Long condicoesPagamentoId,
            Long notaFiscalTipoId, Long formaPagamentoId, LocalDate dataVenda, BigDecimal valorFrete,
            BigDecimal valorTotal, java.util.List<ItemVenda> itens) {
    }

    /** O vendas-service ignora repetição do mesmo pedido. */
    public void lancarVenda(Venda venda) {
        vendas.post().uri("/api/v1/vendas/de-pedido-loja").body(venda).retrieve().toBodilessEntity();
    }

    /** Devolução parcial: o que sobrou da venda (repetir não muda nada). */
    public void ajustarVenda(Long pedidoId, BigDecimal valorTotal, java.util.List<ItemVenda> itens) {
        vendas.post().uri("/api/v1/vendas/de-pedido-loja/{p}/ajustar-valor", pedidoId)
                .body(Map.of("valorTotal", valorTotal, "itens", itens)).retrieve().toBodilessEntity();
    }

    public void cancelarVenda(Long pedidoId) {
        vendas.post().uri("/api/v1/vendas/de-pedido-loja/{p}/cancelar", pedidoId).retrieve().toBodilessEntity();
    }

    /** @param origemId item do pedido; o ERP ignora repetições do mesmo tipo e origem */
    public void lancarMovimento(boolean saida, Long produtoId, Long depositoId, BigDecimal quantidade, Long origemId) {
        estoque.post().uri("/api/v1/movimentos")
                .body(Map.of(
                        "produtoId", produtoId,
                        "depositoId", depositoId,
                        "tipoMovimento", saida ? "SAIDA" : "ENTRADA",
                        "quantidade", quantidade,
                        "origemTipo", saida ? "VENDA_ONLINE" : "ESTORNO_VENDA_ONLINE",
                        "origemId", origemId))
                .retrieve().toBodilessEntity();
    }
}
