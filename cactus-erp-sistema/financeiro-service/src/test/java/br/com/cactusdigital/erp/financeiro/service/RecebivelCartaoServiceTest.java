package br.com.cactusdigital.erp.financeiro.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.financeiro.dto.BaixaRecebivelRequest;
import br.com.cactusdigital.erp.financeiro.dto.ConciliacaoRecebivelRequest;
import br.com.cactusdigital.erp.financeiro.dto.TaxaAdquirenciaRequest;
import br.com.cactusdigital.erp.financeiro.entity.ModalidadeRecebivel;
import br.com.cactusdigital.erp.financeiro.entity.RecebivelCartao;
import br.com.cactusdigital.erp.financeiro.entity.OrigemMovimentoCaixa;
import br.com.cactusdigital.erp.financeiro.entity.SituacaoRecebivel;
import br.com.cactusdigital.erp.financeiro.entity.TipoMovimentoCaixa;
import br.com.cactusdigital.erp.financeiro.entity.TaxaAdquirencia;
import br.com.cactusdigital.erp.financeiro.mapper.RecebivelMapper;
import br.com.cactusdigital.erp.financeiro.repository.RecebivelCartaoRepository;
import br.com.cactusdigital.erp.financeiro.repository.TaxaAdquirenciaRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

class RecebivelCartaoServiceTest {

    private final RecebivelCartaoRepository repository = mock(RecebivelCartaoRepository.class);
    private final RecebivelMapper mapper = mock(RecebivelMapper.class);
    private final MovimentoCaixaBancoService movimentoService = mock(MovimentoCaixaBancoService.class);
    private final org.springframework.context.ApplicationEventPublisher publisher = mock(org.springframework.context.ApplicationEventPublisher.class);
    private final RecebivelCartaoService service = new RecebivelCartaoService(repository, mapper, movimentoService, publisher);

    private final TaxaAdquirenciaRepository taxaRepository = mock(TaxaAdquirenciaRepository.class);
    private final TaxaAdquirenciaService taxaService = new TaxaAdquirenciaService(taxaRepository, mock(RecebivelMapper.class));

    private RecebivelCartao recebivel(SituacaoRecebivel situacao) {
        RecebivelCartao r = RecebivelCartao.builder().empresaId(1L).valorBruto(new BigDecimal("100.00")).valorLiquido(new BigDecimal("97.00")).situacao(situacao).build();
        when(repository.buscarParaAtualizar(5L)).thenReturn(Optional.of(r));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        return r;
    }

    @Test
    void baixaSemValorUsaOLiquido() {
        RecebivelCartao r = recebivel(SituacaoRecebivel.A_RECEBER);

        service.baixar(5L, new BaixaRecebivelRequest(LocalDate.of(2026, 12, 31), null, 3L, "ok"));

        assertThat(r.getSituacao()).isEqualTo(SituacaoRecebivel.RECEBIDO);
        assertThat(r.getValorRecebido()).isEqualByComparingTo("97.00");
        assertThat(r.getContaBancariaId()).isEqualTo(3L);
        assertThat(r.getDataRecebimento()).isEqualTo(LocalDate.of(2026, 12, 31));
    }

    @Test
    void baixaComContaLancaEntradaDoValorRecebidoNaConta() {
        recebivel(SituacaoRecebivel.A_RECEBER);

        service.baixar(5L, new BaixaRecebivelRequest(LocalDate.of(2026, 12, 31), null, 3L, null));

        org.mockito.Mockito.verify(movimentoService).registrar(eq(3L), eq(TipoMovimentoCaixa.ENTRADA),
                eq(OrigemMovimentoCaixa.RECEBIVEL_CARTAO), any(), eq(new BigDecimal("97.00")), eq(LocalDate.of(2026, 12, 31)),
                any(), any());
    }

    @Test
    void baixaPublicaEventoContabilComBrutoComoPrincipalETaxaComoDesconto() {
        recebivel(SituacaoRecebivel.A_RECEBER);

        service.baixar(5L, new BaixaRecebivelRequest(LocalDate.of(2026, 12, 31), null, null, null));

        var captor = org.mockito.ArgumentCaptor.forClass(Object.class);
        org.mockito.Mockito.verify(publisher).publishEvent(captor.capture());
        var ev = (br.com.cactusdigital.erp.financeiro.event.ContabilizacaoSolicitadaEvent) captor.getValue();
        assertThat(ev.evento()).isEqualTo("RECEBIVEL_CARTAO_BAIXADO");
        assertThat(ev.valor()).isEqualByComparingTo("97.00");
        assertThat(ev.principal()).isEqualByComparingTo("100.00");
        assertThat(ev.desconto()).isEqualByComparingTo("3.00");
        assertThat(ev.juros()).isEqualByComparingTo("0");
    }

    @Test
    void baixaComValorMaiorQueOBrutoSeparaADiferencaEmJuros() {
        recebivel(SituacaoRecebivel.A_RECEBER);

        service.baixar(5L, new BaixaRecebivelRequest(LocalDate.of(2026, 12, 31), new BigDecimal("101.50"), null, null));

        var captor = org.mockito.ArgumentCaptor.forClass(Object.class);
        org.mockito.Mockito.verify(publisher).publishEvent(captor.capture());
        var ev = (br.com.cactusdigital.erp.financeiro.event.ContabilizacaoSolicitadaEvent) captor.getValue();
        assertThat(ev.juros()).isEqualByComparingTo("1.50");
        assertThat(ev.desconto()).isEqualByComparingTo("0");
    }

    @Test
    void baixaSemContaNaoMexeEmSaldoNenhum() {
        recebivel(SituacaoRecebivel.A_RECEBER);

        service.baixar(5L, new BaixaRecebivelRequest(LocalDate.of(2026, 12, 31), null, null, null));

        org.mockito.Mockito.verifyNoInteractions(movimentoService);
    }

    @Test
    void baixaComValorInformadoArredondaHalfUp() {
        RecebivelCartao r = recebivel(SituacaoRecebivel.A_RECEBER);

        service.baixar(5L, new BaixaRecebivelRequest(LocalDate.of(2026, 12, 31), new BigDecimal("96.995"), null, null));

        assertThat(r.getValorRecebido()).isEqualByComparingTo("97.00");
    }

    @Test
    void naoBaixaDuasVezesNemCancelado() {
        recebivel(SituacaoRecebivel.RECEBIDO);
        assertThatThrownBy(() -> service.baixar(5L, new BaixaRecebivelRequest(LocalDate.now(), null, null, null)))
                .isInstanceOf(BusinessException.class);
        recebivel(SituacaoRecebivel.CANCELADO);
        assertThatThrownBy(() -> service.baixar(5L, new BaixaRecebivelRequest(LocalDate.now(), null, null, null)))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void conciliaSomenteRecebidoEUmaVez() {
        RecebivelCartao r = recebivel(SituacaoRecebivel.RECEBIDO);

        service.conciliar(5L, new ConciliacaoRecebivelRequest(LocalDate.of(2026, 12, 31), "EXT-1"));
        assertThat(r.isConciliado()).isTrue();
        assertThat(r.getReferenciaConciliacao()).isEqualTo("EXT-1");

        assertThatThrownBy(() -> service.conciliar(5L, new ConciliacaoRecebivelRequest(LocalDate.now(), null)))
                .isInstanceOf(BusinessException.class);

        recebivel(SituacaoRecebivel.A_RECEBER);
        assertThatThrownBy(() -> service.conciliar(5L, new ConciliacaoRecebivelRequest(LocalDate.now(), null)))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void recebivelInexistenteDa404() {
        when(repository.buscarParaAtualizar(9L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.buscarPorId(9L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void listagemUsaSpecificationEPaginacao() {
        when(repository.findAll(any(org.springframework.data.jpa.domain.Specification.class), any(org.springframework.data.domain.Pageable.class)))
                .thenReturn(Page.empty());

        assertThat(service.listar(1L, SituacaoRecebivel.A_RECEBER, ModalidadeRecebivel.CREDITO, "visa", null, null, null, null, null,
                null, null, null, null, false, PageRequest.of(0, 20)).getTotalElements()).isZero();
    }

    @Test
    void resolverCaiParaTaxaPadraoQuandoNaoHaDaBandeira() {
        TaxaAdquirencia padrao = TaxaAdquirencia.builder().empresaId(1L).modalidade(ModalidadeRecebivel.CREDITO).percentualTaxa(new BigDecimal("4")).build();
        when(taxaRepository.findByEmpresaIdAndBandeiraAndModalidadeAndAtivoTrue(1L, "ELO", ModalidadeRecebivel.CREDITO)).thenReturn(Optional.empty());
        when(taxaRepository.findByEmpresaIdAndBandeiraAndModalidadeAndAtivoTrue(1L, "TODAS", ModalidadeRecebivel.CREDITO)).thenReturn(Optional.of(padrao));

        assertThat(taxaService.resolver(1L, " elo ", ModalidadeRecebivel.CREDITO)).contains(padrao);
    }

    @Test
    void resolverPrefereTaxaDaBandeira() {
        TaxaAdquirencia visa = TaxaAdquirencia.builder().empresaId(1L).bandeira("VISA").modalidade(ModalidadeRecebivel.CREDITO).percentualTaxa(new BigDecimal("2")).build();
        when(taxaRepository.findByEmpresaIdAndBandeiraAndModalidadeAndAtivoTrue(1L, "VISA", ModalidadeRecebivel.CREDITO)).thenReturn(Optional.of(visa));

        assertThat(taxaService.resolver(1L, "visa", ModalidadeRecebivel.CREDITO)).contains(visa);
    }

    @Test
    void resolverSemNenhumaConfiguracaoRetornaVazio() {
        when(taxaRepository.findByEmpresaIdAndBandeiraAndModalidadeAndAtivoTrue(any(), any(), any())).thenReturn(Optional.empty());

        assertThat(taxaService.resolver(1L, null, ModalidadeRecebivel.PIX)).isEmpty();
    }

    @Test
    void taxaDuplicadaEhRejeitada() {
        when(taxaRepository.existsByEmpresaIdAndBandeiraAndModalidade(1L, "TODAS", ModalidadeRecebivel.PIX)).thenReturn(true);

        assertThatThrownBy(() -> taxaService.criar(new TaxaAdquirenciaRequest(1L, " ", ModalidadeRecebivel.PIX, BigDecimal.ONE, null)))
                .isInstanceOf(BusinessException.class);
    }
}
