package br.com.cactuserp.pdv.config.util;

import br.com.cactuserp.pdv.PdvApplication;
import br.com.cactuserp.pdv.config.SessaoPdv;
import br.com.cactuserp.pdv.config.StageManager;
import br.com.cactuserp.pdv.entity.Produto;
import br.com.cactuserp.pdv.repository.PdvCaixaRepository;
import br.com.cactuserp.pdv.repository.PdvOperadorRepository;
import br.com.cactuserp.pdv.repository.ProdutoRepository;
import br.com.cactuserp.pdv.service.ContaAbertaService;
import br.com.cactuserp.pdv.service.ErpSincronizacaoClient;
import br.com.cactuserp.pdv.service.ImportadorCadastroErp;
import br.com.cactuserp.pdv.service.OpcaoProdutoService;
import br.com.cactuserp.pdv.service.PdvMovimentoService;
import br.com.cactuserp.pdv.service.VendaService;
import com.fasterxml.jackson.databind.ObjectMapper;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * Percorre pelo teclado os diálogos de venda em espera, vendedor, orçamento, ações da conta, couvert e adicionais
 * (tela real, schema {@code cactus_pdv_e2e}, ERP simulado) e grava um PNG de cada um: {@code -Dtelas.reais=<pasta>}.
 */
@EnabledIfSystemProperty(named = "telas.reais", matches = ".+")
@SpringBootTest(classes = PdvApplication.class, properties = {
        "spring.datasource.url=jdbc:mysql://localhost:3306/cactus_pdv_e2e",
        "spring.datasource.username=root",
        "spring.datasource.password=${DB_PASSWORD}",
        "spring.datasource.hikari.maximum-pool-size=3",
        "cactus.pdv.sync.loja-id=1",
        "cactus.pdv.couvert.produto=7890000000017"})
class TelasFluxosIT {

    @Autowired StageManager stageManager;
    @Autowired VendaService vendaService;
    @Autowired PdvMovimentoService movimentos;
    @Autowired ContaAbertaService contas;
    @Autowired ImportadorCadastroErp importador;
    @Autowired SessaoPdv sessao;
    @Autowired JdbcTemplate jdbc;
    @Autowired PdvCaixaRepository caixas;
    @Autowired PdvOperadorRepository operadores;
    @Autowired ProdutoRepository produtos;
    @Autowired br.com.cactuserp.pdv.controllers.ContaSalaoAcoes acoes;
    @Autowired OpcaoProdutoService opcoes;
    @Autowired br.com.cactuserp.pdv.service.OfertaPdvService ofertas;
    @Autowired br.com.cactuserp.pdv.service.SupervisaoQuiosqueService supervisao;
    @Autowired br.com.cactuserp.pdv.controllers.SupervisaoQuiosqueJanela janelaSupervisao;
    @Autowired org.springframework.context.ApplicationContext contexto;
    @MockitoBean ErpSincronizacaoClient erp;

    Stage principal;
    File pasta;

    @Test
    void percorreOsDialogos() throws Exception {
        pasta = new File(System.getProperty("telas.reais"));
        pasta.mkdirs();
        ObjectMapper json = new ObjectMapper();
        when(erp.configurado()).thenReturn(true);
        when(erp.get(eq("/api/v1/sync/vendedores"), anyMap())).thenReturn(json.valueToTree(List.of(
                Map.of("id", 7, "nome", "Ana Paula Ferreira"), Map.of("id", 8, "nome", "Bruno Lima"))));
        when(erp.get(contains("orcamento"), anyMap())).thenReturn(json.valueToTree(List.of(
                Map.of("id", 5, "codigo", "ORC-0005", "vendedorId", 7, "vendedorNome", "Ana Paula Ferreira",
                        "valorTotal", 17, "itens", List.of()))));
        when(erp.post(anyString(), org.mockito.ArgumentMatchers.any())).thenThrow(new IllegalStateException("ERP de teste"));

        if (jdbc.queryForObject("SELECT COUNT(*) FROM LOJA_CONFIGURACAO", Integer.class) == 0) {
            jdbc.update("INSERT INTO LOJA_CONFIGURACAO (TIPO_ESTABELECIMENTO) VALUES ('RESTAURANTE')");
        }
        jdbc.update("UPDATE LOJA_CONFIGURACAO SET PERMITE_MESAS = 'S'");
        iniciarJavaFx();
        var operador = operador("caixa.tatiane", "O");
        var gerente = operador("gerente.marcos", "G");
        if (caixas.count() == 0) {
            jdbc.update("INSERT INTO PDV_CAIXA (NOME) VALUES ('CAIXA IT 1')");
        }
        var caixa = caixas.findAllByOrderByNomeAsc().get(0);
        jdbc.update("UPDATE PDV_MOVIMENTO SET STATUS_MOVIMENTO = 'F' WHERE ID_PDV_CAIXA = ? AND STATUS_MOVIMENTO <> 'F'", caixa.getId());
        var mov = movimentos.abrirMovimento(operador, caixa, gerente, new BigDecimal("100.00"), "PDV-FLUXOS");
        sessao.iniciarSessao(mov);
        Produto couvert = produto(9200004, "COUVERT ARTISTICO", "8.00", "7890000000017");
        Produto burger = produto(9200002, "HAMBURGUER ARTESANAL DA CASA", "28.90", null);
        jdbc.update("DELETE FROM OPCAO_CATALOGO WHERE ID_ERP_PRODUTO = 9200002");
        jdbc.update("INSERT INTO OPCAO_CATALOGO (ID_ERP_PRODUTO, GRUPOS) VALUES (9200002, ?)", json.writeValueAsString(List.of(
                Map.of("nome", "Adicionais", "minEscolhas", 0, "maxEscolhas", 3, "regraPreco", "SOMA", "opcoes", List.of(
                        Map.of("nome", "Bacon em dobro", "preco", 5), Map.of("nome", "Queijo cheddar", "preco", 2.5),
                        Map.of("nome", "Sem cebola", "preco", 0))))));
        jdbc.update("UPDATE PDV_VENDA_CABECALHO SET STATUS_VENDA = 'C' WHERE EM_ESPERA_DESDE IS NOT NULL AND STATUS_VENDA = 'E'");
        var cupom = vendaService.abrirCupomSeNaoExistir(mov);
        sessao.setCupomAtivo(cupom);
        jdbc.update("DELETE FROM OFERTA_CATALOGO");
        jdbc.update("INSERT INTO OFERTA_CATALOGO (ID, DADOS) VALUES (1, ?)", json.writeValueAsString(Map.of(
                "nome", "Leve 3 pague 2", "tipo", "LEVE_PAGUE", "pagueQuantidade", 2,
                "itens", List.of(Map.of("produtoErpId", 9200002, "quantidade", 3)))));
        vendaService.adicionarItem(cupom, burger, new BigDecimal("3"));
        ofertas.aplicar(cupom);
        try {
            noFx(() -> stageManager.showPdv4Scene());
            for (int i = 0; i < 40 && perguntarFx(TelasFluxosIT::modais).isEmpty(); i++) Thread.sleep(500);
            foto("recuperar_cupom", perguntarFx(TelasFluxosIT::modais).get(0).getScene());
            System.out.println("TELA-FLUXO foco: " + perguntarFx(() -> String.valueOf(modais().get(0).getScene().getFocusOwner())));
            teclar(KeyCode.ENTER, false, false); // retoma o cupom em aberto
            System.out.println("TELA-FLUXO modais apos ENTER: " + perguntarFx(TelasFluxosIT::modais).size());
            foto("venda_retomada", principal.getScene());
            esperarDialogo("vendedor", () -> tecla(KeyCode.D, true, false));
            esperarDialogo("vendedor_item", () -> tecla(KeyCode.D, true, true));
            esperarDialogo("orcamentos", () -> tecla(KeyCode.O, true, false));
            esperarDialogo("espera_pausar", () -> tecla(KeyCode.E, true, false));
            vendaService.colocarEmEspera(sessao.getCupomAtivoOuNulo(), "senhora de azul");
            jdbc.update("UPDATE PDV_VENDA_CABECALHO SET EM_ESPERA_DESDE = DATE_SUB(NOW(), INTERVAL 30 DAY) WHERE ID = ?", cupom.getId());
            sessao.limparCupom();
            noFx(() -> stageManager.showPdv4Scene());
            esperarDialogo("espera_lista", () -> tecla(KeyCode.E, true, false));
            vendaService.retomarDaEspera(cupom.getId(), mov);

            jdbc.update("INSERT INTO MESA (NUMERO, SETOR, CAPACIDADE, SITUACAO) SELECT 977, 'IT', 4, 'A' FROM DUAL "
                    + "WHERE NOT EXISTS (SELECT 1 FROM MESA WHERE NUMERO = 977)");
            jdbc.update("UPDATE CONTA_ABERTA SET STATUS = 'X' WHERE ID_MESA = (SELECT ID FROM MESA WHERE NUMERO = 977) "
                    + "AND STATUS <> 'X'");
            var conta = contas.abrirContaMesa(977, operador);
            contas.lancarItem(conta, burger, BigDecimal.ONE, null, null, operador);
            Long idConta = conta.getId();
            noFx(() -> stageManager.showLancamentoMesa(idConta, () -> { }));
            foto("mesa_lancamento", principal.getScene());
            esperarDialogo("mesa_acoes", () -> disparar(principal.getScene(), KeyCode.F2, false, false));
            // abertos direto: de dentro do menu F2 o JavaFX não atende runLater do teste até o diálogo fechar
            esperarDialogo("mesa_couvert", () -> org.springframework.test.util.ReflectionTestUtils.invokeMethod(acoes, "couvert", idConta));
            esperarDialogo("mesa_adicionais", () -> acoes.escolherOpcoes(burger));
            esperarDialogo("comanda_cozinha", () -> acoes.enviarProducao(idConta));
            var grupos = opcoes.grupos(burger.getId());
            esperarDialogo("quiosque_opcoes", () -> OpcoesToqueDialog.pedir(principal, burger.getDescricaoPdv(), grupos));
            esperarDialogo("quiosque_sem_codigo", () -> ProdutoSemCodigoDialog.pedir(principal, List.of(burger, couvert),
                    Map.of(), (id, pronta) -> null));
            jdbc.update("UPDATE CONTA_ABERTA SET STATUS = 'X' WHERE ID = ?", idConta);
            liberacaoRemotaNoQuiosque();
            preVendaSemCaixaAberto(operador);
        } catch (Exception e) {
            e.printStackTrace();
            throw e;
        } finally {
            jdbc.update("DELETE FROM OFERTA_CATALOGO");
            vendaService.buscarCupomAberto(mov).ifPresent(vendaService::cancelarCupom);
            jdbc.update("UPDATE PDV_MOVIMENTO SET STATUS_MOVIMENTO = 'F' WHERE ID = ?", mov.getId());
            sessao.limparCupom();
            sessao.encerrarSessao();
        }
    }

    /** O quiosque pede atendente; a resposta vinda da fila fecha o diálogo dele sozinho. */
    private void liberacaoRemotaNoQuiosque() throws Exception {
        jdbc.update("UPDATE PDV_PEDIDO_ASSISTENCIA SET STATUS = 'X' WHERE STATUS = 'P'");
        var loader = new javafx.fxml.FXMLLoader(getClass().getResource("/fxml/Quiosque.fxml"));
        loader.setControllerFactory(contexto::getBean);
        noFx(() -> {
            try {
                principal.getScene().setRoot(loader.load());
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
        Object quiosque = loader.getController();
        CompletableFuture<Boolean> autorizado = new CompletableFuture<>();
        Platform.runLater(() -> autorizado.complete(org.springframework.test.util.ReflectionTestUtils
                .invokeMethod(quiosque, "autorizar", "Venda restrita: conferir a idade.")));
        Thread.sleep(2500);
        var pedidos = supervisao.pendentes();
        org.assertj.core.api.Assertions.assertThat(pedidos).hasSize(1);
        noFx(() -> janelaSupervisao.abrir(principal));
        Stage fila = perguntarFx(() -> Window.getWindows().stream().filter(w -> w instanceof Stage s
                && "Autoatendimento".equals(s.getTitle())).map(w -> (Stage) w).findFirst().orElseThrow());
        foto("supervisao_quiosque", fila.getScene());
        noFx(fila::close);
        org.assertj.core.api.Assertions.assertThat(supervisao.responder(pedidos.get(0).id(), true, "gerente.marcos")).isTrue();
        org.assertj.core.api.Assertions.assertThat(autorizado.get(15, TimeUnit.SECONDS)).isTrue();
        org.assertj.core.api.Assertions.assertThat(perguntarFx(TelasFluxosIT::modais)).isEmpty();
        org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject("SELECT OPERADOR_LIBERADOR FROM PDV_INTERVENCAO "
                + "ORDER BY ID DESC LIMIT 1", String.class)).isEqualTo("gerente.marcos");
        org.assertj.core.api.Assertions.assertThat(supervisao.responder(pedidos.get(0).id(), false, "outro")).isFalse();
    }

    /** Sem caixa aberto, F10 abre as comandas (pré-venda) e o resto continua bloqueado. */
    private void preVendaSemCaixaAberto(br.com.cactuserp.pdv.entity.PdvOperador operador) throws Exception {
        sessao.encerrarSessao();
        sessao.iniciarSessaoApenasOperador(operador);
        noFx(() -> {
            stageManager.resetarPdv();
            stageManager.showPdv4Scene();
        });
        Thread.sleep(1500);
        foto("modo_restrito", principal.getScene());
        var antes = perguntarFx(() -> principal.getScene().getRoot());
        noFx(() -> tecla(KeyCode.F10, false, false));
        Thread.sleep(1500);
        org.assertj.core.api.Assertions.assertThat(perguntarFx(() -> principal.getScene().getRoot())).isNotSameAs(antes);
        foto("pre_venda_comandas", principal.getScene());
    }

    private void iniciarJavaFx() throws Exception {
        CompletableFuture<Void> pronto = new CompletableFuture<>();
        try {
            Platform.startup(() -> pronto.complete(null));
        } catch (IllegalStateException jaIniciado) {
            pronto.complete(null);
        }
        pronto.get(20, TimeUnit.SECONDS);
        noFx(() -> {
            Platform.setImplicitExit(false);
            principal = new Stage();
            principal.setScene(new Scene(new javafx.scene.layout.StackPane(), 1024, 700));
            principal.show();
            stageManager.setPrimaryStage(principal);
            PopupPadrao.instalar();
        });
    }

    private void noFx(Runnable r) throws Exception {
        CompletableFuture<Void> fim = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                r.run();
                fim.complete(null);
            } catch (Throwable t) {
                fim.completeExceptionally(t);
            }
        });
        fim.get(30, TimeUnit.SECONDS);
    }

    private <T> T perguntarFx(Supplier<T> s) throws Exception {
        CompletableFuture<T> fim = new CompletableFuture<>();
        Platform.runLater(() -> fim.complete(s.get()));
        try {
            return fim.get(30, TimeUnit.SECONDS);
        } catch (java.util.concurrent.TimeoutException e) {
            Thread.getAllStackTraces().entrySet().stream().filter(t -> t.getKey().getName().startsWith("JavaFX"))
                    .forEach(t -> System.out.println("TELA-STACK " + java.util.Arrays.toString(t.getValue())));
            throw e;
        }
    }

    private static List<Stage> modais() {
        return Window.getWindows().stream()
                .filter(w -> w instanceof Stage s && s.isShowing() && s.getModality() != Modality.NONE)
                .map(w -> (Stage) w).toList();
    }

    private void tecla(KeyCode codigo, boolean ctrl, boolean shift) {
        disparar(principal.getScene(), codigo, ctrl, shift);
    }

    private static void disparar(Scene cena, KeyCode codigo, boolean ctrl, boolean shift) {
        javafx.scene.Node alvo = cena.getFocusOwner() != null ? cena.getFocusOwner() : cena.getRoot();
        Event.fireEvent(alvo, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", codigo, shift, ctrl, false, false));
    }

    /** Sem {@code showAndWait} no teste: a tecla vai para a fila do JavaFX e o diálogo abre num laço aninhado. */
    private void teclar(KeyCode codigo, boolean ctrl, boolean shift) throws Exception {
        Thread.sleep(1500);
        Platform.runLater(() -> {
            List<Stage> abertas = modais();
            if (!abertas.isEmpty()) {
                Scene cena = abertas.get(abertas.size() - 1).getScene();
                Event.fireEvent(cena.getRoot(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", codigo, shift, ctrl, false, false));
            }
        });
        Thread.sleep(1500);
    }

    private void esperarDialogo(String nome, Runnable abre, KeyCode... depois) throws Exception {
        Platform.runLater(abre);
        Thread.sleep(2000);
        for (KeyCode k : depois) {
            teclar(k, false, false);
        }
        Stage alvo = perguntarFx(() -> modais().isEmpty() ? null : modais().get(modais().size() - 1));
        if (alvo == null) {
            System.out.println("TELA-FLUXO " + nome + " -> SEM DIALOGO");
            return;
        }
        foto(nome, alvo.getScene());
        noFx(() -> modais().forEach(Stage::close));
        Thread.sleep(500);
        noFx(() -> modais().forEach(Stage::close));
    }

    private void foto(String nome, Scene cena) throws Exception {
        gravar(nome, perguntarFx(() -> cena.snapshot(null)));
    }

    private void gravar(String nome, WritableImage img) {
        BufferedImage bi = new BufferedImage((int) img.getWidth(), (int) img.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < bi.getWidth(); x++) {
            for (int y = 0; y < bi.getHeight(); y++) {
                bi.setRGB(x, y, img.getPixelReader().getArgb(x, y));
            }
        }
        try {
            ImageIO.write(bi, "png", new File(pasta, nome + ".png"));
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        System.out.println("TELA-FLUXO " + nome + " -> ok");
    }

    private br.com.cactuserp.pdv.entity.PdvOperador operador(String login, String nivel) {
        return operadores.findByLogin(login).orElseGet(() -> {
            jdbc.update("INSERT INTO COLABORADOR (NOME, NIVEL_AUTORIZACAO) VALUES (?, ?)", login, nivel);
            jdbc.update("INSERT INTO PDV_OPERADOR (ID_COLABORADOR, LOGIN, SENHA) VALUES (LAST_INSERT_ID(), ?, 'x')", login);
            return operadores.findByLogin(login).orElseThrow();
        });
    }

    private Produto produto(long idErp, String nome, String preco, String gtin) throws Exception {
        if (jdbc.queryForObject("SELECT COUNT(*) FROM PRODUTO WHERE ID_ERP = ?", Integer.class, idErp) == 0) {
            var dados = new java.util.HashMap<String, Object>(Map.of("id", idErp, "nome", nome, "descricaoPdv", nome,
                    "produtoUnidadeSigla", "UN", "valorVenda", new BigDecimal(preco), "quantidadeEstoque", 1000,
                    "situacao", "ATIVO"));
            if (gtin != null) dados.put("gtin", gtin);
            importador.importarProduto(new ObjectMapper().valueToTree(dados));
        }
        if (gtin != null) jdbc.update("UPDATE PRODUTO SET GTIN = ? WHERE ID_ERP = ?", gtin, idErp);
        return produtos.findById(jdbc.queryForObject("SELECT ID FROM PRODUTO WHERE ID_ERP = ?", Long.class, idErp)).orElseThrow();
    }
}
