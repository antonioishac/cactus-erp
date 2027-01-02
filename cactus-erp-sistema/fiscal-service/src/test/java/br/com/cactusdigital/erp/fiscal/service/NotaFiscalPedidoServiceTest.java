package br.com.cactusdigital.erp.fiscal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import br.com.cactusdigital.erp.fiscal.client.CadastroClient;
import br.com.cactusdigital.erp.fiscal.client.LojaVirtualClient;
import br.com.cactusdigital.erp.fiscal.client.dto.ClienteFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.PedidoLojaClienteDTO;
import br.com.cactusdigital.erp.fiscal.mapper.FiscalMapper;
import br.com.cactusdigital.erp.fiscal.repository.NotaFiscalConsumidorRepository;
import br.com.cactusdigital.erp.fiscal.repository.NotaFiscalEletronicaRepository;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class NotaFiscalPedidoServiceTest {

    private final CadastroClient cadastro = mock(CadastroClient.class);
    private final LojaVirtualClient loja = mock(LojaVirtualClient.class);
    private final DestinatarioNfe destinatario = new DestinatarioNfe(cadastro, loja);

    @Test
    void desligadoPorPadrao_recusaSemConsultarNada() {
        NotaFiscalPedidoService service = new NotaFiscalPedidoService(mock(NotaFiscalEletronicaRepository.class),
                mock(NotaFiscalConsumidorRepository.class), loja, cadastro, destinatario, mock(NotaFiscalEletronicaService.class),
                new CalculadoraIbsCbs(), new SimplesNacionalIbsCbs(br.com.cactusdigital.erp.fiscal.sefaz.SimplesNacionalProperties.desligado()),
                new PoliticaNfeLoja(false), mock(FiscalMapper.class));

        assertThatThrownBy(() -> service.gerarDePedido(1L, 3304557)).hasMessageContaining("desligada");
        verifyNoInteractions(loja, cadastro);
    }

    @Test
    void rateioFechaOsCentavosNoUltimoItem() {
        assertThat(NotaFiscalPedidoService.ratear(new BigDecimal("10.00"),
                List.of(new BigDecimal("1"), new BigDecimal("1"), new BigDecimal("1"))))
                .containsExactly(new BigDecimal("3.33"), new BigDecimal("3.33"), new BigDecimal("3.34"));
    }

    @Test
    void destinatarioDoPedidoExigeCpfEIbgeDaUf() {
        ClienteFiscalDTO cliente = destinatario.doPedido(pedido("111.444.777-35"), 3304557);
        assertThat(cliente.documento()).isEqualTo("11144477735");
        assertThat(cliente.enderecos().get(0).codigoIbgeUf()).isEqualTo(33);

        assertThatThrownBy(() -> destinatario.doPedido(pedido("11144477735"), 3550308)).hasMessageContaining("IBGE");
        assertThatThrownBy(() -> destinatario.doPedido(pedido(null), 3304557)).hasMessageContaining("CPF");
    }

    private static PedidoLojaClienteDTO pedido(String cpf) {
        return new PedidoLojaClienteDTO(1L, 2L, 3L, "Maria", "m@x.com", cpf, "Rua A", "1", null, "Centro", "20000000",
                "Rio de Janeiro", "RJ", "PIX", new BigDecimal("100"), BigDecimal.ZERO, new BigDecimal("100"), "PAGO", List.of());
    }
}
