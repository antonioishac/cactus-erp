package br.com.cactusdigital.erp.cadastro.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.cactusdigital.erp.cadastro.dto.PrecoCompraRequest;
import br.com.cactusdigital.erp.cadastro.dto.ProdutoCodigoBarrasDTO;
import br.com.cactusdigital.erp.cadastro.dto.ProdutoRequest;
import br.com.cactusdigital.erp.cadastro.dto.ProdutoResponse;
import br.com.cactusdigital.erp.cadastro.service.ProdutoService;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import br.com.cactusdigital.erp.cadastro.dto.DisponibilidadeFilialDTO;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Vários códigos de barras por produto: busca, único entre produtos e reedição sem violar o índice. */
@Testcontainers
@SpringBootTest
class ProdutoCodigoBarrasIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired ProdutoService service;
    @Autowired br.com.cactusdigital.erp.cadastro.service.DisponibilidadeFilialService disponibilidade;
    @Autowired org.springframework.jdbc.core.simple.JdbcClient jdbc;

    @Test
    void cadastraBuscaRegravaERecusaDuplicado() {
        List<ProdutoResponse> seed = service.listar(null, null, null, null, null, null, PageRequest.of(0, 1)).getContent();
        ProdutoResponse a = seed.get(0);
        var novo = pedido(a, null);
        ProdutoResponse b = service.criar(new ProdutoRequest(novo.produtoUnidadeId(), null, novo.produtoSubgrupoId(), null,
                null, "EMB-TESTE", "OUTRO PRODUTO", null, null, novo.ncmId(), null, novo.grupoTributarioId(), null, null,
                null, false, null, null, null, null, null, null, null, null, a.valorVenda(), null, null, a.situacao(), List.of(), List.of(), null));
        var caixa = new ProdutoCodigoBarrasDTO("17891000100100", new BigDecimal("12"), "Caixa com 12");

        service.atualizar(a.id(), pedido(a, List.of(caixa)));
        service.atualizar(a.id(), pedido(a, List.of(caixa, new ProdutoCodigoBarrasDTO("999999", BigDecimal.TEN, null))));
        service.atualizar(a.id(), pedido(a, null));

        var achados = service.listar(null, null, "17891000100100", null, null, null, PageRequest.of(0, 5)).getContent();
        assertThat(achados).extracting(ProdutoResponse::id).containsExactly(a.id());
        assertThat(achados.getFirst().codigosBarras()).hasSize(2);
        assertThatThrownBy(() -> service.atualizar(b.id(), pedido(b, List.of(caixa)))).isInstanceOf(ConflictException.class);
    }

    @Test
    void semPermissaoDeCustoPreservaOValorGravado() {
        ProdutoResponse p = service.listar(null, null, null, null, null, null, PageRequest.of(0, 1)).getContent().get(0);
        service.atualizarPrecoCompra(p.id(), new PrecoCompraRequest(new BigDecimal("7"), new BigDecimal("8")));
        SecurityContextHolder.clearContext();

        var salvo = service.atualizar(p.id(), pedido(p.semCusto(), null));

        assertThat(salvo.valorCompra()).isEqualByComparingTo("7");
        assertThat(salvo.valorCusto()).isEqualByComparingTo("8");
    }

    @Autowired br.com.cactusdigital.erp.cadastro.service.ReajustePrecoService reajuste;
    @Autowired br.com.cactusdigital.erp.cadastro.service.HistoricoPrecoService historico;

    @Test
    void historicoGuardaSoMudancasDePreco() {
        ProdutoResponse p = service.listar(null, null, null, null, null, null, PageRequest.of(0, 1)).getContent().get(0);
        var preco = new br.com.cactusdigital.erp.cadastro.dto.PrecoVendaRequest(new BigDecimal("33"));
        service.atualizarPrecoVenda(p.id(), preco);
        int antes = historico.listar(p.id()).size();
        service.atualizarPrecoVenda(p.id(), preco);

        assertThat(historico.listar(p.id())).hasSize(antes);
        assertThat(historico.listar(p.id()).getFirst().precoNovo()).isEqualByComparingTo("33");
    }

    @Test
    void reajusteSimulaSemGravarEAplicaComFinalDeCentavos() {
        ProdutoResponse p = service.listar(null, null, null, null, null, null, PageRequest.of(0, 1)).getContent().get(0);
        service.atualizarPrecoVenda(p.id(), new br.com.cactusdigital.erp.cadastro.dto.PrecoVendaRequest(new BigDecimal("10")));

        var previa = reajuste.reajustar(new br.com.cactusdigital.erp.cadastro.dto.ReajustePrecoRequest(
                p.nome(), null, null, false, new BigDecimal("15"), 90, true));
        assertThat(previa.itens()).anySatisfy(i -> assertThat(i.precoNovo()).isEqualByComparingTo("11.90"));
        assertThat(service.buscarPorId(p.id()).valorVenda()).isEqualByComparingTo("10");

        reajuste.reajustar(new br.com.cactusdigital.erp.cadastro.dto.ReajustePrecoRequest(
                p.nome(), null, null, false, new BigDecimal("15"), 90, false));
        assertThat(service.buscarPorId(p.id()).valorVenda()).isEqualByComparingTo("11.90");
    }

    @Test
    void disponivelPorPadraoEDesligaSoNaFilial() {
        ProdutoResponse p = service.listar(null, null, null, null, null, null, PageRequest.of(0, 1)).getContent().get(0);
        Long empresa = jdbc.sql("SELECT MIN(id) FROM empresa").query(Long.class).single();
        assertThat(disponibilidade.consultar(p.id(), empresa).disponivel()).isTrue();

        disponibilidade.definir(p.id(), new DisponibilidadeFilialDTO(empresa, false));
        disponibilidade.definir(p.id(), new DisponibilidadeFilialDTO(empresa, false));

        assertThat(disponibilidade.indisponiveis(empresa, List.of(p.id()))).containsExactly(p.id());
        assertThat(disponibilidade.indisponiveis(empresa + 1000, List.of(p.id()))).isEmpty();
        disponibilidade.definir(p.id(), new DisponibilidadeFilialDTO(empresa, true));
        assertThat(disponibilidade.consultar(p.id(), empresa).disponivel()).isTrue();
    }

    private static ProdutoRequest pedido(ProdutoResponse p, List<ProdutoCodigoBarrasDTO> codigos) {
        return new ProdutoRequest(p.produtoUnidadeId(), p.produtoMarcaId(), p.produtoSubgrupoId(), p.produtoTipoId(),
                p.gtin(), p.codigoInterno(), p.nome(), p.descricao(), p.descricaoPdv(), p.ncmId(), p.cestId(),
                p.grupoTributarioId(), p.tipoItemSped(), p.iat(), p.ippt(), p.exigeVerificacaoIdade(),
                p.controlaLote(), p.controlaValidade(), p.controlaSerie(),
                p.totalizadorParcial(), p.codigoBalanca(), p.pafPSt(), p.valorCusto(), p.valorCompra(), p.valorVenda(),
                p.estoqueMinimo(), p.estoqueMaximo(), p.situacao(), p.faixasPreco(), p.imagens(), codigos);
    }
}
