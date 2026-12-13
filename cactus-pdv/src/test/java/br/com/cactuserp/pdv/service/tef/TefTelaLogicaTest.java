package br.com.cactuserp.pdv.service.tef;

import br.com.cactuserp.pdv.config.SessaoPdv;
import br.com.cactuserp.pdv.entity.PdvCaixa;
import br.com.cactuserp.pdv.entity.PdvTefTransacao;
import br.com.cactuserp.pdv.entity.PdvTotalTipoPagamento;
import br.com.cactuserp.pdv.entity.PdvVendaCabecalho;
import br.com.cactuserp.pdv.entity.StatusTef;
import br.com.cactuserp.pdv.entity.TipoPagamento;
import br.com.cactuserp.pdv.entity.TipoTransacaoTef;
import br.com.cactuserp.pdv.repository.PdvTotalTipoPagamentoRepository;
import br.com.cactuserp.pdv.repository.PdvVendaCabecalhoRepository;
import br.com.cactuserp.pdv.service.ImpressaoService;
import br.com.cactuserp.pdv.service.VendaService;
import br.com.cactuserp.pdv.service.VendaService.PagamentoLancado;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Lógica não visual por trás das telas TEF: parcelas, progresso, alerta, reimpressão, estorno. */
class TefTelaLogicaTest {

    private static BigDecimal bd(String v) {
        return new BigDecimal(v);
    }

    // ------------------------------------------------------------------ parcelas

    @Test
    @DisplayName("opções de parcelas respeitam máximo e valor mínimo por parcela")
    void opcoesParcelas() {
        TefParcelamentoPolicy p = new TefParcelamentoPolicy(6, bd("10.00"));
        assertThat(p.opcoes(bd("5.00"))).containsExactly(1);
        assertThat(p.opcoes(bd("30.00"))).containsExactly(1, 2, 3);
        assertThat(p.opcoes(bd("1000.00"))).containsExactly(1, 2, 3, 4, 5, 6);
    }

    @Test
    @DisplayName("validação: débito/PIX só à vista, crédito respeita mínimo e máximo")
    void validarParcelas() {
        TefParcelamentoPolicy p = new TefParcelamentoPolicy(6, bd("10.00"));
        p.validar(TipoTransacaoTef.CREDITO, bd("30.00"), 3);
        p.validar(TipoTransacaoTef.DEBITO, bd("30.00"), 1);
        assertThatThrownBy(() -> p.validar(TipoTransacaoTef.CREDITO, bd("29.99"), 3)).isInstanceOf(TefException.class);
        assertThatThrownBy(() -> p.validar(TipoTransacaoTef.CREDITO, bd("1000.00"), 7)).isInstanceOf(TefException.class);
        assertThatThrownBy(() -> p.validar(TipoTransacaoTef.DEBITO, bd("100.00"), 2)).isInstanceOf(TefException.class);
        assertThatThrownBy(() -> p.validar(TipoTransacaoTef.CREDITO, bd("100.00"), 0)).isInstanceOf(TefException.class);
        assertThat(TefParcelamentoPolicy.valorParcela(bd("100.00"), 3)).isEqualByComparingTo("33.33");
    }

    // ------------------------------------------------------------------ progresso

    private static final class RelogioMutavel extends Clock {
        Instant agora = Instant.parse("2026-12-13T10:00:00Z");

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return agora;
        }
    }

    @Test
    @DisplayName("modelo de progresso: contagem regressiva, timeout visível, reinício a cada etapa e pedido de cancelamento")
    void modeloProgresso() {
        RelogioMutavel relogio = new RelogioMutavel();
        TefProgressoModel m = new TefProgressoModel(120, relogio);
        List<String> vistas = new ArrayList<>();
        m.observar(vistas::add);

        relogio.agora = relogio.agora.plusSeconds(30);
        assertThat(m.segundosRestantes()).isEqualTo(90);
        assertThat(m.textoTempo()).contains("90s").contains("120s");
        assertThat(m.tempoEsgotado()).isFalse();

        relogio.agora = relogio.agora.plusSeconds(100);
        assertThat(m.tempoEsgotado()).isTrue();
        assertThat(m.textoTempo()).contains("esgotado");

        m.etapa("Aguardando PIN pad");
        assertThat(vistas).containsExactly("Aguardando PIN pad");
        assertThat(m.mensagem()).isEqualTo("Aguardando PIN pad");
        assertThat(m.segundosDecorridos()).isZero();

        assertThat(m.cancelamentoSolicitado()).isFalse();
        assertThat(m.textoCancelamento()).isEmpty();
        m.solicitarCancelamento();
        assertThat(m.cancelamentoSolicitado()).isTrue();
        assertThat(m.textoCancelamento()).contains("Cancelamento solicitado");
    }

    // ------------------------------------------------------------------ alerta

    @Test
    @DisplayName("alerta: oculto sem pendência; texto distingue incertas/aprovadas; resolver exige TEF ativo")
    void alertaTexto() {
        assertThat(new TefAlertaPendencia(0, 0, true).visivel()).isFalse();
        assertThat(new TefAlertaPendencia(0, 0, true).texto()).isEmpty();

        TefAlertaPendencia a = new TefAlertaPendencia(1, 2, true);
        assertThat(a.total()).isEqualTo(3);
        assertThat(a.texto()).contains("3 transações pendentes").contains("1 incerta").contains("2 aprovada");
        assertThat(a.podeResolver()).isTrue();

        TefAlertaPendencia off = new TefAlertaPendencia(1, 0, false);
        assertThat(off.texto()).contains("1 transação pendente").contains("desligado");
        assertThat(off.podeResolver()).isFalse();
    }

    @Test
    @DisplayName("TefPendenciaService.alerta() conta por grupo e resolverAgora() resolve incerta sem esperar a carência longa")
    void pendenciaServiceAlertaEResolverAgora() {
        TefTestSupport s = new TefTestSupport();
        TefTransacaoService service = s.service();
        TefPendenciaService pendencia = new TefPendenciaService(s.repository, service, s.provider,
                mock(PdvVendaCabecalhoRepository.class), mock(PdvTotalTipoPagamentoRepository.class));
        when(s.repository.countBySituacaoIn(any())).thenAnswer(inv -> {
            java.util.Collection<StatusTef> sit = inv.getArgument(0);
            return s.todas().stream().filter(t -> sit.contains(t.getSituacao())).count();
        });

        // .02 = timeout com host aprovando (cenário do simulador) -> INCERTA
        PdvTefTransacao t = service.autorizar(1L, 1, TipoTransacaoTef.CREDITO, bd("10.02"), 1, 1L, 1L);
        assertThat(t.getSituacao()).isIn(StatusTef.INCERTA, StatusTef.DESFEITA);
        // força um pendente antigo para exercitar o resolver
        PdvTefTransacao pend = new PdvTefTransacao();
        pend.setReferencia("T9-1-1");
        pend.setIdPdvVendaCabecalho(9L);
        pend.setSequencia(1);
        pend.setTipo(TipoTransacaoTef.CREDITO);
        pend.setValor(bd("20.00"));
        pend.setDataCriacao(java.time.LocalDateTime.now().minusMinutes(10));
        pend.setDataAtualizacao(java.time.LocalDateTime.now().minusMinutes(10));
        s.banco.put(99L, pend);
        pend.setId(99L);

        TefAlertaPendencia antes = pendencia.alerta();
        assertThat(antes.incertas()).isGreaterThanOrEqualTo(1); // INICIADA conta como incerta
        assertThat(antes.tefAtivo()).isTrue();

        pendencia.resolverAgora();
        assertThat(pendencia.alerta().incertas()).isZero();
    }

    // ------------------------------------------------------------------ orquestrador: parcelas, progresso, cancelamento

    private static TipoPagamento forma(String nfce) {
        TipoPagamento t = new TipoPagamento();
        t.setId(1L);
        t.setDescricao("F" + nfce);
        t.setCodigoPagamentoNfce(nfce);
        t.setTef("S");
        return t;
    }

    private static PdvVendaCabecalho cupom(String total) {
        PdvVendaCabecalho c = new PdvVendaCabecalho();
        c.setId(77L);
        c.setValorTotalDocumento(bd(total));
        return c;
    }

    private VendaService vendaService;

    private VendaTefOrquestrador orquestrador(TefTestSupport s, TefParcelamentoPolicy policy) {
        vendaService = mock(VendaService.class);
        when(vendaService.finalizarVenda(any(), any())).thenAnswer(inv -> inv.getArgument(0));
        return new VendaTefOrquestrador(vendaService, s.service(), mock(SessaoPdv.class), policy);
    }

    @Test
    @DisplayName("parcelas escolhidas chegam ao TEF/pagamento; parcelamento fora da regra é recusado sem cobrar")
    void parcelasNoOrquestrador() {
        TefTestSupport s = new TefTestSupport();
        VendaTefOrquestrador o = orquestrador(s, new TefParcelamentoPolicy(12, bd("10.00")));

        o.finalizar(cupom("100.00"), List.of(new PagamentoLancado(forma("03"), bd("100.00")).comParcelas(4)));
        assertThat(s.todas()).hasSize(1);
        assertThat(s.todas().get(0).getParcelas()).isEqualTo(4);
        assertThat(s.todas().get(0).getSituacao()).isEqualTo(StatusTef.CONFIRMADA);

        TefTestSupport s2 = new TefTestSupport();
        VendaTefOrquestrador o2 = orquestrador(s2, new TefParcelamentoPolicy(12, bd("10.00")));
        assertThatThrownBy(() -> o2.finalizar(cupom("30.00"),
                List.of(new PagamentoLancado(forma("03"), bd("30.00")).comParcelas(4))))
                .isInstanceOf(TefException.class);
        assertThat(s2.todas()).isEmpty();
        verify(vendaService, never()).finalizarVenda(any(), any());
    }

    @Test
    @DisplayName("progresso informa as etapas e o cancelamento pedido após a 1a aprovação desfaz tudo e não grava a venda")
    void cancelamentoEntreEtapas() {
        TefTestSupport s = new TefTestSupport();
        VendaTefOrquestrador o = orquestrador(s, TefParcelamentoPolicy.padrao());
        List<String> etapas = new ArrayList<>();
        AtomicReference<Boolean> cancelar = new AtomicReference<>(false);
        TefProgressoListener listener = new TefProgressoListener() {
            @Override
            public void etapa(String mensagem) {
                etapas.add(mensagem);
                if (mensagem.contains("aprovado")) {
                    cancelar.set(true); // operador clica cancelar logo após a 1a aprovação
                }
            }

            @Override
            public boolean cancelamentoSolicitado() {
                return cancelar.get();
            }
        };
        assertThatThrownBy(() -> o.finalizar(cupom("100.00"), List.of(
                new PagamentoLancado(forma("03"), bd("50.00")),
                new PagamentoLancado(forma("04"), bd("50.00"))), listener))
                .isInstanceOf(TefException.class).hasMessageContaining("cancelada pelo operador");

        assertThat(etapas).anyMatch(e -> e.startsWith("Pagamento 1 de 2")).anyMatch(e -> e.contains("aprovado"));
        assertThat(s.todas()).hasSize(1);
        assertThat(s.todas().get(0).getSituacao()).isEqualTo(StatusTef.DESFEITA);
        verify(vendaService, never()).finalizarVenda(any(), any());
    }

    @Test
    @DisplayName("sem pedido de cancelamento, o fluxo com listener conclui e informa gravação/confirmação")
    void fluxoCompletoComProgresso() {
        TefTestSupport s = new TefTestSupport();
        VendaTefOrquestrador o = orquestrador(s, TefParcelamentoPolicy.padrao());
        List<String> etapas = new ArrayList<>();
        TefProgressoModel modelo = new TefProgressoModel(120);
        modelo.observar(etapas::add);
        o.finalizar(cupom("40.00"), List.of(new PagamentoLancado(forma("04"), bd("40.00"))), modelo);
        assertThat(etapas).anyMatch(e -> e.contains("Gravando a venda")).anyMatch(e -> e.contains("Confirmando"));
        assertThat(s.todas().get(0).getSituacao()).isEqualTo(StatusTef.CONFIRMADA);
    }

    // ------------------------------------------------------------------ reimpressão

    @Test
    @DisplayName("reimprimirUltimo envia vias marcadas REIMPRESSAO; sem transação devolve 0; lista do dia delega ao repositório")
    void reimpressao() {
        TefTestSupport s = new TefTestSupport();
        ImpressaoService impressao = mock(ImpressaoService.class);
        TefComprovanteService comprovantes = new TefComprovanteService(s.repository, impressao);
        PdvCaixa caixa = new PdvCaixa();
        caixa.setId(5L);

        when(s.repository.findFirstByIdPdvCaixaAndSituacaoInOrderByIdDesc(anyLong(), any())).thenReturn(Optional.empty());
        assertThat(comprovantes.reimprimirUltimo(caixa)).isZero();
        verify(impressao, never()).imprimirBytes(any(), any());

        PdvTefTransacao t = new PdvTefTransacao();
        t.setId(3L);
        t.transitar(StatusTef.APROVADA);
        t.setComprovanteLoja("VIA LOJA");
        t.setComprovanteCliente("VIA CLIENTE");
        when(s.repository.findFirstByIdPdvCaixaAndSituacaoInOrderByIdDesc(anyLong(), any())).thenReturn(Optional.of(t));
        assertThat(comprovantes.reimprimirUltimo(caixa)).isEqualTo(2);
        verify(impressao, times(2)).imprimirBytes(any(), any());
        assertThat(comprovantes.montarVias(List.of(t), true)).allMatch(v -> v.startsWith("*** REIMPRESSAO ***"));
        assertThat(TefComprovanteService.temComprovante(t)).isTrue();

        when(s.repository.findByIdPdvCaixaAndDataCriacaoBetweenOrderByIdDesc(anyLong(), any(), any())).thenReturn(List.of(t));
        assertThat(comprovantes.transacoesDoDia(caixa, LocalDate.now())).containsExactly(t);
    }

    // ------------------------------------------------------------------ estorno

    @Test
    @DisplayName("ESTORNO='S' só nos pagamentos de transações CANCELADA; idempotente; hash intacto")
    void estorno() {
        PdvTotalTipoPagamentoRepository repo = mock(PdvTotalTipoPagamentoRepository.class);
        PdvTotalTipoPagamento pg = new PdvTotalTipoPagamento();
        pg.setEstorno("N");
        pg.setHashRegistro("HASH-ORIGINAL");
        when(repo.findByIdPdvTefTransacaoIn(any())).thenReturn(List.of(pg));
        TefEstornoMarcador m = new TefEstornoMarcador(repo);

        PdvTefTransacao cancelada = new PdvTefTransacao();
        cancelada.setId(1L);
        cancelada.transitar(StatusTef.APROVADA);
        cancelada.transitar(StatusTef.CONFIRMADA);
        cancelada.transitar(StatusTef.CANCELADA);
        PdvTefTransacao confirmada = new PdvTefTransacao();
        confirmada.setId(2L);
        confirmada.transitar(StatusTef.APROVADA);
        confirmada.transitar(StatusTef.CONFIRMADA);

        assertThat(m.marcar(List.of(confirmada))).isZero();
        verify(repo, never()).findByIdPdvTefTransacaoIn(any());

        assertThat(m.marcar(List.of(cancelada, confirmada))).isEqualTo(1);
        assertThat(pg.getEstorno()).isEqualTo("S");
        assertThat(pg.getHashRegistro()).isEqualTo("HASH-ORIGINAL");
        assertThat(m.marcar(List.of(cancelada))).isZero(); // já 'S'
    }
}
