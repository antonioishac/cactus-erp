package br.com.cactuserp.pdv.service;

import br.com.cactuserp.pdv.config.util.FormaterCurrency;
import br.com.cactuserp.pdv.entity.PdvCaixa;
import br.com.cactuserp.pdv.entity.PdvConfiguracao;
import br.com.cactuserp.pdv.entity.PdvNfceXml;
import br.com.cactuserp.pdv.entity.StatusFiscal;
import br.com.cactuserp.pdv.entity.PdvTotalTipoPagamento;
import br.com.cactuserp.pdv.entity.PdvVendaCabecalho;
import br.com.cactuserp.pdv.entity.PdvVendaDetalhe;
import br.com.cactuserp.pdv.entity.SimNao;
import br.com.cactuserp.pdv.repository.PdvConfiguracaoRepository;
import br.com.cactuserp.pdv.repository.PdvNfceXmlRepository;
import br.com.cactuserp.pdv.repository.PdvVendaCabecalhoRepository;
import br.com.cactuserp.pdv.service.fiscal.DanfceCupom;
import br.com.cactuserp.pdv.repository.PdvTotalTipoPagamentoRepository;
import br.com.cactuserp.pdv.repository.PdvVendaDetalheRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.print.Doc;
import javax.print.DocFlavor;
import javax.print.DocPrintJob;
import javax.print.PrintService;
import javax.print.PrintServiceLookup;
import javax.print.SimpleDoc;
import java.math.BigDecimal;
import java.util.List;

/**
 * Impressão térmica do cupom (ESC/POS) e acionamento da gaveta de dinheiro.
 *
 * <p>Envia bytes RAW pra impressora configurada em
 * {@code PDV_CONFIGURACAO.NOME_IMPRESSORA_CUPOM} via {@code javax.print}
 * (JDK, sem dependência nova). O nome deve bater exatamente com o nome da
 * impressora cadastrada no sistema operacional.
 *
 * <p>⚠️ <b>Não testado contra impressora física.</b> Envio RAW via
 * {@code javax.print} funciona na maioria dos drivers Windows de
 * impressora térmica ("Generic / Text Only" ou driver ESC/POS nativo que
 * aceite pass-through), mas alguns drivers podem exigir outra rota (porta
 * de impressora compartilhada direta, ex: {@code \\.\LPT1} ou socket TCP
 * pra modelos de rede). Os comandos ESC/POS em si
 * ({@link EscPosBuilder}) seguem o padrão universal e têm alta confiança;
 * a variável real é como os bytes chegam até o hardware nesta máquina.
 */
@Service
@Transactional(readOnly = true)
public class ImpressaoService {

    private static final Logger LOGGER = LoggerFactory.getLogger(ImpressaoService.class);

    private final PdvConfiguracaoRepository configuracaoRepository;
    private final PdvVendaDetalheRepository detalheRepository;
    private final PdvTotalTipoPagamentoRepository pagamentoRepository;
    private final PdvVendaCabecalhoRepository cabecalhoRepository;
    private final PdvNfceXmlRepository xmlRepository;

    public ImpressaoService(PdvConfiguracaoRepository configuracaoRepository,
                            PdvVendaDetalheRepository detalheRepository,
                            PdvTotalTipoPagamentoRepository pagamentoRepository,
                            PdvVendaCabecalhoRepository cabecalhoRepository,
                            PdvNfceXmlRepository xmlRepository) {
        this.configuracaoRepository = configuracaoRepository;
        this.detalheRepository = detalheRepository;
        this.pagamentoRepository = pagamentoRepository;
        this.cabecalhoRepository = cabecalhoRepository;
        this.xmlRepository = xmlRepository;
    }

    /**
     * Imprime o cupom de uma venda finalizada (o DANFE NFC-e quando há documento fiscal) e abre a gaveta se houver
     * pagamento em dinheiro e a loja tiver gaveta configurada.
     *
     * <p>Nunca lança exceção — falha de impressão não pode impedir o
     * fechamento da venda (já paga/persistida). Loga e retorna.
     */
    public void imprimirCupom(PdvCaixa caixa, PdvVendaCabecalho cupom) {
        if (caixa == null || cupom == null) return;

        PdvConfiguracao config = configuracaoRepository.findFirstByCaixaId(caixa.getId()).orElse(null);
        if (config == null || config.getNomeImpressoraCupom() == null
                || config.getNomeImpressoraCupom().isBlank()) {
            LOGGER.debug("Impressora não configurada para o caixa {} — cupom {} não impresso.",
                    caixa.getNome(), cupom.getId());
            return;
        }

        List<PdvVendaDetalhe> itens = detalheRepository
                .findByPdvVendaCabecalhoAndCanceladoOrderByItemAsc(cupom, SimNao.N);
        List<PdvTotalTipoPagamento> pagamentos = pagamentoRepository.findByIdPdvVendaCabecalho(cupom.getId());

        EscPosBuilder builder = new EscPosBuilder().inicializar();
        montar(builder, cupom, itens, pagamentos);

        boolean temDinheiro = pagamentos.stream().anyMatch(p ->
                p.getPdvTipoPagamento() != null
                        && p.getPdvTipoPagamento().ehDinheiro());
        if (temDinheiro && config.temGaveta()) {
            boolean invertido = "S".equalsIgnoreCase(config.getGavetaSinalInvertido());
            builder.abrirGaveta(0, invertido);
        }

        enviarParaImpressora(config.getNomeImpressoraCupom(), builder.build());
    }

    /** Pré-venda/orçamento sem valor fiscal, com o número que o caixa usa para retomar. Nunca lança. */
    public void imprimirPreVenda(PdvCaixa caixa, PdvVendaCabecalho cupom, java.time.LocalDate validade) {
        List<PdvVendaDetalhe> itens = detalheRepository
                .findByPdvVendaCabecalhoAndCanceladoOrderByItemAsc(cupom, SimNao.N);
        EscPosBuilder b = new EscPosBuilder().inicializar();
        b.alinhamento(1).negrito(true).linha("PRE-VENDA " + cupom.getId()).negrito(false);
        b.linha("Sem valor fiscal - sujeito a alteracao de preco e estoque");
        if (validade != null) {
            b.linha("Valida ate " + validade.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")));
        }
        b.alinhamento(0).separador();
        BigDecimal total = BigDecimal.ZERO;
        for (PdvVendaDetalhe item : itens) {
            String descricao = item.getProduto() != null && item.getProduto().getDescricaoPdv() != null
                    ? item.getProduto().getDescricaoPdv() : "Item";
            b.linhaQuebrada(item.comOpcoes(descricao));
            b.linha(String.format("  %s x %s = %s", quantidade(item.getQuantidade()),
                    FormaterCurrency.fieldFormated(item.getValorUnitario()),
                    FormaterCurrency.fieldFormated(item.getValorTotal())));
            total = total.add(item.getValorTotal());
        }
        b.separador().negrito(true).linha("TOTAL: " + FormaterCurrency.fieldFormated(total)).negrito(false);
        b.novaLinha().cortarPapel();
        try {
            imprimirBytes(caixa, b.build());
        } catch (RuntimeException e) {
            LOGGER.warn("Pré-venda #{} não impressa: {}", cupom.getId(), e.toString());
        }
    }

    /**
     * Imprime a 2ª via do cupom (rótulo "2A VIA", sem abrir a gaveta). Diferente de {@link #imprimirCupom}, devolve se
     * a impressão foi enviada — o chamador só registra a auditoria de 2ª via quando saiu de fato.
     */
    public boolean imprimirSegundaVia(PdvCaixa caixa, PdvVendaCabecalho cupom) {
        if (caixa == null || cupom == null) return false;
        PdvConfiguracao config = configuracaoRepository.findFirstByCaixaId(caixa.getId()).orElse(null);
        if (config == null || config.getNomeImpressoraCupom() == null || config.getNomeImpressoraCupom().isBlank()) {
            return false;
        }
        List<PdvVendaDetalhe> itens = detalheRepository
                .findByPdvVendaCabecalhoAndCanceladoOrderByItemAsc(cupom, SimNao.N);
        List<PdvTotalTipoPagamento> pagamentos = pagamentoRepository.findByIdPdvVendaCabecalho(cupom.getId());
        EscPosBuilder builder = new EscPosBuilder().inicializar();
        builder.alinhamento(1).negrito(true).linha("*** 2A VIA - REIMPRESSAO ***").negrito(false).alinhamento(0);
        montar(builder, cupom, itens, pagamentos);
        return enviarParaImpressora(config.getNomeImpressoraCupom(), builder.build());
    }

    /**
     * Envia bytes ESC/POS crus para a impressora do caixa (usado pelos comprovantes TEF). Nunca lança.
     */
    public void imprimirBytes(PdvCaixa caixa, byte[] dados) {
        if (caixa == null || dados == null) return;
        PdvConfiguracao config = configuracaoRepository.findFirstByCaixaId(caixa.getId()).orElse(null);
        if (config == null || config.getNomeImpressoraCupom() == null || config.getNomeImpressoraCupom().isBlank()) {
            LOGGER.warn("Impressora não configurada para o caixa {} — documento não impresso.", caixa.getNome());
            return;
        }
        enviarParaImpressora(config.getNomeImpressoraCupom(), dados);
    }

    /** Imprime em {@code impressora}; em branco, na de cupom do caixa. {@code false} se não saiu. */
    public boolean imprimirEm(PdvCaixa caixa, String impressora, byte[] dados) {
        if (impressora != null && !impressora.isBlank()) {
            return enviarParaImpressora(impressora.trim(), dados);
        }
        if (caixa == null) return false;
        PdvConfiguracao config = configuracaoRepository.findFirstByCaixaId(caixa.getId()).orElse(null);
        return config != null && config.getNomeImpressoraCupom() != null && !config.getNomeImpressoraCupom().isBlank()
                && enviarParaImpressora(config.getNomeImpressoraCupom(), dados);
    }

    /** Último dia de validade da pré-venda; {@code null} quando não há prazo ({@code dias <= 0}). */
    public static java.time.LocalDate validadePreVenda(java.time.LocalDateTime desde, int dias) {
        return desde == null || dias <= 0 ? null : desde.toLocalDate().plusDays(dias);
    }

    /** 1.000 vira "1"; 0.350 vira "0,35". */
    private static String quantidade(BigDecimal q) {
        return q.stripTrailingZeros().toPlainString().replace('.', ',');
    }

    /**
     * DANFE NFC-e quando a venda tem NFC-e autorizada ou emitida em contingência (duas vias enquanto não autorizada);
     * senão, o cupom não fiscal. Corta o papel em ambos.
     */
    private void montar(EscPosBuilder b, PdvVendaCabecalho cupom,
                        List<PdvVendaDetalhe> itens, List<PdvTotalTipoPagamento> pagamentos) {
        // o cupom que chega da tela é anterior à emissão: a situação fiscal vem do banco
        PdvVendaCabecalho atual = cabecalhoRepository.findById(cupom.getId()).orElse(cupom);
        String status = atual.getStatusFiscal();
        boolean autorizada = StatusFiscal.AUTORIZADA.equals(status);
        boolean offline = StatusFiscal.CONTINGENCIA_OFFLINE.equals(status);
        PdvNfceXml xml = autorizada || offline ? xmlRepository.findById(cupom.getId()).orElse(null) : null;
        if (xml != null) {
            try {
                String documento = autorizada && xml.getXmlProcessado() != null ? xml.getXmlProcessado() : xml.getXmlLoteAssinado();
                if (offline) {
                    var consumidor = DanfceCupom.montar(documento, DanfceCupom.VIA_CONSUMIDOR);
                    var estabelecimento = DanfceCupom.montar(documento, DanfceCupom.VIA_ESTABELECIMENTO);
                    danfce(b, consumidor);
                    danfce(b, estabelecimento);
                } else {
                    danfce(b, DanfceCupom.montar(documento, null));
                }
                return;
            } catch (IllegalStateException ex) {
                LOGGER.error("DANFE NFC-e do cupom #{} não pôde ser montado; saindo o cupom não fiscal.", cupom.getId(), ex);
            }
        }
        montarCupom(b, cupom, itens, pagamentos);
        b.cortarPapel();
    }

    /** QR com pelo menos 25 mm de lado: módulo maior no QR curto (online) que no de contingência (assinado, mais denso). */
    private static void danfce(EscPosBuilder b, List<DanfceCupom.Bloco> blocos) {
        for (DanfceCupom.Bloco bloco : blocos) {
            b.alinhamento(bloco.alinhamento()).negrito(bloco.negrito());
            if (bloco.tipo() == DanfceCupom.Tipo.QRCODE) {
                b.qrCode(bloco.texto(), bloco.texto().length() > 200 ? 4 : 5);
            } else {
                b.linha(bloco.texto());
            }
        }
        b.alinhamento(0).negrito(false).cortarPapel();
    }

    void montarCupom(EscPosBuilder b, PdvVendaCabecalho cupom,
                             List<PdvVendaDetalhe> itens, List<PdvTotalTipoPagamento> pagamentos) {
        b.alinhamento(1).negrito(true).linha("CACTUS PDV").negrito(false);
        b.linha("Cupom nao fiscal");
        b.alinhamento(0).separador();

        if (cupom.getDataVenda() != null) {
            b.linha("Data: " + cupom.getDataVenda() + "  Hora: "
                    + (cupom.getHoraVenda() != null ? cupom.getHoraVenda() : ""));
        }
        if ((cupom.getNomeCliente() == null || cupom.getNomeCliente().isBlank())
                && cupom.getCpfCnpjCliente() != null && !cupom.getCpfCnpjCliente().isBlank()) {
            b.linha("CPF/CNPJ: " + br.com.cactuserp.pdv.config.util.Formatadores.cpfCnpj(cupom.getCpfCnpjCliente()));
        }
        if (cupom.getNomeCliente() != null && !cupom.getNomeCliente().isBlank()) {
            b.linha("Cliente: " + cupom.getNomeCliente());
        }
        if (cupom.getNomeVendedor() != null) {
            b.linha("Vendedor: " + cupom.getNomeVendedor());
        }
        b.separador();

        for (PdvVendaDetalhe item : itens) {
            String descricao = item.getProduto() != null && item.getProduto().getDescricaoPdv() != null
                    ? item.getProduto().getDescricaoPdv() : "Item";
            b.linhaQuebrada(item.comOpcoes(descricao));
            b.linha(String.format("  %s x %s = %s",
                    quantidade(item.getQuantidade()), FormaterCurrency.fieldFormated(item.getValorUnitario()),
                    FormaterCurrency.fieldFormated(item.getValorTotal())));
            if (item.getValorDescontoOferta() != null && item.getValorDescontoOferta().signum() > 0) {
                b.linha("  " + (item.getNomeOferta() != null ? item.getNomeOferta() : "Oferta") + ": -"
                        + FormaterCurrency.fieldFormated(item.getValorDescontoOferta()));
            }
            if (item.getNomeVendedor() != null && !item.getNomeVendedor().equals(cupom.getNomeVendedor())) {
                b.linha("  Vendedor: " + item.getNomeVendedor());
            }
        }

        b.separador();
        b.negrito(true).linha("TOTAL: " + FormaterCurrency.fieldFormated(cupom.getValorTotalDocumento())).negrito(false);
        b.separador();

        for (PdvTotalTipoPagamento p : pagamentos) {
            String descricaoForma = p.getPdvTipoPagamento() != null ? p.getPdvTipoPagamento().getDescricao() : "?";
            b.linha(descricaoForma + ": " + FormaterCurrency.fieldFormated(p.getValor()));
        }
        if (cupom.getValorTroco() != null && cupom.getValorTroco().signum() > 0) {
            b.linha("Troco: " + FormaterCurrency.fieldFormated(cupom.getValorTroco()));
        }

        b.separador();
        b.alinhamento(1).linha("Obrigado pela preferencia!").alinhamento(0);
    }

    private boolean enviarParaImpressora(String nomeImpressora, byte[] dados) {
        PrintService destino = localizarImpressora(nomeImpressora);
        if (destino == null) {
            LOGGER.error("Impressora '{}' não encontrada entre as impressoras do sistema.", nomeImpressora);
            return false;
        }

        try {
            DocFlavor flavor = DocFlavor.BYTE_ARRAY.AUTOSENSE;
            Doc doc = new SimpleDoc(dados, flavor, null);
            DocPrintJob job = destino.createPrintJob();
            job.print(doc, null);
            LOGGER.info("Cupom enviado para a impressora '{}'.", nomeImpressora);
            return true;
        } catch (Exception ex) {
            LOGGER.error("Falha ao imprimir na impressora '{}': {}", nomeImpressora, ex.getMessage(), ex);
            return false;
        }
    }

    private PrintService localizarImpressora(String nome) {
        for (PrintService ps : PrintServiceLookup.lookupPrintServices(null, null)) {
            if (ps.getName().equalsIgnoreCase(nome)) return ps;
        }
        return null;
    }
}
