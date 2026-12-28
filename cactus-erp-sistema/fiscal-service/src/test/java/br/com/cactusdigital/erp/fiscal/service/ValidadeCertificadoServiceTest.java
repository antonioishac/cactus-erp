package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.client.CadastroClient;
import br.com.cactusdigital.erp.fiscal.dto.ValidadeCertificadoResponse.Situacao;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import br.com.cactusdigital.erp.fiscal.sefaz.CertificadoDigitalProvider;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ValidadeCertificadoServiceTest {

    private final CertificadoDigitalProvider provider = mock(CertificadoDigitalProvider.class);
    private final ValidadeCertificadoService service = new ValidadeCertificadoService(mock(CadastroClient.class), provider);

    private Situacao situacaoCom(long dias) {
        when(provider.validadeA1(any())).thenReturn(Optional.of(Instant.now().plus(Duration.ofDays(dias))));
        return service.consultar(1L).situacao();
    }

    @Test
    void alertaTrintaDiasAntes() {
        assertThat(situacaoCom(90)).isEqualTo(Situacao.VALIDO);
        assertThat(situacaoCom(20)).isEqualTo(Situacao.VENCE_EM_BREVE);
        assertThat(situacaoCom(-2)).isEqualTo(Situacao.VENCIDO);
    }

    @Test
    void a3NaoEhAbertoEErroNaoVazaDetalhe() {
        when(provider.validadeA1(any())).thenReturn(Optional.empty());
        assertThat(service.consultar(1L).situacao()).isEqualTo(Situacao.A3_NAO_VERIFICADO);
        when(provider.validadeA1(any())).thenThrow(new BusinessException(FiscalErrorCode.CERTIFICADO_INVALIDO, "caminho"));
        assertThat(service.consultar(1L).situacao()).isEqualTo(Situacao.ILEGIVEL);
    }
}
