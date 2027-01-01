package br.com.cactusdigital.erp.loja.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.loja.client.ErpClient;
import br.com.cactusdigital.erp.loja.dto.CancelarPedidoRequest;
import br.com.cactusdigital.erp.loja.service.ModoCanalService;
import br.com.cactusdigital.erp.loja.service.PedidoService;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Modo canal com o ERP simulado: sincronização, baixa/estorno de estoque e falhas. */
@SpringBootTest
@Testcontainers
class ModoCanalIntegrationTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.0.22");

    @Autowired
    ModoCanalService canal;
    @Autowired
    PedidoService pedidoService;
    @Autowired
    br.com.cactusdigital.erp.loja.service.DevolucaoService devolucoes;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    br.com.cactusdigital.erp.loja.service.IntegracaoFinanceiraService financeiro;
    @Autowired
    br.com.cactusdigital.erp.loja.repository.PedidoRepository pedidos;
    @Autowired
    org.springframework.transaction.support.TransactionTemplate transacao;
    @MockitoBean
    ErpClient erp;

    long loja;
    long variante;
    long pedido;

    @BeforeEach
    void cenario() {
        jdbc.update("DELETE FROM integracao_estoque");
        jdbc.update("DELETE FROM integracao_financeira");
        jdbc.update("UPDATE loja SET deposito_erp_id = NULL");
        String sub = "c" + System.nanoTime();
        jdbc.update("INSERT INTO loja (nome, subdominio, empresa_id, data_criacao, data_atualizacao) VALUES ('L', ?, 1, NOW(6), NOW(6))", sub);
        loja = ultimo("loja");
        jdbc.update("INSERT INTO categoria_loja (loja_id, nome, data_criacao, data_atualizacao) VALUES (?, 'C', NOW(6), NOW(6))", loja);
        jdbc.update("INSERT INTO produto_loja (loja_id, categoria_loja_id, nome, data_criacao, data_atualizacao) VALUES (?, ?, 'P', NOW(6), NOW(6))",
                loja, ultimo("categoria_loja"));
        jdbc.update("""
                INSERT INTO variante_produto_loja (produto_loja_id, sku, preco_venda, estoque_quantidade, estoque_reservado,
                                                   ncm, data_criacao, data_atualizacao)
                VALUES (?, ?, 10, 5, 2, '61091000', NOW(6), NOW(6))
                """, ultimo("produto_loja"), sub);
        variante = ultimo("variante_produto_loja");
        jdbc.update("INSERT INTO cliente_loja (loja_id, nome, email, data_criacao, data_atualizacao) VALUES (?, 'A', 'a@x.com', NOW(6), NOW(6))", loja);
        jdbc.update("""
                INSERT INTO pedido (loja_id, cliente_loja_id, situacao, forma_pagamento, valor_total, data_criacao, data_atualizacao)
                VALUES (?, ?, 'AGUARDANDO_PAGAMENTO', 'PIX', 20, NOW(6), NOW(6))
                """, loja, ultimo("cliente_loja"));
        pedido = ultimo("pedido");
        jdbc.update("""
                INSERT INTO item_pedido (pedido_id, variante_produto_loja_id, sku_snapshot, nome_snapshot, quantidade, preco_unitario,
                                         valor_total, data_criacao, data_atualizacao)
                VALUES (?, ?, 'S', 'P', 2, 10, 20, NOW(6), NOW(6))
                """, pedido, variante);

        when(erp.deposito(7L)).thenReturn(Optional.of(new ErpClient.Deposito(7L, 1L, "Central")));
        when(erp.deposito(8L)).thenReturn(Optional.of(new ErpClient.Deposito(8L, 2L, "De outra empresa")));
        when(erp.produto(100L)).thenReturn(Optional.of(new ErpClient.Produto(100L, "Camiseta", new BigDecimal("33.50"))));
        when(erp.saldoDisponivel(100L, 7L)).thenReturn(new BigDecimal("40"));
    }

    private long ultimo(String tabela) {
        return jdbc.queryForObject("SELECT MAX(id) FROM " + tabela, Long.class);
    }

    private BigDecimal campo(String coluna) {
        return jdbc.queryForObject("SELECT " + coluna + " FROM variante_produto_loja WHERE id = ?", BigDecimal.class, variante);
    }

    private String integracao(String tipo) {
        return jdbc.query("SELECT situacao FROM integracao_estoque WHERE pedido_id = ? AND tipo = ?",
                rs -> rs.next() ? rs.getString(1) : null, pedido, tipo);
    }

    private void ligar() {
        canal.vincularDeposito(loja, 7L);
        canal.vincularProduto(variante, 100L);
    }

    @Test
    void vinculoEmLoteUsaOSkuERecusaOQueForAmbiguo() {
        String sku = jdbc.queryForObject("SELECT sku FROM variante_produto_loja WHERE id = ?", String.class, variante);
        ErpClient.Produto camiseta = new ErpClient.Produto(100L, "Camiseta", BigDecimal.TEN);
        when(erp.produtosPorCodigo("codigoInterno", sku))
                .thenReturn(java.util.List.of(camiseta, new ErpClient.Produto(101L, "Outra", BigDecimal.TEN)))
                .thenReturn(java.util.List.of(camiseta));

        var ambiguo = canal.vincularEmLote(loja, false);
        assertThat(ambiguo.vinculadas()).isZero();
        assertThat(ambiguo.semVinculo()).singleElement().satisfies(s -> assertThat(s.sku()).isEqualTo(sku));

        var previa = canal.vincularEmLote(loja, true);
        assertThat(previa.vinculadas()).isZero();
        assertThat(previa.vinculos()).hasSize(1);
        assertThat(canal.vincularEmLote(loja, false).vinculadas()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT produto_erp_id FROM variante_produto_loja WHERE id = ?", Long.class, variante))
                .isEqualTo(100L);
    }

    @Test
    void importaDoErpInativoEVinculadoSemDuplicar() {
        Long categoria = jdbc.queryForObject("SELECT MAX(id) FROM categoria_loja WHERE loja_id = ?", Long.class, loja);
        when(erp.produto(200L)).thenReturn(Optional.of(new ErpClient.Produto(
                200L, "Garrafa", new BigDecimal("19.90"), "GAR-200", "789000200", "Inox", "73239300")));
        when(erp.produto(201L)).thenReturn(Optional.of(new ErpClient.Produto(201L, "Sem preço", BigDecimal.ZERO)));
        var pedido = new br.com.cactusdigital.erp.loja.dto.ImportarProdutosRequest(categoria, java.util.List.of(200L, 201L));

        var primeira = canal.importar(loja, pedido);
        var segunda = canal.importar(loja, pedido);

        assertThat(primeira.importados()).isEqualTo(1);
        assertThat(primeira.ignorados()).extracting(i -> i.produtoId()).containsExactly(201L);
        assertThat(segunda.importados()).isZero();
        assertThat(jdbc.queryForObject("""
                SELECT CONCAT(p.situacao, ':', v.sku, ':', v.produto_erp_id, ':', v.ncm)
                FROM variante_produto_loja v JOIN produto_loja p ON p.id = v.produto_loja_id
                WHERE p.loja_id = ? AND p.nome = 'Garrafa'
                """, String.class, loja)).isEqualTo("I:GAR-200:200:73239300");
    }

    @Test
    void depositoDeOutraEmpresaERecusado() {
        assertThat(org.assertj.core.api.Assertions.catchThrowable(() -> canal.vincularDeposito(loja, 8L)))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void pedidoPagoViraVendaNoErpECancelamentoCancelaAVenda() {
        ligar();
        when(erp.cliente(5L)).thenReturn(Optional.of(new ErpClient.Cliente(5L)));
        canal.vincularCliente(loja, 5L);
        canal.vincularVenda(loja, new br.com.cactusdigital.erp.loja.dto.VinculoVendaRequest(1L, 2L, 3L, 4L));
        pedidoService.confirmarPagamento(pedido);

        canal.sincronizar(loja);

        var venda = org.mockito.ArgumentCaptor.forClass(ErpClient.Venda.class);
        verify(erp).lancarVenda(venda.capture());
        assertThat(venda.getValue().pedidoId()).isEqualTo(pedido);
        assertThat(venda.getValue().itens()).singleElement().satisfies(i -> {
            assertThat(i.produtoId()).isEqualTo(100L);
            assertThat(i.depositoId()).isEqualTo(7L);
        });

        pedidoService.cancelar(pedido, new CancelarPedidoRequest("desistiu"));
        canal.sincronizar(loja);

        verify(erp).cancelarVenda(pedido);
    }

    @Test
    void devolucaoParcialReduzAVendaNoErp() {
        ligar();
        when(erp.cliente(5L)).thenReturn(Optional.of(new ErpClient.Cliente(5L)));
        canal.vincularCliente(loja, 5L);
        canal.vincularVenda(loja, new br.com.cactusdigital.erp.loja.dto.VinculoVendaRequest(1L, 2L, 3L, 4L));
        pedidoService.confirmarPagamento(pedido);
        jdbc.update("INSERT INTO devolucao (pedido_id, loja_id, situacao, motivo, data_criacao, data_atualizacao) "
                + "VALUES (?, ?, 'CONCLUIDA', 'm', NOW(6), NOW(6))", pedido, loja);
        jdbc.update("INSERT INTO devolucao_item (devolucao_id, item_pedido_id, quantidade, data_criacao, data_atualizacao) "
                + "SELECT ?, id, 1, NOW(6), NOW(6) FROM item_pedido WHERE pedido_id = ?", ultimo("devolucao"), pedido);
        transacao.executeWithoutResult(t -> financeiro.registrarReducao(
                pedidos.findById(pedido).orElseThrow(), new BigDecimal("10")));

        canal.sincronizar(loja);

        @SuppressWarnings("unchecked")
        org.mockito.ArgumentCaptor<java.util.List<ErpClient.ItemVenda>> itens =
                org.mockito.ArgumentCaptor.forClass(java.util.List.class);
        verify(erp).ajustarVenda(org.mockito.ArgumentMatchers.eq(pedido),
                org.mockito.ArgumentMatchers.argThat(v -> v.compareTo(BigDecimal.TEN) == 0), itens.capture());
        assertThat(itens.getValue()).singleElement()
                .satisfies(i -> assertThat(i.quantidade()).isEqualByComparingTo("1"));
    }

    @Test
    void trocaDaSaidaNoErpDoProdutoNovoEEntradaDoQueVoltou() {
        ligar();
        pedidoService.confirmarPagamento(pedido);
        canal.sincronizar(loja);
        jdbc.update("""
                INSERT INTO variante_produto_loja (produto_loja_id, sku, preco_venda, estoque_quantidade, estoque_reservado,
                                                   produto_erp_id, data_criacao, data_atualizacao)
                SELECT produto_loja_id, CONCAT(sku, '-G'), preco_venda, 10, 2, 101, NOW(6), NOW(6)
                FROM variante_produto_loja WHERE id = (SELECT variante_produto_loja_id FROM item_pedido WHERE id = ?)
                """, ultimo("item_pedido"));
        long nova = ultimo("variante_produto_loja");
        jdbc.update("INSERT INTO devolucao (pedido_id, loja_id, situacao, motivo, forma_reembolso, data_criacao, data_atualizacao) "
                + "VALUES (?, ?, 'APROVADA', 'm', 'TROCA', NOW(6), NOW(6))", pedido, loja);
        long devolucao = ultimo("devolucao");
        jdbc.update("INSERT INTO devolucao_item (devolucao_id, item_pedido_id, quantidade, variante_troca_id, data_criacao, "
                + "data_atualizacao) VALUES (?, ?, 2, ?, NOW(6), NOW(6))", devolucao, ultimo("item_pedido"), nova);
        long itemDaTroca = ultimo("devolucao_item");
        jdbc.update("UPDATE pedido SET valor_subtotal = 20 WHERE id = ?", pedido);

        devolucoes.concluir(devolucao, true, null, null);
        canal.sincronizar(loja);

        verify(erp).lancarMovimento(true, 101L, 7L, new BigDecimal("2.000000"), -itemDaTroca);
        verify(erp).lancarMovimento(false, 100L, 7L, new BigDecimal("2.000000"), ultimo("item_pedido"));
    }

    @Test
    void vendaPagaBaixaNoErpESincronizaPrecoEEstoque() {
        ligar();
        pedidoService.confirmarPagamento(pedido);
        assertThat(integracao("SAIDA")).isEqualTo("PENDENTE");

        canal.sincronizar(loja);

        verify(erp).lancarMovimento(true, 100L, 7L, new BigDecimal("2.000000"), ultimo("item_pedido"));
        assertThat(integracao("SAIDA")).isEqualTo("ENVIADO");
        assertThat(campo("estoque_quantidade")).isEqualByComparingTo("40");
        assertThat(campo("preco_venda")).isEqualByComparingTo("33.50");
    }

    @Test
    void erpForaDoArNaoRevendeOQueJaFoiVendido() {
        ligar();
        pedidoService.confirmarPagamento(pedido);
        doThrow(new ResourceAccessException("fora do ar")).when(erp).lancarMovimento(anyBoolean(), anyLong(), anyLong(), any(), anyLong());

        canal.sincronizar(loja);

        assertThat(integracao("SAIDA")).isEqualTo("PENDENTE");
        assertThat(campo("estoque_quantidade")).isEqualByComparingTo("38");

        // cancelado sem sabermos se o ERP recebeu: estorna depois de confirmar a saída
        pedidoService.cancelar(pedido, new CancelarPedidoRequest("desistiu"));
        doNothing().when(erp).lancarMovimento(anyBoolean(), anyLong(), anyLong(), any(), anyLong());
        canal.sincronizar(loja);
        canal.sincronizar(loja);
        assertThat(integracao("SAIDA")).isEqualTo("ENVIADO");
        assertThat(integracao("ENTRADA")).isEqualTo("ENVIADO");
    }

    @Test
    void vendaRecusadaPeloErpECanceladaNaoGeraEstorno() {
        ligar();
        pedidoService.confirmarPagamento(pedido);
        doThrow(HttpClientErrorException.create(HttpStatus.UNPROCESSABLE_ENTITY, "sem saldo", null, null, null))
                .when(erp).lancarMovimento(anyBoolean(), anyLong(), anyLong(), any(), anyLong());
        assertThat(canal.sincronizar(loja).lancamentosPendentes()).isEqualTo(1);
        assertThat(integracao("SAIDA")).isEqualTo("REJEITADO");

        pedidoService.cancelar(pedido, new CancelarPedidoRequest("sem estoque"));

        assertThat(integracao("SAIDA")).isNull();
        assertThat(integracao("ENTRADA")).isNull();
    }

    @Test
    void vendaPagaGeraTituloECancelamentoODesfaz() {
        when(erp.cliente(55L)).thenReturn(Optional.of(new ErpClient.Cliente(55L)));
        canal.vincularCliente(loja, 55L);
        pedidoService.confirmarPagamento(pedido);
        assertThat(canal.sincronizar(loja).lancamentosPendentes()).isZero();
        verify(erp).lancarTitulo(org.mockito.ArgumentMatchers.eq(pedido), org.mockito.ArgumentMatchers.eq(1L),
                org.mockito.ArgumentMatchers.eq(55L), any(), any(), any());

        pedidoService.cancelar(pedido, new CancelarPedidoRequest("desistiu"));
        doThrow(HttpClientErrorException.create(HttpStatus.CONFLICT, "título com baixa", null, null, null))
                .when(erp).cancelarTitulo(pedido);
        var situacao = canal.sincronizar(loja);

        assertThat(situacao.pendencias()).singleElement()
                .satisfies(p -> assertThat(p.tipo()).isEqualTo("CANCELAMENTO_TITULO"));
    }

    @Test
    void lojaIndependenteNaoFalaComOErp() {
        pedidoService.confirmarPagamento(pedido);
        assertThat(integracao("SAIDA")).isNull();
        verify(erp, never()).lancarMovimento(anyBoolean(), anyLong(), anyLong(), any(), anyLong());
        verify(erp, times(0)).saldoDisponivel(anyLong(), anyLong());
    }

    @Test
    void produtoInativoNoErpNaoEVinculadoESaiDeVenda() {
        ligar();
        when(erp.inativoOuExcluido(100L)).thenReturn(true);

        canal.sincronizar(loja);

        assertThat(campo("estoque_quantidade")).isEqualByComparingTo("2"); // só o que já está reservado
        org.junit.jupiter.api.Assertions.assertThrows(BusinessException.class, () -> canal.vincularProduto(variante, 100L));
    }
}
