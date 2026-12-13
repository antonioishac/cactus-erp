package br.com.cactusdigital.erp.financeiro.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.financeiro.dto.EstornoRecebiveisVendaPdvRequest;
import br.com.cactusdigital.erp.financeiro.dto.RecebivelPdvPagamentoRequest;
import br.com.cactusdigital.erp.financeiro.dto.RecebiveisVendaPdvRequest;
import br.com.cactusdigital.erp.financeiro.dto.RecebiveisVendaPdvResponse;
import br.com.cactusdigital.erp.financeiro.entity.ModalidadeRecebivel;
import br.com.cactusdigital.erp.financeiro.entity.RecebivelCartao;
import br.com.cactusdigital.erp.financeiro.entity.SituacaoRecebivel;
import br.com.cactusdigital.erp.financeiro.entity.TaxaAdquirencia;
import br.com.cactusdigital.erp.financeiro.repository.RecebivelCartaoRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RecebivelCartaoPdvServiceTest {

    private final RecebivelCartaoRepository repository = mock(RecebivelCartaoRepository.class);
    private final TaxaAdquirenciaService taxaService = mock(TaxaAdquirenciaService.class);
    private final RecebivelCartaoPdvService service = new RecebivelCartaoPdvService(repository, taxaService, new CalculadoraRecebivelCartao());

    /** Repositório em memória mínimo: guarda o que foi salvo e responde a existência por chave. */
    private final List<RecebivelCartao> salvos = new ArrayList<>();
    private final Set<String> chaves = new HashSet<>();

    private final LocalDate dia = LocalDate.of(2026, 12, 1);

    @BeforeEach
    void preparar() {
        when(taxaService.resolver(anyLong(), any(), any())).thenReturn(Optional.empty());
        when(repository.existsByPdvDispositivoIdAndTefTransacaoIdAndParcela(any(), any(), anyInt()))
                .thenAnswer(i -> chaves.contains(i.getArgument(0) + "|" + i.getArgument(1) + "|" + i.getArgument(2)));
        when(repository.saveAll(any())).thenAnswer(i -> {
            Iterable<RecebivelCartao> itens = i.getArgument(0);
            for (RecebivelCartao r : itens) {
                salvos.add(r);
                chaves.add(r.getPdvDispositivoId() + "|" + r.getTefTransacaoId() + "|" + r.getParcela());
            }
            return List.copyOf(salvos);
        });
    }

    private RecebivelPdvPagamentoRequest credito(String tef, int parcelas, String valor) {
        return new RecebivelPdvPagamentoRequest(1, "03", new BigDecimal(valor), tef, "visa", "REDE", "123456", "AUT1", parcelas);
    }

    private RecebiveisVendaPdvRequest venda(RecebivelPdvPagamentoRequest... pagamentos) {
        return new RecebiveisVendaPdvRequest(10L, 1L, "DISP-A", dia, "V-1", List.of(pagamentos));
    }

    @Test
    void geraUmRecebivelPorParcelaComTaxaDaBandeira() {
        TaxaAdquirencia taxa = TaxaAdquirencia.builder().empresaId(1L).bandeira("VISA").modalidade(ModalidadeRecebivel.CREDITO)
                .percentualTaxa(new BigDecimal("3.00")).build();
        when(taxaService.resolver(1L, "VISA", ModalidadeRecebivel.CREDITO)).thenReturn(Optional.of(taxa));

        RecebiveisVendaPdvResponse r = service.gerar(venda(credito("77", 3, "100.00")));

        assertThat(r.geradas()).isEqualTo(3);
        assertThat(r.jaExistentes()).isZero();
        assertThat(salvos).hasSize(3);
        RecebivelCartao ultima = salvos.get(2);
        assertThat(ultima.getParcela()).isEqualTo(3);
        assertThat(ultima.getTotalParcelas()).isEqualTo(3);
        assertThat(ultima.getValorBruto()).isEqualByComparingTo("33.34");
        assertThat(ultima.getBandeira()).isEqualTo("VISA");
        assertThat(ultima.getPercentualTaxa()).isEqualByComparingTo("3.00");
        assertThat(ultima.getDataVencimento()).isEqualTo(dia.plusDays(90));
        assertThat(ultima.getSituacao()).isEqualTo(SituacaoRecebivel.A_RECEBER);
        assertThat(ultima.getVendaRegistroId()).isEqualTo(10L);
        assertThat(salvos.stream().map(RecebivelCartao::getValorTaxa).reduce(BigDecimal.ZERO, BigDecimal::add)).isEqualByComparingTo("3.00");
        assertThat(salvos.stream().map(RecebivelCartao::getValorLiquido).reduce(BigDecimal.ZERO, BigDecimal::add)).isEqualByComparingTo("97.00");
    }

    @Test
    void semTaxaConfiguradaTaxaEhZeroEPrazoPadrao() {
        service.gerar(venda(new RecebivelPdvPagamentoRequest(1, "04", new BigDecimal("40.00"), "9", "MASTERCARD", null, null, null, null)));

        assertThat(salvos).singleElement().satisfies(r -> {
            assertThat(r.getModalidade()).isEqualTo(ModalidadeRecebivel.DEBITO);
            assertThat(r.getValorTaxa()).isEqualByComparingTo("0");
            assertThat(r.getValorLiquido()).isEqualByComparingTo("40.00");
            assertThat(r.getDataVencimento()).isEqualTo(dia.plusDays(1));
        });
    }

    @Test
    void pixVenceNoMesmoDia() {
        service.gerar(venda(new RecebivelPdvPagamentoRequest(1, "17", new BigDecimal("25.00"), "5", null, null, null, null, null)));

        assertThat(salvos).singleElement().satisfies(r -> {
            assertThat(r.getModalidade()).isEqualTo(ModalidadeRecebivel.PIX);
            assertThat(r.getDataVencimento()).isEqualTo(dia);
            assertThat(r.getBandeira()).isNull();
        });
    }

    @Test
    void reentregaDaMesmaVendaNaoDuplica() {
        RecebiveisVendaPdvRequest req = venda(credito("77", 2, "100.00"));

        RecebiveisVendaPdvResponse primeira = service.gerar(req);
        RecebiveisVendaPdvResponse segunda = service.gerar(req);

        assertThat(primeira.geradas()).isEqualTo(2);
        assertThat(segunda.geradas()).isZero();
        assertThat(segunda.jaExistentes()).isEqualTo(2);
        assertThat(salvos).hasSize(2);
    }

    @Test
    void tefTransacaoIdIgualEmDispositivosDiferentesNaoColide() {
        service.gerar(venda(credito("77", 1, "10.00")));
        service.gerar(new RecebiveisVendaPdvRequest(11L, 1L, "DISP-B", dia, "V-2", List.of(credito("77", 1, "10.00"))));

        assertThat(salvos).hasSize(2);
    }

    @Test
    void semTefUsaChaveDerivadaDoRegistroEOrdem() {
        service.gerar(venda(new RecebivelPdvPagamentoRequest(2, "03", new BigDecimal("10.00"), null, null, null, null, null, null)));

        assertThat(salvos).singleElement().satisfies(r -> assertThat(r.getTefTransacaoId()).isEqualTo("R10-2"));
    }

    @Test
    void formaDePagamentoQueNaoGeraRecebivelEhRejeitada() {
        assertThatThrownBy(() -> service.gerar(venda(new RecebivelPdvPagamentoRequest(1, "01", new BigDecimal("10.00"), null, null, null, null, null, null))))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void estornoCancelaTodosEEhIdempotente() {
        RecebivelCartao a = RecebivelCartao.builder().empresaId(1L).vendaRegistroId(10L).build();
        RecebivelCartao b = RecebivelCartao.builder().empresaId(1L).vendaRegistroId(10L).situacao(SituacaoRecebivel.RECEBIDO).build();
        when(repository.findByEmpresaIdAndVendaRegistroIdAndSituacaoNot(eq(1L), eq(10L), eq(SituacaoRecebivel.CANCELADO)))
                .thenAnswer(i -> List.of(a, b).stream().filter(r -> r.getSituacao() != SituacaoRecebivel.CANCELADO).toList());

        var primeiro = service.estornar(new EstornoRecebiveisVendaPdvRequest(10L, 99L, 1L));
        var segundo = service.estornar(new EstornoRecebiveisVendaPdvRequest(10L, 99L, 1L));

        assertThat(primeiro.cancelados()).isEqualTo(2);
        assertThat(segundo.cancelados()).isZero();
        assertThat(a.getSituacao()).isEqualTo(SituacaoRecebivel.CANCELADO);
        assertThat(b.getSituacao()).isEqualTo(SituacaoRecebivel.CANCELADO);
        assertThat(a.getRegistroCancelamentoId()).isEqualTo(99L);
        assertThat(a.getDataCancelamento()).isNotNull();
    }
}
