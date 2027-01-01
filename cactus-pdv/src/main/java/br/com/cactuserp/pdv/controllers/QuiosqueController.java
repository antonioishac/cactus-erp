package br.com.cactuserp.pdv.controllers;

import br.com.cactuserp.pdv.config.QuiosqueModo;
import br.com.cactuserp.pdv.config.SessaoPdv;
import br.com.cactuserp.pdv.config.StageManager;
import br.com.cactuserp.pdv.config.util.AutorizacaoGerencialDialog;
import br.com.cactuserp.pdv.config.util.CpfNaNotaDialog;
import br.com.cactuserp.pdv.config.util.FormaterCurrency;
import br.com.cactuserp.pdv.config.util.OpcoesToqueDialog;
import br.com.cactuserp.pdv.config.util.ProdutoSemCodigoDialog;
import br.com.cactuserp.pdv.config.util.TefProgressoDialog;
import br.com.cactuserp.pdv.entity.PdvVendaCabecalho;
import br.com.cactuserp.pdv.entity.PdvVendaDetalhe;
import br.com.cactuserp.pdv.entity.Produto;
import br.com.cactuserp.pdv.entity.SimNao;
import br.com.cactuserp.pdv.entity.TipoPagamento;
import br.com.cactuserp.pdv.service.EmissaoFiscalService;
import br.com.cactuserp.pdv.service.ImpressaoService;
import br.com.cactuserp.pdv.service.IntervencaoService;
import br.com.cactuserp.pdv.service.LoginService;
import br.com.cactuserp.pdv.service.OpcaoProdutoService;
import br.com.cactuserp.pdv.service.ProdutoImagemService;
import br.com.cactuserp.pdv.service.QuiosqueService;
import br.com.cactuserp.pdv.service.SupervisaoQuiosqueService;
import br.com.cactuserp.pdv.service.VendaService;
import br.com.cactuserp.pdv.service.VendaService.PagamentoLancado;
import br.com.cactuserp.pdv.service.tef.TefComprovanteService;
import br.com.cactuserp.pdv.service.tef.TefProgressoModel;
import br.com.cactuserp.pdv.service.tef.VendaTefOrquestrador;
import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.InputEvent;
import javafx.scene.layout.HBox;
import javafx.util.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/**
 * Autoatendimento: o cliente passa os produtos no leitor e paga com cartão ou PIX. Remover item,
 * desistir da compra, vender item restrito e sair do quiosque pedem gerente/supervisor. Compra esquecida é
 * cancelada sozinha depois do tempo de inatividade, com aviso antes.
 */
@Component
public class QuiosqueController {

    private static final Logger LOGGER = LoggerFactory.getLogger(QuiosqueController.class);

    @FXML private TextField tfLeitura;
    @FXML private Label lbMensagem;
    @FXML private Label lbTotal;
    @FXML private ListView<PdvVendaDetalhe> listaItens;
    @FXML private HBox boxPagamentos;
    @FXML private Button btRemover;
    @FXML private Button btDesistir;
    @FXML private Button btCpf;

    private final SessaoPdv sessaoPdv;
    private final StageManager stageManager;
    private final QuiosqueModo quiosqueModo;
    private final QuiosqueService quiosqueService;
    private final VendaService vendaService;
    private final VendaTefOrquestrador orquestrador;
    private final EmissaoFiscalService emissaoFiscalService;
    private final ImpressaoService impressaoService;
    private final br.com.cactuserp.pdv.service.ComandaVendaService comandaVendaService;
    private final ProdutoImagemService produtoImagemService;
    private final TefComprovanteService comprovanteService;
    private final LoginService loginService;
    private final IntervencaoService intervencaoService;
    private final SupervisaoQuiosqueService supervisaoService;
    private final OpcaoProdutoService opcaoService;
    private final br.com.cactuserp.pdv.service.OfertaPdvService ofertaService;
    private final int tefTimeoutSegundos;
    /** Tempo parado até avisar; o cancelamento vem {@code AVISO_SEGUNDOS} depois. 0 desliga. */
    private final int inatividadeSegundos;
    private static final int AVISO_SEGUNDOS = 30;
    private final PauseTransition aviso = new PauseTransition();
    private final PauseTransition abandono = new PauseTransition(Duration.seconds(AVISO_SEGUNDOS));
    /** Pagamento ou diálogo na tela: não há abandono. */
    private boolean ocupado;

    public QuiosqueController(SessaoPdv sessaoPdv, StageManager stageManager, QuiosqueModo quiosqueModo,
                              QuiosqueService quiosqueService, VendaService vendaService,
                              VendaTefOrquestrador orquestrador, EmissaoFiscalService emissaoFiscalService,
                              ImpressaoService impressaoService,
                              br.com.cactuserp.pdv.service.ComandaVendaService comandaVendaService, TefComprovanteService comprovanteService,
                              LoginService loginService, IntervencaoService intervencaoService,
                              SupervisaoQuiosqueService supervisaoService,
                              ProdutoImagemService produtoImagemService,
                              OpcaoProdutoService opcaoService, br.com.cactuserp.pdv.service.OfertaPdvService ofertaService,
                              @Value("${cactus.pdv.tef.hiperlink.timeout-transacao-segundos:120}") int tefTimeoutSegundos,
                              @Value("${cactus.pdv.quiosque.inatividade-segundos:120}") int inatividadeSegundos) {
        this.sessaoPdv = sessaoPdv;
        this.stageManager = stageManager;
        this.quiosqueModo = quiosqueModo;
        this.quiosqueService = quiosqueService;
        this.produtoImagemService = produtoImagemService;
        this.vendaService = vendaService;
        this.orquestrador = orquestrador;
        this.emissaoFiscalService = emissaoFiscalService;
        this.impressaoService = impressaoService;
        this.comandaVendaService = comandaVendaService;
        this.comprovanteService = comprovanteService;
        this.loginService = loginService;
        this.intervencaoService = intervencaoService;
        this.supervisaoService = supervisaoService;
        this.opcaoService = opcaoService;
        this.ofertaService = ofertaService;
        this.tefTimeoutSegundos = tefTimeoutSegundos;
        this.inatividadeSegundos = inatividadeSegundos;
    }

    @FXML
    private void initialize() {
        listaItens.setCellFactory(l -> new ListCell<>() {
            {
                // nome comprido ou com adicionais quebra a linha em vez de criar rolagem horizontal
                setWrapText(true);
                setPrefWidth(0);
            }

            @Override
            protected void updateItem(PdvVendaDetalhe item, boolean vazio) {
                super.updateItem(item, vazio);
                setText(vazio || item == null ? null : String.format("%s   x %s   R$ %s",
                        item.comOpcoes(item.getProduto().getDescricaoPdv()),
                        item.getQuantidade().stripTrailingZeros().toPlainString().replace('.', ','),
                        FormaterCurrency.fieldFormated(item.getValorTotal())));
            }
        });
        // o leitor de código de barras digita no campo: o foco volta para ele sempre
        tfLeitura.focusedProperty().addListener((obs, antes, agora) -> {
            if (!agora && tfLeitura.getScene() != null && tfLeitura.getScene().getWindow().isFocused()) {
                Platform.runLater(tfLeitura::requestFocus);
            }
        });
        montarPagamentos();
        aviso.setDuration(Duration.seconds(Math.max(1, inatividadeSegundos)));
        aviso.setOnFinished(e -> {
            mensagem("Ainda está aí? Toque na tela ou a compra será cancelada em " + AVISO_SEGUNDOS + " segundos.");
            abandono.playFromStart();
        });
        abandono.setOnFinished(e -> cancelarAbandonada());
        // qualquer toque, tecla ou leitura recomeça a contagem
        tfLeitura.getParent().addEventFilter(InputEvent.ANY, e -> contarInatividade());
        iniciarCompra();
    }

    /** Retoma um cupom que ficou aberto (queda de energia, fechamento do programa). */
    public void iniciarCompra() {
        atualizarOpcoes();
        sessaoPdv.limparCupom();
        vendaService.buscarCupomAberto(sessaoPdv.getMovimentoAtivo()).ifPresent(sessaoPdv::setCupomAtivo);
        atualizar();
        mensagem("Passe o primeiro produto no leitor.");
        Platform.runLater(tfLeitura::requestFocus);
    }

    /** Atualiza a cópia das opções sem travar a tela; sem ERP, vale a última. */
    private void atualizarOpcoes() {
        ofertaService.atualizarEmSegundoPlano();
        if (!opcaoService.configurado()) {
            return;
        }
        CompletableFuture.runAsync(opcaoService::atualizar).exceptionally(e -> {
            LOGGER.warn("Opções do delivery não atualizadas: {}", e.toString());
            return null;
        });
    }

    private void contarInatividade() {
        pararContagem();
        if (inatividadeSegundos > 0 && !ocupado && !listaItens.getItems().isEmpty()) {
            aviso.playFromStart();
        }
    }

    private void pararContagem() {
        aviso.stop();
        abandono.stop();
    }

    private void cancelarAbandonada() {
        PdvVendaCabecalho cupom = sessaoPdv.getCupomAtivoOuNulo();
        // a tela pode ter sido trocada (voltou ao login): aí não se mexe no cupom
        if (cupom == null || tfLeitura.getScene() == null) {
            return;
        }
        try {
            vendaService.cancelarCupom(cupom);
            LOGGER.info("Cupom #{} cancelado por inatividade no quiosque", cupom.getId());
            iniciarCompra();
            mensagem("Compra cancelada por inatividade. Passe o primeiro produto no leitor.");
        } catch (Exception e) {
            LOGGER.error("Falha ao cancelar o cupom #{} abandonado", cupom.getId(), e);
            mensagem("Chame o atendente.");
        }
    }

    @FXML
    private void informarCpf() {
        PdvVendaCabecalho cupom = sessaoPdv.getCupomAtivoOuNulo();
        if (cupom == null) {
            return;
        }
        semContagem(() -> CpfNaNotaDialog.pedir(tfLeitura.getScene().getWindow(), cupom.getCpfCnpjCliente())
                .ifPresent(cpf -> {
                    sessaoPdv.setCupomAtivo(vendaService.informarCpfNaNota(cupom, cpf));
                    mensagem(cpf.isEmpty() ? "Nota sem CPF." : "CPF incluído na nota.");
                }));
        atualizar();
        tfLeitura.requestFocus();
    }

    /** Executa algo que abre janela sem deixar a contagem de abandono correr por trás. */
    private void semContagem(Runnable acao) {
        ocupado = true;
        pararContagem();
        try {
            acao.run();
        } finally {
            ocupado = false;
            contarInatividade();
        }
    }

    private void montarPagamentos() {
        List<TipoPagamento> formas = quiosqueService.formasDePagamento();
        boxPagamentos.getChildren().clear();
        for (TipoPagamento forma : formas) {
            Button botao = new Button(forma.getDescricao());
            botao.getStyleClass().add("quiosque-pagar");
            botao.setFocusTraversable(false);
            botao.setOnAction(e -> pagar(forma));
            boxPagamentos.getChildren().add(botao);
        }
        if (formas.isEmpty()) {
            boxPagamentos.getChildren().add(new Label("Pagamento com cartão/PIX não configurado neste terminal."));
        }
    }

    @FXML
    private void lerCodigo() {
        String codigo = tfLeitura.getText();
        tfLeitura.clear();
        if (codigo == null || codigo.isBlank()) {
            return;
        }
        lancar(codigo, () -> quiosqueService.ler(sessaoPdv.getCaixaAtual(), codigo));
    }

    @FXML
    private void escolherSemCodigo() {
        Produto[] escolhido = new Produto[1];
        semContagem(() -> {
            var produtos = quiosqueService.produtosSemCodigo();
            escolhido[0] = ProdutoSemCodigoDialog.pedir(tfLeitura.getScene().getWindow(), produtos,
                            quiosqueService.categorias(produtos), produtoImagemService::buscarImagemProdutoAsync)
                    .orElse(null);
        });
        if (escolhido[0] != null) {
            lancar(escolhido[0].getDescricaoPdv(),
                    () -> quiosqueService.escolher(sessaoPdv.getCaixaAtual(), escolhido[0]));
        }
        tfLeitura.requestFocus();
    }

    private void lancar(String origem, Supplier<QuiosqueService.Leitura> consulta) {
        try {
            QuiosqueService.Leitura leitura = consulta.get();
            mensagem(leitura.mensagem());
            boolean liberado = leitura.situacao() == QuiosqueService.Situacao.LIBERADO
                    || leitura.situacao() == QuiosqueService.Situacao.EXIGE_ATENDENTE
                    && autorizar(leitura.mensagem());
            if (liberado) {
                adicionar(leitura);
            }
        } catch (Exception e) {
            LOGGER.error("Falha ao registrar o produto '{}'", origem, e);
            mensagem("Não foi possível registrar o produto. Chame o atendente.");
        }
    }

    private void adicionar(QuiosqueService.Leitura leitura) {
        Produto produto = leitura.produto();
        List<OpcaoProdutoService.Grupo> grupos = opcaoService.grupos(produto.getId());
        OpcaoProdutoService.Selecao selecao = OpcaoProdutoService.Selecao.NENHUMA;
        if (!grupos.isEmpty()) {
            Optional<OpcaoProdutoService.Selecao> escolhida = perguntarOpcoes(produto, grupos);
            if (escolhida.isEmpty()) {
                mensagem("Item não adicionado.");
                return;
            }
            selecao = escolhida.get();
        }
        PdvVendaCabecalho cupom = vendaService.abrirCupomSeNaoExistir(sessaoPdv.getMovimentoAtivo());
        sessaoPdv.setCupomAtivo(cupom);
        // produto com opções fica sempre em linha própria: cada escolha é um item diferente
        if (grupos.isEmpty()) {
            vendaService.adicionarItem(cupom, produto, leitura.quantidade());
        } else {
            vendaService.adicionarItemComOpcoes(cupom, produto, leitura.quantidade(), selecao);
        }
        atualizar();
        mensagem(produto.getDescricaoPdv());
    }

    private Optional<OpcaoProdutoService.Selecao> perguntarOpcoes(Produto produto,
                                                                  List<OpcaoProdutoService.Grupo> grupos) {
        List<Optional<OpcaoProdutoService.Selecao>> resposta = new ArrayList<>(1);
        semContagem(() -> resposta.add(OpcoesToqueDialog.pedir(
                tfLeitura.getScene().getWindow(), produto.getDescricaoPdv(), grupos)));
        tfLeitura.requestFocus();
        return resposta.get(0);
    }

    @FXML
    private void removerItem() {
        PdvVendaDetalhe item = listaItens.getSelectionModel().getSelectedItem();
        if (item == null) {
            mensagem("Toque no item que deseja remover.");
            return;
        }
        if (autorizar("Remover " + item.getProduto().getDescricaoPdv())) {
            vendaService.cancelarItem(item);
            atualizar();
            mensagem("Item removido.");
        }
        tfLeitura.requestFocus();
    }

    @FXML
    private void desistir() {
        PdvVendaCabecalho cupom = sessaoPdv.getCupomAtivoOuNulo();
        if (cupom != null && autorizar("Cancelar toda a compra")) {
            vendaService.cancelarCupom(cupom);
            iniciarCompra();
            mensagem("Compra cancelada.");
        }
        tfLeitura.requestFocus();
    }

    @FXML
    private void sair() {
        if (autorizar("Sair do autoatendimento e abrir o PDV completo")) {
            pararContagem();
            quiosqueModo.suspender();
            stageManager.showPdv4Scene();
        } else {
            tfLeitura.requestFocus();
        }
    }

    private boolean autorizar(String motivo) {
        boolean[] autorizado = {false};
        java.time.LocalDateTime pedidoEm = java.time.LocalDateTime.now();
        semContagem(() -> {
            Liberacao liberacao = pedirLiberacao(motivo);
            autorizado[0] = liberacao.liberado();
            intervencaoService.registrar(motivo, pedidoEm, liberacao.liberado() ? liberacao.atendente() : null);
        });
        return autorizado[0];
    }

    private record Liberacao(boolean liberado, String atendente) {}

    /** Vale a primeira resposta: senha do atendente aqui no quiosque ou o terminal de atendimento. */
    private Liberacao pedirLiberacao(String motivo) {
        Optional<Long> pedido = supervisaoService.pedir(sessaoPdv.getNomeCaixaAtual(), motivo);
        SupervisaoQuiosqueService.Resposta[] remota = {null};
        Timeline consulta = new Timeline();
        var local = AutorizacaoGerencialDialog.pedir(loginService, motivo, dialogo -> pedido.ifPresent(id -> {
            consulta.getKeyFrames().add(new KeyFrame(Duration.seconds(2), e ->
                    supervisaoService.resposta(id).ifPresent(r -> {
                        remota[0] = r;
                        consulta.stop();
                        dialogo.close();
                    })));
            consulta.setCycleCount(Timeline.INDEFINITE);
            consulta.play();
        }));
        consulta.stop();
        if (remota[0] != null) {
            return new Liberacao(remota[0].liberado(), remota[0].atendente());
        }
        pedido.ifPresent(supervisaoService::encerrar);
        return new Liberacao(local.isPresent(), local.map(o -> o.getLogin()).orElse(null));
    }

    private void pagar(TipoPagamento forma) {
        PdvVendaCabecalho cupom = vendaService.buscarCupomAberto(sessaoPdv.getMovimentoAtivo()).orElse(null);
        if (cupom == null || cupom.getValorTotalDocumento() == null || cupom.getValorTotalDocumento().signum() <= 0) {
            mensagem("Passe os produtos antes de pagar.");
            return;
        }
        sessaoPdv.setCupomAtivo(cupom);
        TefProgressoModel progresso = new TefProgressoModel(tefTimeoutSegundos);
        List<PagamentoLancado> pagamentos = List.of(new PagamentoLancado(forma, cupom.getValorTotalDocumento()));
        ocupado = true;
        pararContagem();
        TefProgressoDialog.executar(tfLeitura.getScene().getWindow(), progresso,
                () -> orquestrador.finalizar(cupom, pagamentos, progresso),
                venda -> {
                    ocupado = false;
                    concluir(venda);
                },
                erro -> {
                    ocupado = false;
                    contarInatividade();
                    LOGGER.error("Pagamento não concluído no quiosque", erro);
                    mensagem("Pagamento não concluído: " + erro.getMessage());
                    tfLeitura.requestFocus();
                });
    }

    /** A venda já está paga e gravada: falha de nota ou impressão não a desfaz. */
    private void concluir(PdvVendaCabecalho venda) {
        try {
            emissaoFiscalService.emitir(sessaoPdv.getCaixaAtual(), venda);
        } catch (Exception e) {
            LOGGER.error("Erro na emissão fiscal do cupom #{}", venda.getId(), e);
        }
        try {
            comprovanteService.imprimirDaVenda(sessaoPdv.getCaixaAtual(), venda.getId());
            impressaoService.imprimirCupom(sessaoPdv.getCaixaAtual(), venda);
        } catch (Exception e) {
            LOGGER.error("Falha ao imprimir o cupom #{}", venda.getId(), e);
        }
        boolean comandaSaiu = comandaVendaService.imprimir(sessaoPdv.getCaixaAtual(), venda);
        iniciarCompra();
        mensagem(comandaSaiu ? "Pagamento aprovado. Obrigado! Retire o seu cupom."
                : "Pagamento aprovado. Avise o atendente: o pedido " + venda.getId() + " não chegou à cozinha.");
    }

    private void atualizar() {
        PdvVendaCabecalho cupom = sessaoPdv.getCupomAtivoOuNulo();
        List<PdvVendaDetalhe> itens = cupom == null ? List.of() : vendaService.listarDetalhes(cupom).stream()
                .filter(d -> d.getCancelado() != SimNao.S)
                .toList();
        listaItens.getItems().setAll(itens);
        if (!itens.isEmpty()) {
            listaItens.scrollTo(itens.size() - 1);
        }
        BigDecimal total = itens.stream().map(PdvVendaDetalhe::getValorTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        lbTotal.setText("R$ " + FormaterCurrency.fieldFormated(total));
        btRemover.setDisable(itens.isEmpty());
        btDesistir.setDisable(itens.isEmpty());
        boxPagamentos.setDisable(itens.isEmpty());
        btCpf.setDisable(itens.isEmpty());
        btCpf.setText(cupom != null && cupom.getCpfCnpjCliente() != null ? "CPF na nota ✓" : "CPF na nota");
        contarInatividade();
    }

    private void mensagem(String texto) {
        lbMensagem.setText(texto);
    }
}
