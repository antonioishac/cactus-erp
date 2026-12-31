package br.com.cactusdigital.erp.fiscal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.fiscal.client.CadastroClient;
import br.com.cactusdigital.erp.fiscal.client.OsClient;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.OsAberturaClienteDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.OsItemClienteDTO;
import br.com.cactusdigital.erp.fiscal.dto.GerarNotaServicoRequest;
import br.com.cactusdigital.erp.fiscal.entity.ListaServicoMunicipal;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalServico;
import br.com.cactusdigital.erp.fiscal.mapper.FiscalMapper;
import br.com.cactusdigital.erp.fiscal.repository.NotaFiscalServicoRepository;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** Numeração do RPS: automática pela empresa, ou manual sem repetir. */
class NotaServicoRpsTest {

    private final NotaFiscalServicoRepository repository = mock(NotaFiscalServicoRepository.class);
    private final CadastroClient cadastro = mock(CadastroClient.class);
    private final OsClient os = mock(OsClient.class);
    private final ListaServicoMunicipalService listas = mock(ListaServicoMunicipalService.class);
    private final NotaFiscalServicoService service = new NotaFiscalServicoService(
            repository, os, cadastro, listas, mock(br.com.cactusdigital.erp.fiscal.sefaz.TravaSomenteHomologacao.class), null, null, mock(FiscalMapper.class), null);

    @BeforeEach
    void preparar() {
        OsItemClienteDTO item = mock(OsItemClienteDTO.class);
        when(item.tipo()).thenReturn("SERVICO");
        when(item.valorTotal()).thenReturn(BigDecimal.TEN);
        OsAberturaClienteDTO abertura = mock(OsAberturaClienteDTO.class);
        when(abertura.orcamentoAprovado()).thenReturn(true);
        when(abertura.empresaId()).thenReturn(1L);
        when(abertura.itens()).thenReturn(List.of(item));
        when(os.buscarOsAbertura(any())).thenReturn(abertura);
        when(listas.buscarEntidade(any())).thenReturn(new ListaServicoMunicipal());
    }

    private void configurada(String serie, Long proximo) {
        EmpresaConfiguracaoFiscalDTO config = mock(EmpresaConfiguracaoFiscalDTO.class);
        when(config.serieNfse()).thenReturn(serie);
        when(config.proximoNumeroNfse()).thenReturn(proximo);
        when(cadastro.buscarConfiguracaoFiscal(1L)).thenReturn(config);
    }

    private NotaFiscalServico gerar(String numero) {
        service.gerarDeOs(5L, new GerarNotaServicoRequest(numero, null, "202612", 1L));
        ArgumentCaptor<NotaFiscalServico> salva = ArgumentCaptor.forClass(NotaFiscalServico.class);
        verify(repository).save(salva.capture());
        return salva.getValue();
    }

    @Test
    void semNumeroReservaOProximoEPulaOQueJaFoiDigitado() {
        configurada("1", 10L);
        EmpresaConfiguracaoFiscalDTO dez = mock(EmpresaConfiguracaoFiscalDTO.class);
        when(dez.proximoNumeroNfse()).thenReturn(10L);
        EmpresaConfiguracaoFiscalDTO onze = mock(EmpresaConfiguracaoFiscalDTO.class);
        when(onze.proximoNumeroNfse()).thenReturn(11L);
        when(cadastro.reservarProximoNumeroNfse(1L)).thenReturn(dez, onze);
        when(repository.existsByEmpresaIdAndSerieRpsAndNumeroRps(1L, "1", "10")).thenReturn(true);

        NotaFiscalServico nota = gerar(null);

        assertThat(nota.getNumeroRps()).isEqualTo("11");
        assertThat(nota.getSerieRps()).isEqualTo("1");
    }

    @Test
    void numeroManualRepetidoERecusado() {
        configurada("1", 10L);
        when(repository.existsByEmpresaIdAndSerieRpsAndNumeroRps(1L, null, "77")).thenReturn(true);

        assertThatThrownBy(() -> gerar("77")).isInstanceOf(ConflictException.class);
        verify(cadastro, never()).reservarProximoNumeroNfse(any());
    }

    @Test
    void semNumeroESemConfiguracaoPedeParaConfigurar() {
        configurada(null, null);

        assertThatThrownBy(() -> gerar(" ")).isInstanceOf(BusinessException.class).hasMessageContaining("Informe o número do RPS");
    }
}
