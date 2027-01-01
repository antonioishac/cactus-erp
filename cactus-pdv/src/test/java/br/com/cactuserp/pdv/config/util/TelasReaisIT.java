package br.com.cactuserp.pdv.config.util;

import br.com.cactuserp.pdv.PdvApplication;
import br.com.cactuserp.pdv.config.StageManager;
import br.com.cactuserp.pdv.controllers.SelecionarItemController.Variante;
import br.com.cactuserp.pdv.entity.PdvVendaCabecalho;
import br.com.cactuserp.pdv.entity.PdvVendaDetalhe;
import br.com.cactuserp.pdv.entity.TipoOperacaoCaixa;
import br.com.cactuserp.pdv.entity.TipoOperacaoDescontoAcrescimo;
import br.com.cactuserp.pdv.service.dto.ProdutoVenda;
import javafx.application.Platform;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Abre as janelas reais do PDV (controllers + serviços, StageManager de verdade) no schema de teste
 * {@code cactus_pdv_e2e} e grava um PNG de cada uma. Só para olhar: {@code -Dtelas.reais=<pasta sem espaços>}.
 */
@EnabledIfSystemProperty(named = "telas.reais", matches = ".+")
@SpringBootTest(classes = PdvApplication.class, properties = {
        "spring.datasource.url=jdbc:mysql://localhost:3306/cactus_pdv_e2e",
        "spring.datasource.username=root",
        "spring.datasource.password=${DB_PASSWORD}"})
class TelasReaisIT {

    Stage principalStage;
    @Autowired org.springframework.context.ApplicationContext contexto;
    @Autowired StageManager stageManager;
    @Autowired org.springframework.transaction.PlatformTransactionManager tx;
    @Autowired br.com.cactuserp.pdv.repository.PdvVendaCabecalhoRepository cabecalhos;
    @Autowired br.com.cactuserp.pdv.service.VendaService vendaService;
    @Autowired br.com.cactuserp.pdv.service.PdvMovimentoService movimentos;
    @Autowired br.com.cactuserp.pdv.service.ImportadorCadastroErp importador;
    @Autowired br.com.cactuserp.pdv.config.SessaoPdv sessao;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Autowired br.com.cactuserp.pdv.repository.PdvCaixaRepository caixas;
    @Autowired br.com.cactuserp.pdv.repository.PdvOperadorRepository operadores;
    @Autowired br.com.cactuserp.pdv.repository.ProdutoRepository produtos;

    @Test
    void abreAsTelas() throws Exception {
        File pasta = new File(System.getProperty("telas.reais"));
        pasta.mkdirs();
        CompletableFuture<Void> pronto = new CompletableFuture<>();
        try {
            Platform.startup(() -> pronto.complete(null));
        } catch (IllegalStateException jaIniciado) {
            pronto.complete(null);
        }
        pronto.get(20, TimeUnit.SECONDS);
        CompletableFuture<Void> base = new CompletableFuture<>();
        Platform.runLater(() -> {
            Stage principal = new Stage();
            principal.setScene(new javafx.scene.Scene(new javafx.scene.layout.StackPane(), 1024, 700));
            principal.show();
            principalStage = principal;
            stageManager.setPrimaryStage(principal);
            PopupPadrao.instalar();
            base.complete(null);
        });
        base.get(20, TimeUnit.SECONDS);

        VendaSemeada venda = semearVenda();
        try {
        PdvVendaCabecalho cupom = venda.cupom();
        PdvVendaDetalhe item = venda.itens().get(0);
        ProdutoVenda pv = new ProdutoVenda("1", "7891000100103", "LEITE INTEGRAL 1L", new BigDecimal("2"), new BigDecimal("12.50"), new BigDecimal("25.00"), false);

        telaCheia(pasta, "TelaBloqueio", () -> stageManager.showTelaBloqueio(null));
        var sessaoQuiosque = org.mockito.Mockito.mock(br.com.cactuserp.pdv.config.SessaoPdv.class);
        var vendaQuiosque = org.mockito.Mockito.mock(br.com.cactuserp.pdv.service.VendaService.class);
        org.mockito.Mockito.when(sessaoQuiosque.getCupomAtivoOuNulo()).thenReturn(cupom);
        org.mockito.Mockito.when(vendaQuiosque.listarDetalhes(cupom)).thenReturn(venda.itens());
        telaCheia(pasta, "Quiosque", () -> {
            try {
                javafx.fxml.FXMLLoader loader = new javafx.fxml.FXMLLoader(getClass().getResource("/fxml/Quiosque.fxml"));
                loader.setControllerFactory(tipo -> new br.com.cactuserp.pdv.controllers.QuiosqueController(
                        sessaoQuiosque, stageManager,
                        org.mockito.Mockito.mock(br.com.cactuserp.pdv.config.QuiosqueModo.class),
                        org.mockito.Mockito.mock(br.com.cactuserp.pdv.service.QuiosqueService.class),
                        vendaQuiosque,
                        org.mockito.Mockito.mock(br.com.cactuserp.pdv.service.tef.VendaTefOrquestrador.class),
                        org.mockito.Mockito.mock(br.com.cactuserp.pdv.service.EmissaoFiscalService.class),
                        org.mockito.Mockito.mock(br.com.cactuserp.pdv.service.ImpressaoService.class),
                        org.mockito.Mockito.mock(br.com.cactuserp.pdv.service.ComandaVendaService.class),
                        org.mockito.Mockito.mock(br.com.cactuserp.pdv.service.tef.TefComprovanteService.class),
                        org.mockito.Mockito.mock(br.com.cactuserp.pdv.service.LoginService.class),
                        org.mockito.Mockito.mock(br.com.cactuserp.pdv.service.IntervencaoService.class),
                        org.mockito.Mockito.mock(br.com.cactuserp.pdv.service.SupervisaoQuiosqueService.class),
                        org.mockito.Mockito.mock(br.com.cactuserp.pdv.service.ProdutoImagemService.class),
                        org.mockito.Mockito.mock(br.com.cactuserp.pdv.service.OpcaoProdutoService.class),
                        org.mockito.Mockito.mock(br.com.cactuserp.pdv.service.OfertaPdvService.class), 120, 120));
                javafx.scene.Scene cena = new javafx.scene.Scene(loader.load(), 1024, 700);
                cena.getStylesheets().add(getClass().getResource("/fxml/styles/Quiosque.css").toExternalForm());
                principalStage.setScene(cena);
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
        });
        telaCheia(pasta, "VendaAoEntrar", () -> stageManager.showPdv4Scene());
        // o PDV pergunta o que fazer com o cupom em aberto: Enter retoma
        Platform.runLater(() -> Window.getWindows().stream()
                .filter(w -> w instanceof Stage s && s.isShowing() && s.getModality() != javafx.stage.Modality.NONE)
                .toList()
                .forEach(w -> javafx.event.Event.fireEvent(w.getScene().getRoot(), new javafx.scene.input.KeyEvent(
                        javafx.scene.input.KeyEvent.KEY_PRESSED, "", "", javafx.scene.input.KeyCode.ENTER,
                        false, false, false, false))));
        telaCheia(pasta, "VendaComItens", () -> { });
        telaCheia(pasta, "Encerramento", () -> stageManager.showEncerramentoVenda(cupom.getValorTotalDocumento()));
        telaCheia(pasta, "Login", () -> stageManager.showLoginScene());
        telaCheia(pasta, "ConsultaProduto", () -> stageManager.showConsultaProduto());
        telaCheia(pasta, "ConsultaCupom", () -> stageManager.showConsultaCupom());
        telaCheia(pasta, "SincronizacaoErp", () -> stageManager.showSincronizacaoErp());
        foto(pasta, "MenuPrincipal", () -> stageManager.showMenuPrincipal());
        foto(pasta, "RelatorioZ", () -> {
            try {
                javafx.fxml.FXMLLoader loader = new javafx.fxml.FXMLLoader(getClass().getResource("/fxml/RelatorioZ.fxml"));
                loader.setControllerFactory(contexto::getBean);
                javafx.scene.Parent raiz = loader.load();
                Stage janela = new Stage();
                janela.initModality(javafx.stage.Modality.APPLICATION_MODAL);
                janela.setScene(new javafx.scene.Scene(raiz, 650.0, 780));
                janela.showAndWait();
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
        });
        foto(pasta, "DescontoAcrescimo", () -> stageManager.showDescontoAcrescimo(item, TipoOperacaoDescontoAcrescimo.values()[0], x -> { }));
        foto(pasta, "Devolucao", () -> stageManager.showDevolucao(item, () -> { }));
        foto(pasta, "OperacaoCaixa_sangria", () -> stageManager.showOperacaoCaixa(TipoOperacaoCaixa.values()[0]));
        foto(pasta, "OperacaoCaixa_suprimento", () -> stageManager.showOperacaoCaixa(TipoOperacaoCaixa.values()[TipoOperacaoCaixa.values().length - 1]));
        foto(pasta, "SelecionarItem", () -> stageManager.showSelecionarItem(List.of(pv), "Selecionar item", "Escolha o item", "Confirmar", Variante.values()[0], x -> { }));
        foto(pasta, "RecuperarCupom", () -> stageManager.showRecuperarCupom(cupom, r -> { }));
        foto(pasta, "FecharMovimento", () -> stageManager.showFecharMovimento(() -> { }));
        } finally {
            vendaService.cancelarCupom(venda.cupom());
            jdbc.update("UPDATE PDV_MOVIMENTO SET STATUS_MOVIMENTO = 'F' WHERE ID = ?", venda.movimento());
            sessao.limparCupom();
            sessao.encerrarSessao();
        }
    }

    record VendaSemeada(PdvVendaCabecalho cupom, List<PdvVendaDetalhe> itens, long movimento) {}

    /** Movimento aberto e um cupom com quantidade, nome comprido e adicionais: o schema de teste pode estar vazio. */
    private VendaSemeada semearVenda() throws Exception {
        var operador = operador("caixa.tatiane", "O");
        var gerente = operador("gerente.marcos", "G");
        if (caixas.count() == 0) {
            jdbc.update("INSERT INTO PDV_CAIXA (NOME) VALUES ('CAIXA IT 1')");
        }
        var caixa = caixas.findAllByOrderByNomeAsc().get(0);
        jdbc.update("UPDATE PDV_MOVIMENTO SET STATUS_MOVIMENTO = 'F' WHERE ID_PDV_CAIXA = ? AND STATUS_MOVIMENTO <> 'F'", caixa.getId());
        var mov = movimentos.abrirMovimento(operador, caixa, gerente, new BigDecimal("100.00"), "PDV-TELAS");
        sessao.iniciarSessao(mov);
        PdvVendaCabecalho cupom = vendaService.abrirCupomSeNaoExistir(mov);
        sessao.setCupomAtivo(cupom);
        vendaService.adicionarItem(cupom, produto(9200001, "LEITE INTEGRAL UHT TIPO A EMBALAGEM 1 LITRO", "6.49"),
                new BigDecimal("12"));
        vendaService.adicionarItemComOpcoes(cupom, produto(9200002, "HAMBURGUER ARTESANAL DA CASA", "28.90"), BigDecimal.ONE,
                new br.com.cactuserp.pdv.service.OpcaoProdutoService.Selecao(new BigDecimal("7.50"),
                        "Bacon em dobro, queijo cheddar, sem cebola, ponto bem passado"));
        vendaService.adicionarItem(cupom, produto(9200003, "REFRIGERANTE LATA", "5.00"), new BigDecimal("2"));
        var itens = new org.springframework.transaction.support.TransactionTemplate(tx).execute(st -> {
            var lista = vendaService.listarDetalhes(cupom);
            lista.forEach(d -> org.hibernate.Hibernate.initialize(d.getProduto()));
            return lista;
        });
        return new VendaSemeada(cabecalhos.findById(cupom.getId()).orElseThrow(), itens, mov.getId());
    }

    private br.com.cactuserp.pdv.entity.PdvOperador operador(String login, String nivel) {
        return operadores.findByLogin(login).orElseGet(() -> {
            jdbc.update("INSERT INTO COLABORADOR (NOME, NIVEL_AUTORIZACAO) VALUES (?, ?)", login, nivel);
            jdbc.update("INSERT INTO PDV_OPERADOR (ID_COLABORADOR, LOGIN, SENHA) VALUES (LAST_INSERT_ID(), ?, 'x')", login);
            return operadores.findByLogin(login).orElseThrow();
        });
    }

    private br.com.cactuserp.pdv.entity.Produto produto(long idErp, String nome, String preco) throws Exception {
        if (jdbc.queryForObject("SELECT COUNT(*) FROM PRODUTO WHERE ID_ERP = ?", Integer.class, idErp) == 0) {
            jdbc.update("INSERT INTO PRODUTO_TIPO (DESCRICAO) SELECT 'TIPO IT' FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM PRODUTO_TIPO)");
            jdbc.update("INSERT INTO TRIBUT_GRUPO_TRIBUTARIO (DESCRICAO) SELECT 'GRUPO IT' FROM DUAL "
                    + "WHERE NOT EXISTS (SELECT 1 FROM TRIBUT_GRUPO_TRIBUTARIO)");
            var json = new com.fasterxml.jackson.databind.ObjectMapper();
            importador.importarProduto(json.valueToTree(java.util.Map.of("id", idErp, "nome", nome, "descricaoPdv", nome,
                    "produtoUnidadeSigla", "UN", "valorVenda", new BigDecimal(preco), "quantidadeEstoque", 1000,
                    "situacao", "ATIVO")));
        }
        return produtos.findById(jdbc.queryForObject("SELECT ID FROM PRODUTO WHERE ID_ERP = ?", Long.class, idErp)).orElseThrow();
    }

    /** Abre a janela (modal), tira o retrato assim que aparece e fecha. */
    private void foto(File pasta, String nome, Runnable abre) throws Exception {
        CompletableFuture<String> fim = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                Platform.runLater(() -> {
                    try {
                        List<Window> janelas = new ArrayList<>(Window.getWindows());
                        Window alvo = null;
                        for (Window w : janelas) {
                            if (w.isShowing() && w instanceof Stage s && s.getModality() != javafx.stage.Modality.NONE) {
                                alvo = w;
                            }
                        }
                        if (alvo == null) {
                            fim.complete("sem janela modal");
                            return;
                        }
                        WritableImage img = alvo.getScene().snapshot(null);
                        BufferedImage bi = new BufferedImage((int) img.getWidth(), (int) img.getHeight(), BufferedImage.TYPE_INT_ARGB);
                        for (int x = 0; x < bi.getWidth(); x++) {
                            for (int y = 0; y < bi.getHeight(); y++) {
                                bi.setRGB(x, y, img.getPixelReader().getArgb(x, y));
                            }
                        }
                        ImageIO.write(bi, "png", new File(pasta, nome + ".png"));
                        fim.complete("ok");
                        ((Stage) alvo).close();
                    } catch (Throwable t) {
                        fim.complete("erro " + t);
                    }
                });
                abre.run();
            } catch (Throwable t) {
                fim.complete("erro ao abrir " + t + " | causa: " + causaRaiz(t));
            }
        });
        System.out.println("TELA-REAL " + nome + " -> " + fim.get(30, TimeUnit.SECONDS));
    }

    /** Telas que trocam a cena da janela principal (não são modais). */
    private void telaCheia(File pasta, String nome, Runnable abre) throws Exception {
        CompletableFuture<String> fim = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                abre.run();
                Platform.runLater(() -> Platform.runLater(() -> {
                    try {
                        WritableImage img = principalStage.getScene().snapshot(null);
                        BufferedImage bi = new BufferedImage((int) img.getWidth(), (int) img.getHeight(), BufferedImage.TYPE_INT_ARGB);
                        for (int x = 0; x < bi.getWidth(); x++) {
                            for (int y = 0; y < bi.getHeight(); y++) {
                                bi.setRGB(x, y, img.getPixelReader().getArgb(x, y));
                            }
                        }
                        ImageIO.write(bi, "png", new File(pasta, nome + ".png"));
                        fim.complete("ok");
                    } catch (Throwable t) {
                        fim.complete("erro " + t);
                    }
                }));
            } catch (Throwable t) {
                fim.complete("erro ao abrir " + t + " | causa: " + causaRaiz(t));
            }
        });
        System.out.println("TELA-REAL " + nome + " -> " + fim.get(30, TimeUnit.SECONDS));
    }

    private static String causaRaiz(Throwable t) {
        Throwable r = t;
        while (r.getCause() != null) {
            r = r.getCause();
        }
        return r.toString();
    }
}
