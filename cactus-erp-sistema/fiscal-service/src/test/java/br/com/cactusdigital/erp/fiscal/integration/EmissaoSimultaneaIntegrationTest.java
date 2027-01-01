package br.com.cactusdigital.erp.fiscal.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.fiscal.client.CadastroClient;
import br.com.cactusdigital.erp.fiscal.client.VendaClient;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.sefaz.EmissorNfe;
import br.com.cactusdigital.erp.fiscal.sefaz.RetornoSefazNfe;
import br.com.cactusdigital.erp.fiscal.service.NotaFiscalEletronicaService;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Vários cliques em "emitir" transmitem a NF-e à SEFAZ uma vez só. */
@Testcontainers
@SpringBootTest
class EmissaoSimultaneaIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @MockitoBean CadastroClient cadastroClient;
    @MockitoBean VendaClient vendaClient;
    @MockitoBean EmissorNfe emissorNfe;

    @MockitoBean br.com.cactusdigital.erp.fiscal.sefaz.EmissorCte emissorCte;
    @MockitoBean br.com.cactusdigital.erp.fiscal.sefaz.EmissorMdfe emissorMdfe;

    @Autowired br.com.cactusdigital.erp.fiscal.service.CteCabecalhoService cteService;
    @Autowired br.com.cactusdigital.erp.fiscal.service.MdfeCabecalhoService mdfeService;
    @Autowired JdbcTemplate jdbc;
    @Autowired NotaFiscalEletronicaService service;

    @Test
    void emissoesSimultaneasTransmitemUmaVez() throws Exception {
        jdbc.update("""
                INSERT INTO nota_fiscal_eletronica
                    (venda_id, empresa_id, cliente_id, modelo, valor_total, situacao, data_criacao, data_atualizacao)
                VALUES (900, 1, 1, '55', 10, 'RASCUNHO', NOW(6), NOW(6))
                """);
        long id = jdbc.queryForObject("SELECT MAX(id) FROM nota_fiscal_eletronica", Long.class);
        EmpresaFiscalDTO emitente = mock(EmpresaFiscalDTO.class);
        when(cadastroClient.buscarEmpresa(any())).thenReturn(emitente);
        when(vendaClient.buscarVenda(any())).thenReturn(mock(br.com.cactusdigital.erp.fiscal.client.dto.VendaClienteDTO.class));
        when(cadastroClient.buscarFormaPagamento(any())).thenReturn(mock(br.com.cactusdigital.erp.fiscal.client.dto.FormaPagamentoFiscalDTO.class));
        when(emissorNfe.autorizar(any(), any(), any(), any(), any(), any())).thenAnswer(chamada -> {
            Thread.sleep(300);
            return new RetornoSefazNfe(RetornoSefazNfe.Resultado.AUTORIZADA, "1".repeat(44), "135", "100", "Autorizado", null);
        });

        ExecutorService pool = Executors.newFixedThreadPool(4);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Boolean>> respostas = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            respostas.add(pool.submit(() -> {
                largada.await();
                try {
                    service.emitir(id);
                    return true;
                } catch (br.com.cactusdigital.erp.common.exception.ConflictException e) {
                    return false;
                }
            }));
        }
        largada.countDown();
        int aceitas = 0;
        for (Future<Boolean> r : respostas) {
            aceitas += r.get() ? 1 : 0;
        }
        pool.shutdown();

        assertThat(aceitas).isEqualTo(1);
        verify(emissorNfe, times(1)).autorizar(any(), any(), any(), any(), any(), any());
    }

    /** Queda no meio do envio: ENVIADA recusa reenvio enquanto a reserva vale; vencida, retoma com a mesma data de emissão. */
    @Test
    void retomaTransmissaoInterrompidaSemPrenderConexao() {
        jdbc.update("""
                INSERT INTO nota_fiscal_eletronica
                    (venda_id, empresa_id, cliente_id, modelo, serie, numero, valor_total, situacao, data_emissao,
                     transmissao_token, transmissao_em, data_criacao, data_atualizacao)
                VALUES (901, 1, 1, '55', '1', 7, 10, 'ENVIADA', '2026-01-02 03:04:05', UUID(), UTC_TIMESTAMP(6), NOW(6), NOW(6))
                """);
        long id = jdbc.queryForObject("SELECT MAX(id) FROM nota_fiscal_eletronica", Long.class);
        EmpresaFiscalDTO emitente = mock(EmpresaFiscalDTO.class);
        when(cadastroClient.buscarEmpresa(any())).thenReturn(emitente);
        when(vendaClient.buscarVenda(any())).thenReturn(mock(br.com.cactusdigital.erp.fiscal.client.dto.VendaClienteDTO.class));
        when(cadastroClient.buscarFormaPagamento(any())).thenReturn(mock(br.com.cactusdigital.erp.fiscal.client.dto.FormaPagamentoFiscalDTO.class));

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.emitir(id))
                .isInstanceOf(br.com.cactusdigital.erp.common.exception.ConflictException.class);

        jdbc.update("UPDATE nota_fiscal_eletronica SET transmissao_em = '2026-01-02 03:04:05' WHERE id = ?", id);
        java.util.concurrent.atomic.AtomicReference<java.time.Instant> enviada = new java.util.concurrent.atomic.AtomicReference<>();
        when(emissorNfe.autorizar(any(), any(), any(), any(), any(), any())).thenAnswer(chamada -> {
            assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            enviada.set(chamada.<br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronica>getArgument(0).getDataEmissao());
            return new RetornoSefazNfe(RetornoSefazNfe.Resultado.AUTORIZADA, "2".repeat(44), "135", "100", "Autorizado", null);
        });

        var resposta = service.emitir(id);

        assertThat(resposta.situacao()).isEqualTo(br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal.AUTORIZADA);
        assertThat(enviada.get()).isBefore(java.time.Instant.parse("2026-02-01T00:00:00Z"));
        assertThat(jdbc.queryForObject("SELECT transmissao_token FROM nota_fiscal_eletronica WHERE id = ?", String.class, id)).isNull();
    }

    /** CT-e e MDF-e saem da transação com as coleções carregadas e gravam o retorno. */
    @Test
    void emiteCteEMdfeComDocumentosCarregados() {
        jdbc.update("""
                INSERT INTO cte_cabecalho (venda_id, empresa_id, cliente_id, transportadora_id, tomador, situacao, data_criacao, data_atualizacao)
                VALUES (902, 1, 1, 1, 'REMETENTE', 'RASCUNHO', NOW(6), NOW(6))
                """);
        long cteId = jdbc.queryForObject("SELECT MAX(id) FROM cte_cabecalho", Long.class);
        jdbc.update("INSERT INTO cte_componente (cte_cabecalho_id, nome, valor, data_criacao, data_atualizacao) VALUES (?, 'FRETE', 5, NOW(6), NOW(6))", cteId);
        jdbc.update("INSERT INTO mdfe_cabecalho (empresa_id, uf, situacao, data_criacao, data_atualizacao) VALUES (1, 'SP', 'RASCUNHO', NOW(6), NOW(6))");
        long mdfeId = jdbc.queryForObject("SELECT MAX(id) FROM mdfe_cabecalho", Long.class);
        jdbc.update("INSERT INTO mdfe_documento_vinculado (mdfe_cabecalho_id, cte_cabecalho_id, data_criacao, data_atualizacao) VALUES (?, ?, NOW(6), NOW(6))", mdfeId, cteId);
        EmpresaFiscalDTO emitente = mock(EmpresaFiscalDTO.class);
        when(cadastroClient.buscarEmpresa(any())).thenReturn(emitente);
        when(emissorCte.autorizar(any(), any(), any(), any(), any(), any())).thenReturn(new br.com.cactusdigital.erp.fiscal.sefaz.RetornoCte(
                br.com.cactusdigital.erp.fiscal.sefaz.RetornoCte.Resultado.AUTORIZADO, "3".repeat(44), "135", "100", "Autorizado"));
        when(emissorMdfe.autorizar(any(), any(), any())).thenThrow(new br.com.cactusdigital.erp.fiscal.sefaz.FalhaComunicacaoSefazException(null, new java.io.IOException("timeout")));

        assertThat(cteService.emitir(cteId).situacao()).isEqualTo(br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal.AUTORIZADA);
        assertThat(mdfeService.emitir(mdfeId).situacao()).isEqualTo(br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal.ERRO);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cte_componente WHERE cte_cabecalho_id = ?", Integer.class, cteId)).isEqualTo(1);

        // ERRO pode ter sido autorizado sem resposta: não exclui. Rascunho exclui e solta o CT-e.
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> mdfeService.excluir(mdfeId))
                .isInstanceOf(br.com.cactusdigital.erp.common.exception.ConflictException.class);
        jdbc.update("UPDATE mdfe_cabecalho SET situacao = 'RASCUNHO' WHERE id = ?", mdfeId);
        mdfeService.excluir(mdfeId);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mdfe_documento_vinculado WHERE mdfe_cabecalho_id = ?", Integer.class, mdfeId)).isZero();
    }
}
