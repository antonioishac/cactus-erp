package br.com.cactuserp.pdv.service.tef;

import br.com.cactuserp.pdv.config.SessaoPdv;
import br.com.cactuserp.pdv.entity.PdvTefTransacao;
import br.com.cactuserp.pdv.entity.PdvVendaCabecalho;
import br.com.cactuserp.pdv.entity.StatusTef;
import br.com.cactuserp.pdv.entity.TipoPagamento;
import br.com.cactuserp.pdv.entity.TipoTransacaoTef;
import br.com.cactuserp.pdv.service.VendaService;
import br.com.cactuserp.pdv.service.VendaService.PagamentoLancado;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Finaliza a venda coordenando o TEF. Regras inegociáveis:
 * <ol>
 *   <li>NUNCA finaliza a venda sem TODAS as transações TEF aprovadas.</li>
 *   <li>Se uma é negada/incerta, as já aprovadas são desfeitas (NCN) e a venda não é finalizada.</li>
 *   <li>Se {@code finalizarVenda} falha depois da aprovação, todas são desfeitas (NCN).</li>
 *   <li>Só depois da venda gravada é enviado o CNF. Se o CNF falhar ou o processo cair, a transação fica APROVADA e o
 *       {@link TefPendenciaService} confirma (cupom F com pagamento ligado) ou desfaz (sem venda).</li>
 * </ol>
 * Não é {@code @Transactional}: a venda tem a sua transação; cada estado TEF é commitado separadamente.
 * Sem pagamento TEF na lista, delega direto para {@link VendaService#finalizarVenda}.
 */
@Service
public class VendaTefOrquestrador {

    private static final Logger LOGGER = LoggerFactory.getLogger(VendaTefOrquestrador.class);

    private final VendaService vendaService;
    private final TefTransacaoService transacaoService;
    private final SessaoPdv sessaoPdv;

    private final TefParcelamentoPolicy parcelamento;

    public VendaTefOrquestrador(VendaService vendaService, TefTransacaoService transacaoService, SessaoPdv sessaoPdv) {
        this(vendaService, transacaoService, sessaoPdv, TefParcelamentoPolicy.padrao());
    }

    @Autowired
    public VendaTefOrquestrador(VendaService vendaService, TefTransacaoService transacaoService, SessaoPdv sessaoPdv,
                                TefParcelamentoPolicy parcelamento) {
        this.vendaService = vendaService;
        this.transacaoService = transacaoService;
        this.sessaoPdv = sessaoPdv;
        this.parcelamento = parcelamento;
    }

    /** Forma de pagamento marcada como TEF no cadastro ({@code PDV_TIPO_PAGAMENTO.TEF = 'S'}). */
    public static boolean ehTef(TipoPagamento tipo) {
        return tipo != null && "S".equalsIgnoreCase(tipo.getTef());
    }

    public PdvVendaCabecalho finalizar(PdvVendaCabecalho cupom, List<PagamentoLancado> pagamentos) {
        return finalizar(cupom, pagamentos, TefProgressoListener.NENHUM);
    }

    /**
     * Igual a {@link #finalizar(PdvVendaCabecalho, List)} informando o progresso à tela e honrando o pedido de
     * cancelamento do operador entre as etapas (nunca no meio de uma chamada ao TEF).
     */
    public PdvVendaCabecalho finalizar(PdvVendaCabecalho cupom, List<PagamentoLancado> pagamentos, TefProgressoListener progresso) {
        if (pagamentos == null || pagamentos.stream().noneMatch(p -> ehTef(p.getTipoPagamento()))) {
            return vendaService.finalizarVenda(cupom, pagamentos);
        }
        if (cupom == null || cupom.getId() == null) {
            throw new IllegalArgumentException("Cupom é obrigatório.");
        }
        validarValores(cupom, pagamentos);

        List<PdvTefTransacao> aprovadas = new ArrayList<>();
        List<PagamentoLancado> finais = new ArrayList<>(pagamentos);
        Long idCaixa = sessaoPdv.getCaixaAtual() != null ? sessaoPdv.getCaixaAtual().getId() : null;
        Long idOperador = sessaoPdv.getOperadorAtual() != null ? sessaoPdv.getOperadorAtual().getId() : null;

        try {
            int sequencia = 0;
            long totalTef = pagamentos.stream().filter(x -> ehTef(x.getTipoPagamento())).count();
            for (int i = 0; i < pagamentos.size(); i++) {
                PagamentoLancado p = pagamentos.get(i);
                if (!ehTef(p.getTipoPagamento())) {
                    continue;
                }
                TipoTransacaoTef tipo = TipoTransacaoTef.dePagamentoNfce(p.getTipoPagamento().getCodigoPagamentoNfce());
                if (tipo == null) {
                    throw new TefException("A forma '" + p.getTipoPagamento().getDescricao()
                            + "' está marcada como TEF mas não é crédito, débito ou PIX (código NFC-e "
                            + p.getTipoPagamento().getCodigoPagamentoNfce() + ").");
                }
                sequencia++;
                int parcelas = p.getParcelas() != null ? p.getParcelas() : 1;
                parcelamento.validar(tipo, p.getValor(), parcelas);
                verificarCancelamento(progresso);
                progresso.etapa("Pagamento " + sequencia + " de " + totalTef + ": " + p.getTipoPagamento().getDescricao()
                        + " R$ " + p.getValor().setScale(2, java.math.RoundingMode.HALF_UP).toPlainString()
                        + (parcelas > 1 ? " em " + parcelas + "x" : "") + " - siga as instruções no PIN pad.");
                PdvTefTransacao t = transacaoService.autorizar(cupom.getId(), sequencia, tipo, p.getValor(), parcelas, idCaixa, idOperador);
                if (t.getSituacao() != StatusTef.APROVADA) {
                    throw new TefException(mensagemFalha(t));
                }
                aprovadas.add(t);
                progresso.etapa("Pagamento " + sequencia + " aprovado (NSU " + t.getNsu() + ").");
                finais.set(i, p.comTef(t.getNsu(), t.getRede(), tipo == TipoTransacaoTef.CREDITO ? "C" : tipo == TipoTransacaoTef.DEBITO ? "D" : null,
                        t.getAutorizacao(), t.getBandeira(), t.getParcelas(), t.getId()));
            }
        } catch (RuntimeException ex) {
            desfazerTodas(aprovadas);
            throw ex;
        }

        PdvVendaCabecalho finalizada;
        try {
            verificarCancelamento(progresso);
            progresso.etapa("Gravando a venda...");
            finalizada = vendaService.finalizarVenda(cupom, finais);
        } catch (RuntimeException ex) {
            LOGGER.error("Venda do cupom {} falhou após aprovação TEF — desfazendo {} transação(ões).", cupom.getId(), aprovadas.size(), ex);
            desfazerTodas(aprovadas);
            throw ex;
        }

        progresso.etapa("Confirmando a(s) transação(ões) com o TEF...");
        for (PdvTefTransacao t : aprovadas) {
            try {
                if (!transacaoService.confirmar(t.getId())) {
                    LOGGER.error("CNF da transação {} não concluído — fica pendente para o resolvedor.", t.getReferencia());
                }
            } catch (RuntimeException ex) {
                LOGGER.error("Erro no CNF da transação {} — fica pendente para o resolvedor.", t.getReferencia(), ex);
            }
        }
        return finalizada;
    }

    private static void verificarCancelamento(TefProgressoListener progresso) {
        if (progresso.cancelamentoSolicitado()) {
            throw new TefException("Operação cancelada pelo operador. Nenhuma cobrança será mantida.");
        }
    }

    private void validarValores(PdvVendaCabecalho cupom, List<PagamentoLancado> pagamentos) {
        BigDecimal total = cupom.getValorTotalDocumento() != null ? cupom.getValorTotalDocumento() : BigDecimal.ZERO;
        BigDecimal tef = BigDecimal.ZERO;
        BigDecimal recebido = BigDecimal.ZERO;
        for (PagamentoLancado p : pagamentos) {
            if (p.getValor() == null || p.getValor().signum() <= 0) {
                continue;
            }
            recebido = recebido.add(p.getValor());
            if (ehTef(p.getTipoPagamento())) {
                tef = tef.add(p.getValor());
            }
        }
        if (tef.compareTo(total) > 0) {
            throw new TefException("O valor no cartão/PIX (" + tef + ") não pode ser maior que o total da venda (" + total
                    + "): não existe troco em TEF.");
        }
        if (recebido.compareTo(total) < 0) {
            throw new IllegalStateException("Total recebido (" + recebido + ") menor que total da venda (" + total + ")");
        }
    }

    private void desfazerTodas(List<PdvTefTransacao> aprovadas) {
        for (PdvTefTransacao t : aprovadas) {
            try {
                if (!transacaoService.desfazer(t.getId())) {
                    LOGGER.error("NCN da transação {} não concluído — fica pendente para o resolvedor.", t.getReferencia());
                }
            } catch (RuntimeException ex) {
                LOGGER.error("Erro no NCN da transação {} — fica pendente para o resolvedor.", t.getReferencia(), ex);
            }
        }
    }

    static String mensagemFalha(PdvTefTransacao t) {
        return switch (t.getSituacao()) {
            case NEGADA -> "Transação negada: " + (t.getMensagem() != null ? t.getMensagem() : "sem detalhe");
            case DESFEITA, INCERTA, INICIADA -> "O TEF não confirmou a transação (" + t.getMensagem()
                    + "). Nenhuma cobrança será mantida; confira a maquininha e tente novamente.";
            default -> "Transação TEF em situação inesperada: " + t.getSituacao();
        };
    }
}
