package br.com.cactuserp.pdv.controllers;

import br.com.cactuserp.pdv.entity.Produto;
import br.com.cactuserp.pdv.service.OpcaoProdutoService;
import br.com.cactuserp.pdv.service.ProdutoService;
import br.com.cactuserp.pdv.config.SessaoPdv;
import br.com.cactuserp.pdv.config.StageManager;
import br.com.cactuserp.pdv.entity.ContaAberta;
import br.com.cactuserp.pdv.entity.ContaAbertaItem;
import br.com.cactuserp.pdv.entity.ContaAbertaParte;
import br.com.cactuserp.pdv.entity.ModoDivisaoConta;
import br.com.cactuserp.pdv.entity.PdvOperador;
import br.com.cactuserp.pdv.entity.StatusParteConta;
import br.com.cactuserp.pdv.service.ComandaProducaoFormatter;
import br.com.cactuserp.pdv.service.ContaAbertaService;
import br.com.cactuserp.pdv.service.DivisaoContaService;
import br.com.cactuserp.pdv.service.EscPosBuilder;
import br.com.cactuserp.pdv.service.ImpressaoService;
import br.com.cactuserp.pdv.service.IntegracaoContaPdvService;
import br.com.cactuserp.pdv.service.LoginService;
import br.com.cactuserp.pdv.service.PreContaFormatter;
import br.com.cactuserp.pdv.service.TipoPagamentoService;
import br.com.cactuserp.pdv.service.dto.TipoPagamentoDTO;
import br.com.cactuserp.pdv.config.util.AutorizacaoGerencialDialog;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextInputDialog;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Ações de salão sobre uma conta aberta (mesa/comanda), compartilhadas pelas telas de Lançamento: pré-conta,
 * taxa de serviço, dividir conta, transferir itens e juntar contas. Só orquestra diálogos; a regra está nos services.
 * A autorização gerencial usa o diálogo existente ({@link AutorizacaoGerencialDialog}).
 */
@Component
public class ContaSalaoAcoes {

    private static final Logger LOGGER = LoggerFactory.getLogger(ContaSalaoAcoes.class);
    private static final NumberFormat MOEDA = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR"));

    private final ContaAbertaService contaService;
    private final DivisaoContaService divisaoService;
    private final IntegracaoContaPdvService integracaoService;
    private final ImpressaoService impressaoService;
    private final TipoPagamentoService tipoPagamentoService;
    private final LoginService loginService;
    private final SessaoPdv sessaoPdv;
    private final StageManager stageManager;
    private final String impressoraCozinha;
    private final OpcaoProdutoService opcaoService;
    private final br.com.cactuserp.pdv.service.OfertaPdvService ofertaService;
    private final ProdutoService produtoService;
    private final String produtoCouvert;

    public ContaSalaoAcoes(ContaAbertaService contaService, DivisaoContaService divisaoService,
                           IntegracaoContaPdvService integracaoService, ImpressaoService impressaoService,
                           TipoPagamentoService tipoPagamentoService, LoginService loginService,
                           SessaoPdv sessaoPdv, StageManager stageManager,
                           @Value("${cactus.pdv.pedidos-loja.impressora-cozinha:}") String impressoraCozinha,
                           OpcaoProdutoService opcaoService, br.com.cactuserp.pdv.service.OfertaPdvService ofertaService, ProdutoService produtoService,
                           @Value("${cactus.pdv.couvert.produto:}") String produtoCouvert) {
        this.impressoraCozinha = impressoraCozinha;
        this.opcaoService = opcaoService;
        this.ofertaService = ofertaService;
        this.produtoService = produtoService;
        this.produtoCouvert = produtoCouvert.trim();
        this.contaService = contaService;
        this.divisaoService = divisaoService;
        this.integracaoService = integracaoService;
        this.impressaoService = impressaoService;
        this.tipoPagamentoService = tipoPagamentoService;
        this.loginService = loginService;
        this.sessaoPdv = sessaoPdv;
        this.stageManager = stageManager;
    }

    /** Autorização de gerente/supervisor (diálogo existente). */
    public Optional<PdvOperador> autorizar(String contexto) {
        return AutorizacaoGerencialDialog.pedir(loginService, contexto);
    }

    // ------------------------------------------------------------------ menu

    /** Menu de ações da conta (F2). {@code aoMudar} recarrega a tela chamadora. */
    public void abrirMenu(Long idConta, Runnable aoMudar) {
        Dialog<Void> dlg = new Dialog<>();
        dlg.setTitle("Ações da conta");
        ContaAberta conta = contaService.buscarComItens(idConta).orElseThrow();
        dlg.setHeaderText("Conta " + rotulo(conta) + " — " + MOEDA.format(conta.getValorTotal()));
        VBox box = new VBox(8);
        box.setPadding(new Insets(10));
        Button bPre = botao("1  Pré-conta (imprimir / ver)");
        Button bTaxa = botao("2  Taxa de serviço: " + (conta.cobraTaxaServico()
                ? "COBRANDO " + conta.getTaxaServicoPercentual().stripTrailingZeros().toPlainString() + "% (desligar)"
                : "NÃO cobrada (ligar)"));
        Button bDiv = botao("3  Dividir a conta");
        Button bTransf = botao("4  Transferir itens para outra conta");
        Button bJuntar = botao("5  Juntar com outra conta");
        int pendentes = ComandaProducaoFormatter.pendentes(conta).size();
        Button bProd = botao("6  Enviar para cozinha/bar (" + pendentes + ")");
        bProd.setDisable(pendentes == 0);
        Button bCouvert = botao("7  Lançar couvert");
        bCouvert.setDisable(produtoCouvert.isEmpty());
        box.getChildren().addAll(bPre, bTaxa, bDiv, bTransf, bJuntar, bProd, bCouvert);
        dlg.getDialogPane().setContent(box);
        dlg.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        bPre.setOnAction(e -> { dlg.close(); preConta(idConta); });
        bTaxa.setOnAction(e -> { dlg.close(); alternarTaxa(idConta, !conta.cobraTaxaServico(), aoMudar); });
        bDiv.setOnAction(e -> { dlg.close(); dividir(idConta, aoMudar); });
        bTransf.setOnAction(e -> { dlg.close(); transferir(idConta, aoMudar); });
        bJuntar.setOnAction(e -> { dlg.close(); juntar(idConta, aoMudar); });
        bProd.setOnAction(e -> { dlg.close(); enviarProducao(idConta); });
        bCouvert.setOnAction(e -> { dlg.close(); guardado(() -> couvert(idConta)); });
        dlg.getDialogPane().addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, ev -> {
            switch (ev.getCode()) {
                case DIGIT1, NUMPAD1 -> bPre.fire();
                case DIGIT2, NUMPAD2 -> bTaxa.fire();
                case DIGIT3, NUMPAD3 -> bDiv.fire();
                case DIGIT4, NUMPAD4 -> bTransf.fire();
                case DIGIT5, NUMPAD5 -> bJuntar.fire();
                case DIGIT6, NUMPAD6 -> bProd.fire();
                case DIGIT7, NUMPAD7 -> bCouvert.fire();
                default -> { }
            }
        });
        dlg.showAndWait();
        aoMudar.run();
    }

    // ------------------------------------------------------------------ adicionais / couvert

    /** Atualiza a cópia das opções do delivery sem travar a tela; sem ERP, vale a última. */
    public void atualizarOpcoes() {
        ofertaService.atualizarEmSegundoPlano();
        if (!opcaoService.configurado()) return;
        java.util.concurrent.CompletableFuture.runAsync(opcaoService::atualizar).exceptionally(e -> {
            LOGGER.warn("Opções do delivery não atualizadas: {}", e.toString());
            return null;
        });
    }

    /** Pergunta, só pelo teclado, os adicionais do produto; vazio = o operador desistiu do item. */
    public Optional<OpcaoProdutoService.Selecao> escolherOpcoes(Produto produto) {
        List<OpcaoProdutoService.Grupo> grupos = opcaoService.grupos(produto.getId());
        List<List<OpcaoProdutoService.Opcao>> escolhas = new ArrayList<>();
        for (OpcaoProdutoService.Grupo g : grupos) {
            StringBuilder texto = new StringBuilder(g.nome()).append(g.min() == g.max() ? " (escolha " : " (de ").append(g.min() == g.max() ? "" : g.min() + " a ")
                    .append(g.max()).append(g.cobraSoOMaior() ? ", cobra o mais caro" : "").append(")");
            for (int i = 0; i < g.opcoes().size(); i++) {
                OpcaoProdutoService.Opcao o = g.opcoes().get(i);
                texto.append('\n').append(i + 1).append(" - ").append(o.nome());
                if (o.preco().signum() > 0) texto.append("  + ").append(MOEDA.format(o.preco()));
            }
            String erro = null;
            while (true) {
                TextInputDialog d = new TextInputDialog();
                d.setTitle("Adicionais");
                d.setHeaderText((erro == null ? "" : erro + "\n\n") + texto);
                d.setContentText("Números (ex: 1,3):");
                Optional<String> digitado = d.showAndWait();
                if (digitado.isEmpty()) return Optional.empty();
                try {
                    escolhas.add(OpcaoProdutoService.escolher(g, digitado.get()));
                    break;
                } catch (IllegalArgumentException e) {
                    erro = e.getMessage();
                }
            }
        }
        return Optional.of(OpcaoProdutoService.montar(grupos, escolhas));
    }

    /** Couvert é um produto do cadastro, lançado uma vez por pessoa e sem comanda de cozinha. */
    private void couvert(Long idConta) {
        Produto produto = produtoService.buscarPorCodigoBarras(produtoCouvert)
                .map(ProdutoService.LeituraCodigo::produto)
                .or(() -> produtoCouvert.matches("\\d{1,9}")
                        ? produtoService.buscarPorCodigoBalanca(Integer.valueOf(produtoCouvert)) : Optional.empty())
                .orElseThrow(() -> new IllegalStateException("Produto do couvert não encontrado: " + produtoCouvert));
        ContaAberta conta = contaService.buscarComItens(idConta).orElseThrow();
        TextInputDialog t = new TextInputDialog(
                conta.getNumeroPessoas() == null ? "1" : String.valueOf(conta.getNumeroPessoas()));
        t.setHeaderText("Couvert " + MOEDA.format(produto.getValorVenda()) + " — quantas pessoas?");
        Optional<String> n = t.showAndWait();
        if (n.isEmpty()) return;
        BigDecimal pessoas = lerValor(n.get());
        if (pessoas.signum() <= 0 || pessoas.stripTrailingZeros().scale() > 0) {
            throw new IllegalArgumentException("Informe o número de pessoas.");
        }
        contaService.lancarItem(conta, produto, pessoas, null, null, sessaoPdv.getOperadorAtual(),
                OpcaoProdutoService.Selecao.NENHUMA, true);
    }

    // ------------------------------------------------------------------ produção

    /** Imprime na cozinha/bar o que ainda não foi enviado; só marca o que saiu (ou o que o operador anotou). */
    public void enviarProducao(Long idConta) {
        ContaAberta conta = contaService.buscarComItens(idConta).orElseThrow();
        List<ContaAbertaItem> itens = ComandaProducaoFormatter.pendentes(conta);
        if (itens.isEmpty()) return;
        List<String> linhas = ComandaProducaoFormatter.linhas(conta, itens, java.time.LocalDateTime.now());
        EscPosBuilder b = new EscPosBuilder().inicializar();
        for (String s : linhas) b.linha(s);
        b.novaLinha().novaLinha().cortarPapel();
        boolean saiu = false;
        try {
            saiu = impressaoService.imprimirEm(sessaoPdv.getCaixaAtual(), impressoraCozinha, b.build());
        } catch (RuntimeException e) {
            LOGGER.warn("Comanda de produção não impressa: {}", e.toString());
        }
        if (!saiu) {
            Alert a = new Alert(Alert.AlertType.CONFIRMATION,
                    String.join("\n", linhas) + "\n\nA comanda não foi impressa. Marcar como enviada (anotada à mão)?");
            a.setHeaderText("Impressora indisponível");
            if (a.showAndWait().filter(ButtonType.OK::equals).isEmpty()) return;
        }
        contaService.marcarEnviadosProducao(idConta, itens.stream().map(ContaAbertaItem::getId).toList());
    }

    // ------------------------------------------------------------------ pré-conta / taxa

    public void preConta(Long idConta) {
        ContaAberta conta = contaService.buscarComItens(idConta).orElseThrow();
        String loja = contaService.obterConfiguracao().getNomeFantasia();
        List<String> linhas = PreContaFormatter.linhas(conta, divisaoService.listarPartes(idConta), loja);
        EscPosBuilder b = new EscPosBuilder().inicializar();
        for (String s : linhas) b.linha(s);
        b.novaLinha().cortarPapel();
        try {
            impressaoService.imprimirBytes(sessaoPdv.getCaixaAtual(), b.build());
        } catch (RuntimeException e) {
            LOGGER.warn("Pré-conta não impressa: {}", e.toString());
        }
        TextArea area = new TextArea(String.join("\n", linhas));
        area.setEditable(false);
        area.setFont(Font.font("Consolas", 13));
        area.setPrefColumnCount(PreContaFormatter.COLUNAS + 2);
        area.setPrefRowCount(Math.min(24, linhas.size() + 1));
        Alert a = new Alert(Alert.AlertType.INFORMATION);
        a.setTitle("Pré-conta");
        a.setHeaderText("Pré-conta enviada à impressora (se configurada)");
        a.getDialogPane().setContent(area);
        a.showAndWait();
    }

    private void alternarTaxa(Long idConta, boolean aplicar, Runnable aoMudar) {
        try {
            contaService.definirTaxaServico(idConta, aplicar);
            aoMudar.run();
        } catch (RuntimeException e) {
            erro(e);
        }
    }

    // ------------------------------------------------------------------ transferir / juntar

    private void transferir(Long idConta, Runnable aoMudar) {
        ContaAberta conta = contaService.buscarComItens(idConta).orElseThrow();
        List<ContaAbertaItem> livres = conta.getItens().stream().filter(ContaAbertaItem::estaAtivoELivre).toList();
        if (livres.isEmpty()) { aviso("Não há itens livres para transferir."); return; }
        Optional<ContaAberta> destino = escolherOutraConta(idConta, "Transferir para qual conta?");
        if (destino.isEmpty()) return;
        ListView<ContaAbertaItem> lista = listaItens(livres);
        Dialog<ButtonType> d = new Dialog<>();
        d.setTitle("Transferir itens");
        d.setHeaderText("Marque os itens para " + rotulo(destino.get()) + " (CTRL/SHIFT para vários)");
        d.getDialogPane().setContent(lista);
        d.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        if (d.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
        try {
            contaService.transferirItens(idConta, lista.getSelectionModel().getSelectedItems().stream()
                    .map(ContaAbertaItem::getId).toList(), destino.get().getId());
            aoMudar.run();
        } catch (RuntimeException e) {
            erro(e);
        }
    }

    private void juntar(Long idConta, Runnable aoMudar) {
        Optional<ContaAberta> outra = escolherOutraConta(idConta, "Juntar qual conta NESTA?");
        if (outra.isEmpty()) return;
        Alert c = new Alert(Alert.AlertType.CONFIRMATION, "Todos os itens de " + rotulo(outra.get())
                + " passam para esta conta e aquela é encerrada. Continuar?", ButtonType.YES, ButtonType.NO);
        if (c.showAndWait().orElse(ButtonType.NO) != ButtonType.YES) return;
        try {
            contaService.juntarContas(idConta, outra.get().getId(), sessaoPdv.getOperadorAtual());
            aoMudar.run();
        } catch (RuntimeException e) {
            erro(e);
        }
    }

    private Optional<ContaAberta> escolherOutraConta(Long idAtual, String titulo) {
        List<ContaAberta> outras = contaService.listarContasAtivas().stream()
                .filter(c -> !c.getId().equals(idAtual)
                        && c.getStatus() == br.com.cactuserp.pdv.entity.StatusContaAberta.A)
                .toList();
        if (outras.isEmpty()) { aviso("Não há outra conta aberta."); return Optional.empty(); }
        return escolher(titulo, outras, ContaSalaoAcoes::rotulo);
    }

    // ------------------------------------------------------------------ dividir

    public void dividir(Long idConta, Runnable aoMudar) {
        Dialog<Void> dlg = new Dialog<>();
        dlg.setTitle("Dividir a conta");
        ListView<ContaAbertaParte> lista = new ListView<>();
        lista.setPrefHeight(220);
        lista.setCellFactory(lv -> new javafx.scene.control.ListCell<>() {
            @Override
            protected void updateItem(ContaAbertaParte p, boolean empty) {
                super.updateItem(p, empty);
                setText(empty || p == null ? null : descreverParte(p));
            }
        });
        Label cab = new Label();
        Button bItens = botao("_1 Por itens…");
        Button bIgual = botao("_2 Partes iguais…");
        Button bValor = botao("_3 Valor livre…");
        Button bReceber = botao("_4 Receber parte…");
        Button bCaixa = botao("_5 Enviar parte ao caixa");
        Button bEstorno = botao("_6 Estornar parte");
        Runnable atualizar = () -> {
            ContaAberta c = contaService.buscarComItens(idConta).orElseThrow();
            List<ContaAbertaParte> partes = divisaoService.listarPartes(idConta);
            lista.setItems(FXCollections.observableArrayList(partes));
            cab.setText("Conta " + rotulo(c) + " — total " + MOEDA.format(c.getValorTotal())
                    + (c.cobraTaxaServico() ? " (c/ serviço " + MOEDA.format(c.getValorTaxaServico()) + ")" : "")
                    + "  |  saldo a dividir " + MOEDA.format(divisaoService.saldoADividir(c)));
        };
        atualizar.run();

        bItens.setOnAction(e -> guardado(() -> { novaParteItens(idConta); atualizar.run(); }));
        bIgual.setOnAction(e -> guardado(() -> {
            TextInputDialog t = new TextInputDialog("2");
            t.setHeaderText("Dividir o saldo em quantas pessoas?");
            t.showAndWait().ifPresent(n -> {
                divisaoService.dividirIgualmente(idConta, Integer.parseInt(n.trim()), sessaoPdv.getOperadorAtual());
                atualizar.run();
            });
        }));
        bValor.setOnAction(e -> guardado(() -> {
            TextInputDialog nome = new TextInputDialog("Cliente");
            nome.setHeaderText("Nome/identificação da parte");
            Optional<String> rot = nome.showAndWait();
            if (rot.isEmpty()) return;
            TextInputDialog v = new TextInputDialog();
            v.setHeaderText("Valor desta parte (R$)");
            v.showAndWait().ifPresent(txt -> {
                divisaoService.criarParteValor(idConta, rot.get(), lerValor(txt), sessaoPdv.getOperadorAtual());
                atualizar.run();
            });
        }));
        bReceber.setOnAction(e -> guardado(() -> { receber(lista.getSelectionModel().getSelectedItem()); atualizar.run(); }));
        bCaixa.setOnAction(e -> guardado(() -> {
            ContaAbertaParte p = lista.getSelectionModel().getSelectedItem();
            if (p == null) throw new IllegalArgumentException("Selecione a parte.");
            if (!p.ehPorItens()) throw new IllegalStateException(
                    "Partes iguais/valor são pagas no fechamento da conta no caixa (F8 Buscar conta).");
            integracaoService.importarParteParaCupom(p.getId());
            dlg.close();
            stageManager.voltarAoPdvComCupomImportado();
        }));
        bEstorno.setOnAction(e -> guardado(() -> { estornar(lista.getSelectionModel().getSelectedItem()); atualizar.run(); }));

        VBox box = new VBox(8, cab, lista, new HBox(8, bItens, bIgual, bValor), new HBox(8, bReceber, bCaixa, bEstorno));
        box.setPadding(new Insets(10));
        dlg.getDialogPane().setContent(box);
        dlg.getDialogPane().setPrefWidth(820);
        dlg.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dlg.showAndWait();
        aoMudar.run();
    }

    private void novaParteItens(Long idConta) {
        ContaAberta c = contaService.buscarComItens(idConta).orElseThrow();
        List<ContaAbertaItem> livres = c.getItens().stream().filter(ContaAbertaItem::estaAtivoELivre).toList();
        if (livres.isEmpty()) throw new IllegalStateException("Todos os itens já pertencem a uma parte.");
        TextInputDialog nome = new TextInputDialog("Cliente");
        nome.setHeaderText("Nome/identificação da parte");
        Optional<String> rot = nome.showAndWait();
        if (rot.isEmpty()) return;
        ListView<ContaAbertaItem> lv = listaItens(livres);
        Dialog<ButtonType> d = new Dialog<>();
        d.setTitle("Itens da parte");
        d.setHeaderText("Marque os itens de " + rot.get() + " (CTRL/SHIFT para vários)");
        d.getDialogPane().setContent(lv);
        d.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        if (d.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
        divisaoService.criarParteItens(idConta, rot.get(), lv.getSelectionModel().getSelectedItems().stream()
                .map(ContaAbertaItem::getId).toList(), sessaoPdv.getOperadorAtual());
    }

    private void receber(ContaAbertaParte p) {
        if (p == null) throw new IllegalArgumentException("Selecione a parte.");
        List<TipoPagamentoDTO> formas = tipoPagamentoService.listAllPayments();
        Optional<TipoPagamentoDTO> forma = escolher("Forma de pagamento de " + p.getRotulo() + " ("
                + MOEDA.format(p.getValorTotal()) + ")", formas, TipoPagamentoDTO::getDescricao);
        if (forma.isEmpty()) return;
        TextInputDialog t = new TextInputDialog(
                p.getValorTotal().setScale(2, java.math.RoundingMode.HALF_UP).toPlainString().replace('.', ','));
        t.setHeaderText("Valor entregue pelo cliente (troco calculado)");
        Optional<String> rec = t.showAndWait();
        if (rec.isEmpty()) return;
        ContaAbertaParte r = divisaoService.receberParte(p.getId(), forma.get().getId(), lerValor(rec.get()));
        if (r.getValorTroco() != null && r.getValorTroco().signum() > 0) {
            aviso("Troco de " + r.getRotulo() + ": " + MOEDA.format(r.getValorTroco()));
        }
    }

    private void estornar(ContaAbertaParte p) {
        if (p == null) throw new IllegalArgumentException("Selecione a parte.");
        PdvOperador gerente = null;
        String just = null;
        if (p.getStatus() == StatusParteConta.F) {
            Optional<PdvOperador> g = autorizar("Estornar parte já faturada (cancela o cupom) exige gerente.");
            if (g.isEmpty()) return;
            gerente = g.get();
            TextInputDialog t = new TextInputDialog();
            t.setHeaderText("Justificativa (mínimo 15 caracteres)");
            Optional<String> j = t.showAndWait();
            if (j.isEmpty()) return;
            just = j.get();
        } else {
            Alert c = new Alert(Alert.AlertType.CONFIRMATION, "Estornar a parte '" + p.getRotulo() + "'?",
                    ButtonType.YES, ButtonType.NO);
            if (c.showAndWait().orElse(ButtonType.NO) != ButtonType.YES) return;
        }
        divisaoService.estornarParte(p.getId(), sessaoPdv.getOperadorAtual(), gerente, just);
    }

    // ------------------------------------------------------------------ helpers

    private String descreverParte(ContaAbertaParte p) {
        String modo = p.getModo() == ModoDivisaoConta.I ? "Itens" : p.getModo() == ModoDivisaoConta.E ? "Igual" : "Valor";
        String st = switch (p.getStatus()) {
            case P -> "pendente";
            case A -> "no caixa";
            case Q -> "recebida" + (p.getValorTroco() != null && p.getValorTroco().signum() > 0
                    ? " (troco " + MOEDA.format(p.getValorTroco()) + ")" : "");
            case F -> "FATURADA";
            case X -> "estornada";
        };
        return p.getNumero() + ". " + p.getRotulo() + " [" + modo + "] " + MOEDA.format(p.getValorTotal())
                + (p.getValorServico().signum() > 0 ? " (serviço " + MOEDA.format(p.getValorServico()) + ")" : "")
                + " — " + st;
    }

    private ListView<ContaAbertaItem> listaItens(List<ContaAbertaItem> itens) {
        ListView<ContaAbertaItem> lv = new ListView<>(FXCollections.observableArrayList(itens));
        lv.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        lv.setPrefHeight(300);
        lv.setCellFactory(l -> new javafx.scene.control.ListCell<>() {
            @Override
            protected void updateItem(ContaAbertaItem it, boolean empty) {
                super.updateItem(it, empty);
                setText(empty || it == null ? null : it.getQuantidade().stripTrailingZeros().toPlainString()
                        + " x " + it.getDescricao() + "  " + MOEDA.format(it.getValorTotal()));
            }
        });
        return lv;
    }

    private static <T> Optional<T> escolher(String titulo, List<T> itens, java.util.function.Function<T, String> rot) {
        List<String> nomes = new ArrayList<>();
        for (int i = 0; i < itens.size(); i++) nomes.add((i + 1) + " - " + rot.apply(itens.get(i)));
        ChoiceDialog<String> d = new ChoiceDialog<>(nomes.get(0), nomes);
        d.setTitle(titulo);
        d.setHeaderText(titulo);
        return d.showAndWait().map(n -> itens.get(nomes.indexOf(n)));
    }

    private static BigDecimal lerValor(String txt) {
        try {
            return new BigDecimal(txt.trim().replace(".", "").replace(",", ".").replace("R$", "").trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Valor inválido: " + txt);
        }
    }

    private void guardado(Runnable r) {
        try {
            r.run();
        } catch (RuntimeException e) {
            erro(e);
        }
    }

    private Button botao(String t) {
        Button b = new Button(t);
        b.setMaxWidth(Double.MAX_VALUE);
        b.getStyleClass().add("sm-btn-secundario");
        return b;
    }

    private void aviso(String m) {
        new Alert(Alert.AlertType.INFORMATION, m).showAndWait();
    }

    private void erro(RuntimeException e) {
        LOGGER.warn("Ação de salão recusada: {}", e.getMessage());
        new Alert(Alert.AlertType.WARNING, e.getMessage()).showAndWait();
    }

    private static String rotulo(ContaAberta c) {
        return c.getMesa() != null ? "Mesa " + c.getMesa().getNumero()
                : c.getCodigoComanda() != null ? "Comanda " + c.getCodigoComanda() : "#" + c.getId();
    }

    /** Texto das contas na escolha de destino. */
    public static String descricao(ContaAberta c) {
        return rotulo(c);
    }
}
