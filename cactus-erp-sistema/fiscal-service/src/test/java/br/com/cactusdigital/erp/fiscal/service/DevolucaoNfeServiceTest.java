package br.com.cactusdigital.erp.fiscal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.fiscal.client.CadastroClient;
import br.com.cactusdigital.erp.fiscal.client.dto.ClienteFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.dto.DevolverNotaFiscalRequest;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronica;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronicaItem;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal;
import br.com.cactusdigital.erp.fiscal.mapper.FiscalMapper;
import br.com.cactusdigital.erp.fiscal.repository.NotaFiscalEletronicaRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class DevolucaoNfeServiceTest {

    private final NotaFiscalEletronicaRepository repository = mock(NotaFiscalEletronicaRepository.class);
    private final CadastroClient cadastro = mock(CadastroClient.class);
    private final DevolucaoNfeService service =
            new DevolucaoNfeService(repository, cadastro, mock(FiscalMapper.class), new CalculadoraIbsCbs());
    private NotaFiscalEletronica original;

    @BeforeEach
    void notaAutorizada() {
        original = NotaFiscalEletronica.builder().vendaId(5L).empresaId(1L).clienteId(2L)
                .situacao(SituacaoNotaFiscal.AUTORIZADA).chaveAcesso("1".repeat(44)).build();
        original.setId(7L);
        original.getItens().add(NotaFiscalEletronicaItem.builder().numeroItem(1).produtoId(9L).descricao("P").cfop("6108")
                .quantidade(new BigDecimal("4")).valorUnitario(new BigDecimal("25")).valorTotal(new BigDecimal("100"))
                .valorBaseIcms(new BigDecimal("100")).valorIcms(new BigDecimal("12"))
                .valorBaseUfDestino(new BigDecimal("100.00")).valorIcmsUfDestino(new BigDecimal("6.00")).build());
        when(repository.findById(7L)).thenReturn(Optional.of(original));
        when(cadastro.buscarCliente(2L)).thenReturn(cliente(null));
        when(cadastro.reservarProximoNumeroNfe(1L)).thenReturn(new EmpresaConfiguracaoFiscalDTO(1L, null, null,
                "HOMOLOGACAO", "1", 11L, null, null, null, null, null, null, null, null));
    }

    @Test
    void devolucaoParcialEProporcionalComCfopDeEntrada() {
        service.devolver(7L, new DevolverNotaFiscalRequest(List.of(new DevolverNotaFiscalRequest.Item(1, BigDecimal.ONE))));

        ArgumentCaptor<NotaFiscalEletronica> salva = ArgumentCaptor.forClass(NotaFiscalEletronica.class);
        verify(repository).save(salva.capture());
        NotaFiscalEletronica devolucao = salva.getValue();
        assertThat(devolucao.getNotaOrigemId()).isEqualTo(7L);
        assertThat(devolucao.getChaveReferenciada()).isEqualTo("1".repeat(44));
        assertThat(devolucao.getValorTotal()).isEqualByComparingTo("25");
        NotaFiscalEletronicaItem item = devolucao.getItens().get(0);
        assertThat(item.getCfop()).isEqualTo("2202");
        assertThat(item.getValorIcms()).isEqualByComparingTo("3");
        assertThat(item.getValorIcmsUfDestino()).isEqualByComparingTo("1.50");
    }

    @Test
    void naoDevolveAlemDoSaldoNemParaContribuinte_semReservarNumero() {
        NotaFiscalEletronica anterior = NotaFiscalEletronica.builder().notaOrigemId(7L).build();
        anterior.getItens().add(NotaFiscalEletronicaItem.builder().produtoId(9L).quantidade(new BigDecimal("3"))
                .valorUnitario(new BigDecimal("25.000000")).build());
        when(repository.buscarDevolucoesAtivas(7L)).thenReturn(List.of(anterior));
        var duas = new DevolverNotaFiscalRequest(List.of(new DevolverNotaFiscalRequest.Item(1, new BigDecimal("2"))));

        assertThatThrownBy(() -> service.devolver(7L, duas)).hasMessageContaining("saldo a devolver (1)");
        when(cadastro.buscarCliente(2L)).thenReturn(cliente("123456"));
        assertThatThrownBy(() -> service.devolver(7L, null)).hasMessageContaining("contribuinte");
        verify(cadastro, never()).reservarProximoNumeroNfe(any());
    }

    private static ClienteFiscalDTO cliente(String inscricaoEstadual) {
        return new ClienteFiscalDTO(2L, "Cliente", "FISICA", "11144477735", inscricaoEstadual, null, List.of(), null);
    }
}
