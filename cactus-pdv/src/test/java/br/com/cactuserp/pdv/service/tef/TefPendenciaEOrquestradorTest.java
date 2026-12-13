package br.com.cactuserp.pdv.service.tef;

import br.com.cactuserp.pdv.config.SessaoPdv;
import br.com.cactuserp.pdv.entity.PdvTefTransacao;
import br.com.cactuserp.pdv.entity.PdvVendaCabecalho;
import br.com.cactuserp.pdv.entity.StatusTef;
import br.com.cactuserp.pdv.entity.StatusVenda;
import br.com.cactuserp.pdv.entity.TipoPagamento;
import br.com.cactuserp.pdv.entity.TipoTransacaoTef;
import br.com.cactuserp.pdv.repository.PdvTotalTipoPagamentoRepository;
import br.com.cactuserp.pdv.repository.PdvVendaCabecalhoRepository;
import br.com.cactuserp.pdv.service.VendaService;
import br.com.cactuserp.pdv.service.VendaService.PagamentoLancado;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Recuperação pós-crash e orquestração CNF/NCN da venda, contra o TEF simulado. */
class TefPendenciaEOrquestradorTest {

    private TefTestSupport s;
    private TefTransacaoService service;
    private PdvVendaCabecalhoRepository cabecalhos;
    private PdvTotalTipoPagamentoRepository pagamentos;
    private TefPendenciaService pendencia;
    private VendaService vendaService;
    private VendaTefOrquestrador orquestrador;

    @BeforeEach
    void setUp() {
        s = new TefTestSupport();
        service = s.service();
        cabecalhos = mock(PdvVendaCabecalhoRepository.class);
        pagamentos = mock(PdvTotalTipoPagamentoRepository.class);
        pendencia = new TefPendenciaService(s.repository, service, s.provider, cabecalhos, pagamentos);
        vendaService = mock(VendaService.class);
        orquestrador = new VendaTefOrquestrador(vendaService, service, mock(SessaoPdv.class));
    }

    private static PdvVendaCabecalho cupom(long id, StatusVenda status, String total) {
        PdvVendaCabecalho c = new PdvVendaCabecalho();
        c.setId(id);
        c.setStatusVenda(status);
        c.setValorTotalDocumento(new BigDecimal(total));
        return c;
    }

    private static TipoPagamento forma(String nfce, boolean tef) {
        TipoPagamento t = new TipoPagamento();
        t.setId(1L);
        t.setDescricao("F" + nfce);
        t.setCodigoPagamentoNfce(nfce);
        t.setTef(tef ? "S" : "N");
        return t;
    }

    private static final LocalDateTime FUTURO = LocalDateTime.now().plusMinutes(5);

    // ------------------------------------------------------------------ crash / pendências

    @Test
    @DisplayName("crash APÓS gravar a venda e ANTES do CNF: na reabertura confirma (CNF)")
    void crashAposVenda() {
        PdvTefTransacao t = service.autorizar(20L, 1, TipoTransacaoTef.CREDITO, new BigDecimal("90.00"), 1, 1L, 1L);
        when(cabecalhos.findById(20L)).thenReturn(Optional.of(cupom(20L, StatusVenda.F, "90.00")));
        when(pagamentos.existsByIdPdvTefTransacao(t.getId())).thenReturn(true);

        assertThat(pendencia.resolver(FUTURO)).isZero();
        assertThat(s.banco.get(t.getId()).getSituacao()).isEqualTo(StatusTef.CONFIRMADA);
        assertThat(s.host.estadoNoHost(t.getReferencia())).isEqualTo(ClienteTefSimulado.EstadoHost.CONFIRMADA);
    }

    @Test
    @DisplayName("crash ANTES de gravar a venda: na reabertura desfaz (NCN) — cliente não fica cobrado")
    void crashAntesDaVenda() {
        PdvTefTransacao t = service.autorizar(21L, 1, TipoTransacaoTef.DEBITO, new BigDecimal("40.00"), 1, 1L, 1L);
        when(cabecalhos.findById(21L)).thenReturn(Optional.of(cupom(21L, StatusVenda.A, "40.00")));

        assertThat(pendencia.resolver(FUTURO)).isZero();
        assertThat(s.banco.get(t.getId()).getSituacao()).isEqualTo(StatusTef.DESFEITA);
        assertThat(s.host.estadoNoHost(t.getReferencia())).isEqualTo(ClienteTefSimulado.EstadoHost.DESFEITA);
    }

    @Test
    @DisplayName("crash no MEIO do pedido (linha INICIADA, host aprovou): desfaz o que o host aprovou")
    void crashNoMeioDoPedido() {
        PdvTefTransacao t = new PdvTefTransacao();
        t.setReferencia("T22-1-1");
        t.setIdPdvVendaCabecalho(22L);
        t.setSequencia(1);
        t.setTipo(TipoTransacaoTef.CREDITO);
        t.setValor(new BigDecimal("15.00"));
        t.setDataCriacao(LocalDateTime.now().minusMinutes(10));
        t.setDataAtualizacao(t.getDataCriacao());
        t = s.gravador.gravar(t);
        s.host.efetuar(new ClienteTef.Solicitacao("T22-1-1", TipoTransacaoTef.CREDITO, new BigDecimal("15.00"), 1, 22L));

        assertThat(pendencia.contarPendentes()).isZero(); // contagem usa o repo mock; o que vale é o resolver abaixo
        assertThat(pendencia.resolver(FUTURO)).isZero();
        assertThat(s.banco.get(t.getId()).getSituacao()).isEqualTo(StatusTef.DESFEITA);
    }

    @Test
    @DisplayName("host fora do ar na reabertura: continua pendente e retenta depois")
    void hostForaNaReabertura() {
        PdvTefTransacao t = service.autorizar(23L, 1, TipoTransacaoTef.CREDITO, new BigDecimal("33.00"), 1, 1L, 1L);
        when(cabecalhos.findById(23L)).thenReturn(Optional.of(cupom(23L, StatusVenda.A, "33.00")));
        s.host.hostIndisponivel = true;
        assertThat(pendencia.resolver(FUTURO)).isEqualTo(1);
        assertThat(s.banco.get(t.getId()).getSituacao()).isEqualTo(StatusTef.APROVADA);
        s.host.hostIndisponivel = false;
        assertThat(pendencia.resolver(FUTURO)).isZero();
        assertThat(s.banco.get(t.getId()).getSituacao()).isEqualTo(StatusTef.DESFEITA);
    }

    @Test
    @DisplayName("carência: transação recém-atualizada (pode estar em andamento) não é tocada pelo job periódico")
    void carencia() {
        PdvTefTransacao t = service.autorizar(24L, 1, TipoTransacaoTef.CREDITO, new BigDecimal("33.00"), 1, 1L, 1L);
        assertThat(pendencia.resolver(LocalDateTime.now().minusMinutes(2))).isZero();
        assertThat(s.banco.get(t.getId()).getSituacao()).isEqualTo(StatusTef.APROVADA);
    }

    // ------------------------------------------------------------------ orquestrador

    @Test
    @DisplayName("sem pagamento TEF delega direto para a venda")
    void semTef() {
        PdvVendaCabecalho c = cupom(30L, StatusVenda.A, "10.00");
        List<PagamentoLancado> pgs = List.of(new PagamentoLancado(forma("01", false), new BigDecimal("10.00")));
        orquestrador.finalizar(c, pgs);
        verify(vendaService).finalizarVenda(c, pgs);
        assertThat(s.todas()).isEmpty();
    }

    @Test
    @DisplayName("aprovado: finaliza a venda com NSU/bandeira/ligação e só então confirma (CNF)")
    void aprovadoFinalizaEConfirma() {
        PdvVendaCabecalho c = cupom(31L, StatusVenda.A, "100.00");
        when(vendaService.finalizarVenda(any(), any())).thenReturn(c);
        orquestrador.finalizar(c, List.of(new PagamentoLancado(forma("03", true), new BigDecimal("100.00"))));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<PagamentoLancado>> cap = ArgumentCaptor.forClass(List.class);
        verify(vendaService).finalizarVenda(any(), cap.capture());
        PagamentoLancado p = cap.getValue().get(0);
        assertThat(p.getNsu()).isNotBlank();
        assertThat(p.getBandeira()).isEqualTo("VISA");
        assertThat(p.getCartaoDc()).isEqualTo("C");
        assertThat(p.getIdTefTransacao()).isNotNull();
        assertThat(s.todas()).singleElement().extracting(PdvTefTransacao::getSituacao).isEqualTo(StatusTef.CONFIRMADA);
    }

    @Test
    @DisplayName("negada: a venda NUNCA é finalizada")
    void negadaNaoFinaliza() {
        PdvVendaCabecalho c = cupom(32L, StatusVenda.A, "100.01");
        assertThatThrownBy(() -> orquestrador.finalizar(c,
                List.of(new PagamentoLancado(forma("03", true), new BigDecimal("100.01")))))
                .isInstanceOf(TefException.class).hasMessageContaining("negada");
        verify(vendaService, never()).finalizarVenda(any(), any());
    }

    @Test
    @DisplayName("dois cartões, o segundo negado: o primeiro aprovado é desfeito (NCN) e a venda não sai")
    void segundoNegadoDesfazPrimeiro() {
        PdvVendaCabecalho c = cupom(33L, StatusVenda.A, "100.01");
        assertThatThrownBy(() -> orquestrador.finalizar(c, List.of(
                new PagamentoLancado(forma("03", true), new BigDecimal("50.00")),
                new PagamentoLancado(forma("04", true), new BigDecimal("50.01")))))
                .isInstanceOf(TefException.class);
        verify(vendaService, never()).finalizarVenda(any(), any());
        List<PdvTefTransacao> todas = s.todas().stream().sorted(java.util.Comparator.comparing(PdvTefTransacao::getSequencia)).toList();
        assertThat(todas).extracting(PdvTefTransacao::getSituacao).containsExactly(StatusTef.DESFEITA, StatusTef.NEGADA);
        assertThat(s.host.estadoNoHost(todas.get(0).getReferencia())).isEqualTo(ClienteTefSimulado.EstadoHost.DESFEITA);
    }

    @Test
    @DisplayName("finalizarVenda falha depois da aprovação: transação é desfeita (NCN) e o erro sobe")
    void vendaFalhaDesfaz() {
        PdvVendaCabecalho c = cupom(34L, StatusVenda.A, "70.00");
        when(vendaService.finalizarVenda(any(), any())).thenThrow(new IllegalStateException("limite de fiado"));
        assertThatThrownBy(() -> orquestrador.finalizar(c,
                List.of(new PagamentoLancado(forma("04", true), new BigDecimal("70.00")))))
                .isInstanceOf(IllegalStateException.class);
        assertThat(s.todas()).singleElement().extracting(PdvTefTransacao::getSituacao).isEqualTo(StatusTef.DESFEITA);
    }

    @Test
    @DisplayName("CNF falha após a venda gravada: fica APROVADA e a pendência confirma depois")
    void cnfFalhaFicaPendente() {
        PdvVendaCabecalho c = cupom(35L, StatusVenda.A, "60.05");
        when(vendaService.finalizarVenda(any(), any())).thenReturn(c);
        orquestrador.finalizar(c, List.of(new PagamentoLancado(forma("03", true), new BigDecimal("60.05"))));
        PdvTefTransacao t = s.todas().get(0);
        assertThat(t.getSituacao()).isEqualTo(StatusTef.APROVADA);

        when(cabecalhos.findById(35L)).thenReturn(Optional.of(cupom(35L, StatusVenda.F, "60.05")));
        when(pagamentos.existsByIdPdvTefTransacao(t.getId())).thenReturn(true);
        assertThat(pendencia.resolver(FUTURO)).isZero();
        assertThat(t.getSituacao()).isEqualTo(StatusTef.CONFIRMADA);
    }

    @Test
    @DisplayName("valor em cartão maior que o total (não existe troco em TEF) é recusado antes de cobrar")
    void tefMaiorQueTotal() {
        PdvVendaCabecalho c = cupom(36L, StatusVenda.A, "50.00");
        assertThatThrownBy(() -> orquestrador.finalizar(c,
                List.of(new PagamentoLancado(forma("03", true), new BigDecimal("60.00")))))
                .isInstanceOf(TefException.class);
        assertThat(s.host.chamadasEfetuar()).isZero();
        verify(vendaService, never()).finalizarVenda(any(), any());
    }

    @Test
    @DisplayName("TEF desligado: pagamento por cartão é recusado, nunca aprovado sem TEF")
    void tefDesligado() {
        when(s.provider.exigir()).thenThrow(new TefException("TEF não está habilitado"));
        PdvVendaCabecalho c = cupom(37L, StatusVenda.A, "50.00");
        assertThatThrownBy(() -> orquestrador.finalizar(c,
                List.of(new PagamentoLancado(forma("03", true), new BigDecimal("50.00")))))
                .isInstanceOf(TefException.class);
        verify(vendaService, never()).finalizarVenda(any(), any());
    }

    @Test
    @DisplayName("forma marcada TEF mas que não é crédito/débito/PIX é recusada")
    void formaInvalida() {
        PdvVendaCabecalho c = cupom(38L, StatusVenda.A, "50.00");
        assertThatThrownBy(() -> orquestrador.finalizar(c,
                List.of(new PagamentoLancado(forma("99", true), new BigDecimal("50.00")))))
                .isInstanceOf(TefException.class).hasMessageContaining("não é crédito, débito ou PIX");
        assertThat(s.host.chamadasEfetuar()).isZero();
    }
}
