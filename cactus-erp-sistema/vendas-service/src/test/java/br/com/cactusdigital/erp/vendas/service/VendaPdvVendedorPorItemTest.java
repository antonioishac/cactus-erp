package br.com.cactusdigital.erp.vendas.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.vendas.client.FinanceiroClient;
import br.com.cactusdigital.erp.vendas.entity.VendaPdv;
import br.com.cactusdigital.erp.vendas.entity.Vendedor;
import br.com.cactusdigital.erp.vendas.mapper.VendaPdvMapper;
import br.com.cactusdigital.erp.vendas.repository.VendaComissaoRepository;
import br.com.cactusdigital.erp.vendas.repository.VendaPdvDevolucaoRepository;
import br.com.cactusdigital.erp.vendas.repository.VendaPdvRepository;
import br.com.cactusdigital.erp.vendas.repository.VendedorRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;

class VendaPdvVendedorPorItemTest {

    private final VendaPdvRepository repository = mock(VendaPdvRepository.class);
    private final VendedorRepository vendedores = mock(VendedorRepository.class);
    private final VendaPdvDevolucaoRepository devolucoes = mock(VendaPdvDevolucaoRepository.class);
    private final VendaPdvService service = new VendaPdvService(repository, vendedores, new CalculoComissaoService(null),
            devolucoes, mock(FinanceiroClient.class), mock(VendaPdvMapper.class),
            mock(org.springframework.context.ApplicationEventPublisher.class));
    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void comissaoSegueOVendedorDoItemEADevolucaoEstornaSoODele() throws Exception {
        ReflectionTestUtils.setField(service, "fusoHorario", "America/Sao_Paulo");
        when(devolucoes.save(any())).thenAnswer(i -> i.getArgument(0));
        for (long[] v : new long[][] {{7, 10}, {8, 5}}) {
            Vendedor vendedor = mock(Vendedor.class);
            when(vendedor.getComissaoPercentual()).thenReturn(BigDecimal.valueOf(v[1]));
            when(vendedores.findById(v[0])).thenReturn(Optional.of(vendedor));
        }
        String item = "{\"numeroItem\":%d,\"produtoId\":5,\"quantidade\":\"2\",\"valorUnitario\":\"50\",\"valorTotal\":\"100\"%s}";
        service.registrarVenda(json.readTree("""
                {"registroId":10,"lojaId":1,"idOrigem":"V-1","pdvCaixaId":2,"dispositivoId":"DISP-A",
                 "dataHoraVenda":"2026-12-01T10:00:00","valorFinal":"200","valorRecebido":"200","valorTroco":"0",
                 "situacao":"F","vendedorId":7,"itens":[%s,%s],
                 "pagamentos":[{"codigoPagamentoNfce":"01","valor":"200"}]}"""
                .formatted(item.formatted(1, ""), item.formatted(2, ",\"vendedorId\":8"))));
        ArgumentCaptor<VendaPdv> salva = ArgumentCaptor.forClass(VendaPdv.class);
        verify(repository).saveAndFlush(salva.capture());
        VendaPdv venda = salva.getValue();
        assertThat(venda.getValorComissao()).isEqualByComparingTo("15");

        when(repository.findByEmpresaIdAndIdOrigem(1L, "V-1")).thenReturn(Optional.of(venda));
        service.registrarDevolucao(json.readTree("""
                {"registroId":11,"lojaId":1,"vendaIdOrigem":"V-1","numeroItem":2,"quantidadeDevolvida":"1",
                 "valorDevolvido":"50","pdvGerenteAutorizadorId":2,"dataHoraDevolucao":"2026-12-02T09:00:00"}"""));
        assertThat(venda.getValorComissao()).isEqualByComparingTo("12.5");

        when(repository.buscarComVendedorNoPeriodo(any(), any(), any())).thenReturn(List.of(venda));
        when(repository.hidratarItens(any())).thenReturn(List.of(venda));
        RelatorioVendasService relatorio = new RelatorioVendasService(mock(
                br.com.cactusdigital.erp.vendas.repository.VendaCabecalhoRepository.class),
                mock(VendaComissaoRepository.class), repository);
        ReflectionTestUtils.setField(relatorio, "fusoHorario", "America/Sao_Paulo");
        assertThat(relatorio.comissoesPorVendedor(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)))
                .extracting(c -> c.vendedorId() + "=" + c.valorComissaoTotal().stripTrailingZeros().toPlainString())
                .containsExactly("7=10", "8=2.5");
    }
}
