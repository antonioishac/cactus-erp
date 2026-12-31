package br.com.cactusdigital.erp.vendas.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.vendas.client.EstornoRecebiveisVendaPdvClientRequest;
import br.com.cactusdigital.erp.vendas.client.FinanceiroClient;
import br.com.cactusdigital.erp.vendas.client.RecebiveisVendaPdvClientRequest;
import br.com.cactusdigital.erp.vendas.entity.SituacaoVendaPdv;
import br.com.cactusdigital.erp.vendas.entity.VendaPdv;
import br.com.cactusdigital.erp.vendas.mapper.VendaPdvMapper;
import br.com.cactusdigital.erp.vendas.repository.VendaPdvDevolucaoRepository;
import br.com.cactusdigital.erp.vendas.event.AjusteContabilSolicitadoEvent;
import br.com.cactusdigital.erp.vendas.event.ContabilizacaoSolicitadaEvent;
import br.com.cactusdigital.erp.vendas.event.EstornoContabilSolicitadoEvent;
import br.com.cactusdigital.erp.vendas.repository.VendaPdvRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class VendaPdvServiceRecebiveisTest {

    private final VendaPdvRepository repository = mock(VendaPdvRepository.class);
    private final FinanceiroClient financeiro = mock(FinanceiroClient.class);
    private final VendaPdvDevolucaoRepository devolucoes = mock(VendaPdvDevolucaoRepository.class);
    private final org.springframework.context.ApplicationEventPublisher eventos =
            mock(org.springframework.context.ApplicationEventPublisher.class);
    private final VendaPdvService service = new VendaPdvService(repository, mock(br.com.cactusdigital.erp.vendas.repository.VendedorRepository.class),
            new CalculoComissaoService(null), devolucoes, financeiro, mock(VendaPdvMapper.class),
            eventos);
    private final JsonMapper json = JsonMapper.builder().build();

    VendaPdvServiceRecebiveisTest() {
        ReflectionTestUtils.setField(service, "fusoHorario", "America/Sao_Paulo");
        when(devolucoes.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    private JsonNode venda(String pagamentos, String valorFinal) throws Exception {
        return json.readTree("""
                {"registroId":10,"lojaId":1,"idOrigem":"V-1","pdvCaixaId":2,"dispositivoId":"DISP-A","dataHoraVenda":"2026-12-01T10:00:00",
                 "valorFinal":"%s","valorRecebido":"%s","valorTroco":"0","situacao":"F",
                 "itens":[{"numeroItem":1,"produtoId":5,"quantidade":"1","valorUnitario":"%s","valorTotal":"%s"}],
                 "pagamentos":%s}""".formatted(valorFinal, valorFinal, valorFinal, valorFinal, pagamentos));
    }

    @Test
    void camposTefDoPagamentoViramRecebivelNoFinanceiro() throws Exception {
        JsonNode m = venda("""
                [{"codigoPagamentoNfce":"03","valor":"100.00","nsu":"123","rede":"REDE","cartaoDebitoCredito":"C",
                  "autorizacao":"AUT9","bandeira":"VISA","parcelas":3,"tefTransacaoId":"77"}]""", "100.00");

        assertThat(service.registrarVenda(m)).isTrue();

        ArgumentCaptor<RecebiveisVendaPdvClientRequest> c = ArgumentCaptor.forClass(RecebiveisVendaPdvClientRequest.class);
        verify(financeiro).registrarRecebiveisVendaPdv(c.capture());
        RecebiveisVendaPdvClientRequest req = c.getValue();
        assertThat(req.registroId()).isEqualTo(10L);
        assertThat(req.empresaId()).isEqualTo(1L);
        assertThat(req.pdvDispositivoId()).isEqualTo("DISP-A");
        assertThat(req.dataVenda()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(req.pagamentos()).singleElement().satisfies(p -> {
            assertThat(p.codigoPagamentoNfce()).isEqualTo("03");
            assertThat(p.tefTransacaoId()).isEqualTo("77");
            assertThat(p.bandeira()).isEqualTo("VISA");
            assertThat(p.autorizacao()).isEqualTo("AUT9");
            assertThat(p.parcelas()).isEqualTo(3);
            assertThat(p.valor()).isEqualByComparingTo(new BigDecimal("100.00"));
            assertThat(p.nsu()).isEqualTo("123");
            assertThat(p.adquirente()).isEqualTo("REDE");
        });
    }

    @Test
    void payloadAntigoSemCamposTefContinuaFuncionando() throws Exception {
        JsonNode m = venda("[{\"codigoPagamentoNfce\":\"17\",\"valor\":\"30.00\"}]", "30.00");

        assertThat(service.registrarVenda(m)).isTrue();

        ArgumentCaptor<RecebiveisVendaPdvClientRequest> c = ArgumentCaptor.forClass(RecebiveisVendaPdvClientRequest.class);
        verify(financeiro).registrarRecebiveisVendaPdv(c.capture());
        assertThat(c.getValue().pagamentos()).singleElement().satisfies(p -> {
            assertThat(p.tefTransacaoId()).isNull();
            assertThat(p.parcelas()).isNull();
        });
    }

    @Test
    void dinheiroEPagamentoEstornadoNaoGeramRecebivel() throws Exception {
        JsonNode soDinheiro = venda("[{\"codigoPagamentoNfce\":\"01\",\"valor\":\"20.00\"}]", "20.00");
        service.registrarVenda(soDinheiro);
        verify(financeiro, never()).registrarRecebiveisVendaPdv(any());

        JsonNode estornado = venda("[{\"codigoPagamentoNfce\":\"03\",\"valor\":\"20.00\",\"estornado\":true},{\"codigoPagamentoNfce\":\"01\",\"valor\":\"20.00\"}]", "20.00");
        service.registrarVenda(estornado);
        verify(financeiro, never()).registrarRecebiveisVendaPdv(any());
    }

    @Test
    void vendaFechadaPedeAContabilizacaoPeloValorFinal() throws Exception {
        service.registrarVenda(venda("[{\"codigoPagamentoNfce\":\"01\",\"valor\":\"20.00\"}]", "20.00"));

        verify(eventos).publishEvent(new ContabilizacaoSolicitadaEvent(1L, "PDV_VENDA_FATURADA", null,
                new BigDecimal("20.00"), LocalDate.of(2026, 12, 1), "Venda PDV #null"));
    }

    @Test
    void reentregaDaVendaNaoChamaOFinanceiroDeNovo() throws Exception {
        when(repository.existsByRegistroSincronizacaoId(10L)).thenReturn(true);

        assertThat(service.registrarVenda(venda("[{\"codigoPagamentoNfce\":\"03\",\"valor\":\"10.00\"}]", "10.00"))).isFalse();

        verify(financeiro, never()).registrarRecebiveisVendaPdv(any());
    }

    @Test
    void devolucaoParcialEstornaAComissaoNaProporcaoAteZerar() throws Exception {
        VendaPdv venda = VendaPdv.builder().empresaId(1L).idOrigem("V-1").situacao(SituacaoVendaPdv.FECHADA)
                .valorComissao(new BigDecimal("10")).valorFinal(new BigDecimal("99.99")).build();
        venda.getItens().add(br.com.cactusdigital.erp.vendas.entity.VendaPdvItem.builder().numeroItem(1)
                .quantidade(new BigDecimal("3")).valorTotal(new BigDecimal("100")).build());
        when(repository.findByEmpresaIdAndIdOrigem(1L, "V-1")).thenReturn(Optional.of(venda));

        String[] esperado = {"6.666667", "3.333333", "0"};
        for (int n = 0; n < 3; n++) {
            service.registrarDevolucao(json.readTree("""
                    {"registroId":%d,"lojaId":1,"vendaIdOrigem":"V-1","numeroItem":1,"quantidadeDevolvida":"1",
                     "valorDevolvido":"33.33","pdvGerenteAutorizadorId":2,"dataHoraDevolucao":"2026-12-02T09:00:00"}""".formatted(n)));
            assertThat(venda.getValorComissao()).isEqualByComparingTo(esperado[n]);
        }
        // o lançamento contábil acompanha: dois ajustes e, devolvido tudo, o estorno
        verify(eventos).publishEvent(new AjusteContabilSolicitadoEvent(1L, "PDV_VENDA_FATURADA", null,
                new BigDecimal("66.66"), "Devolução na venda PDV #null"));
        verify(eventos).publishEvent(new AjusteContabilSolicitadoEvent(1L, "PDV_VENDA_FATURADA", null,
                new BigDecimal("33.33"), "Devolução na venda PDV #null"));
        verify(eventos).publishEvent(new EstornoContabilSolicitadoEvent(1L, "PDV_VENDA_FATURADA", null,
                "Devolução na venda PDV #null"));
    }

    @Test
    void cancelamentoEstornaOsRecebiveisDaVenda() throws Exception {
        VendaPdv existente = VendaPdv.builder().empresaId(1L).registroSincronizacaoId(10L).idOrigem("V-1").pdvDispositivoId("DISP-A")
                .situacao(SituacaoVendaPdv.FECHADA).build();
        when(repository.findByEmpresaIdAndIdOrigem(1L, "V-1")).thenReturn(Optional.of(existente));
        JsonNode cancelamento = json.readTree("""
                {"registroId":55,"lojaId":1,"vendaIdOrigem":"V-1","dataHoraCancelamento":"2026-12-02T09:00:00",
                 "pdvOperadorId":1,"pdvGerenteAutorizadorId":2,"justificativa":"cliente desistiu"}""");

        assertThat(service.registrarCancelamento(cancelamento)).isTrue();

        ArgumentCaptor<EstornoRecebiveisVendaPdvClientRequest> c = ArgumentCaptor.forClass(EstornoRecebiveisVendaPdvClientRequest.class);
        verify(financeiro).estornarRecebiveisVendaPdv(c.capture());
        assertThat(c.getValue().vendaRegistroId()).isEqualTo(10L);
        verify(eventos).publishEvent(new EstornoContabilSolicitadoEvent(1L, "PDV_VENDA_FATURADA", null,
                "Venda PDV #null cancelada"));
        assertThat(c.getValue().registroCancelamentoId()).isEqualTo(55L);
        assertThat(c.getValue().empresaId()).isEqualTo(1L);
    }
}
