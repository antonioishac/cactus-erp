package br.com.cactuserp.pdv.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactuserp.pdv.PdvApplication;
import br.com.cactuserp.pdv.config.SessaoPdv;
import br.com.cactuserp.pdv.entity.PdvCaixa;
import br.com.cactuserp.pdv.entity.PdvMovimento;
import br.com.cactuserp.pdv.entity.PdvOperador;
import br.com.cactuserp.pdv.entity.PdvVendaCabecalho;
import br.com.cactuserp.pdv.entity.Produto;
import br.com.cactuserp.pdv.entity.SimNao;
import br.com.cactuserp.pdv.entity.TipoPagamento;
import br.com.cactuserp.pdv.repository.PdvCaixaRepository;
import br.com.cactuserp.pdv.repository.PdvOperadorRepository;
import br.com.cactuserp.pdv.repository.ProdutoRepository;
import br.com.cactuserp.pdv.repository.TipoPagamentoRepository;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Retomada de venda após queda: a venda em andamento já é persistida item a item (cupom status A). Simula a queda
 * descartando TODO o estado em memória (sessão) e prova, contra o schema {@code cactus_pdv_e2e}, que o cupom, os
 * itens e o total são recuperados no "reinício", que dá para continuar vendendo nele e que ele finaliza normalmente.
 */
@EnabledIfEnvironmentVariable(named = "DB_PASSWORD", matches = ".+")
@SpringBootTest(classes = PdvApplication.class, properties = {
        "spring.datasource.url=jdbc:mysql://localhost:3306/cactus_pdv_e2e",
        "spring.datasource.username=root",
        "spring.datasource.password=${DB_PASSWORD}",
        "spring.datasource.hikari.maximum-pool-size=3"})
class RetomadaVendaIT {

    @Autowired VendaService vendaService;
    @Autowired PdvMovimentoService movimentoService;
    @Autowired FechamentoMovimentoService fechamentoService;
    @Autowired SessaoPdv sessao;
    @Autowired JdbcTemplate jdbc;
    @Autowired PdvCaixaRepository caixaRepo;
    @Autowired PdvOperadorRepository operadorRepo;
    @Autowired ProdutoRepository produtoRepo;
    @Autowired TipoPagamentoRepository formaRepo;

    PdvOperador operador;
    PdvOperador gerente;
    PdvMovimento mov;
    Produto produto;

    @BeforeEach
    void abrir() {
        operador = operadorRepo.findByLogin("caixa.tatiane").orElseThrow();
        gerente = operadorRepo.findByLogin("gerente.marcos").orElseThrow();
        PdvCaixa caixa = caixaRepo.findAllByOrderByNomeAsc().get(0);
        jdbc.update("UPDATE PDV_MOVIMENTO SET STATUS_MOVIMENTO = 'F' WHERE ID_PDV_CAIXA = ? AND STATUS_MOVIMENTO <> 'F'", caixa.getId());
        mov = movimentoService.abrirMovimento(operador, caixa, gerente, new BigDecimal("50.00"), "PDV-RETOMADA");
        sessao.iniciarSessao(mov);
        produto = produtoRepo.findAll().stream()
                .filter(p -> p.getValorVenda() != null && p.getValorVenda().signum() > 0 && p.getValorVenda().compareTo(new BigDecimal("50")) < 0)
                .findFirst().orElseThrow();
    }

    @AfterEach
    void fechar() {
        try {
            vendaService.buscarCupomAberto(mov).ifPresent(vendaService::cancelarCupom);
            fechamentoService.fecharMovimento(mov, mov.getValorFundoInicial(), gerente);
        } catch (RuntimeException e) {
            jdbc.update("UPDATE PDV_MOVIMENTO SET STATUS_MOVIMENTO = 'F' WHERE ID = ?", mov.getId());
        } finally {
            sessao.limparCupom();
            sessao.encerrarSessao();
        }
    }

    @Test
    void vendaEmAndamentoSobreviveAQuedaEPodeSerRetomadaEFinalizada() {
        PdvVendaCabecalho cupom = vendaService.abrirCupomSeNaoExistir(mov);
        sessao.setCupomAtivo(cupom);
        vendaService.adicionarItem(cupom, produto, new BigDecimal("2"));
        Long id = cupom.getId();
        BigDecimal totalAntes = total(id);

        // "queda de energia": some todo o estado em memória
        sessao.limparCupom();

        // "reabertura": o PDV procura cupom A no movimento e oferece retomar
        PdvVendaCabecalho recuperado = vendaService.buscarCupomAberto(mov).orElseThrow();
        assertThat(recuperado.getId()).isEqualTo(id);
        var itens = vendaService.listarDetalhes(recuperado).stream().filter(d -> d.getCancelado() == SimNao.N).toList();
        assertThat(itens).hasSize(1);
        assertThat(itens.get(0).getQuantidade()).isEqualByComparingTo("2");
        assertThat(recuperado.getValorTotalDocumento()).isEqualByComparingTo(totalAntes);
        assertThat(vendaService.abrirCupomSeNaoExistir(mov).getId()).as("não abre cupom novo, reutiliza").isEqualTo(id);

        // continua vendendo no cupom retomado e finaliza
        sessao.setCupomAtivo(recuperado);
        vendaService.adicionarItem(recuperado, produto, new BigDecimal("1"));
        BigDecimal total = total(id);
        assertThat(total).isGreaterThan(totalAntes);
        TipoPagamento dinheiro = formaRepo.findAll().stream().filter(f -> "01".equals(f.getCodigo())).findFirst().orElseThrow();
        PdvVendaCabecalho fechada = vendaService.finalizarVenda(recuperado,
                List.of(new VendaService.PagamentoLancado(dinheiro, total)));
        assertThat(fechada.getStatusVenda().name()).isEqualTo("F");
        assertThat(vendaService.buscarCupomAberto(mov)).isEmpty();
    }

    private BigDecimal total(Long id) {
        return jdbc.queryForObject("SELECT COALESCE(VALOR_TOTAL_DOCUMENTO,0) FROM PDV_VENDA_CABECALHO WHERE ID = ?", BigDecimal.class, id);
    }
}
