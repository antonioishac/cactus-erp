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
}
