package br.com.cactusdigital.erp.fiscal.sefaz;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Regra da trava para os caminhos ACBr: o certificado real não é conhecido, então empresa A3 nunca vai a produção. */
class TravaSomenteHomologacaoAcbrTest {

    private final FiscalProperties properties = mock(FiscalProperties.class);
    private final TravaSomenteHomologacao trava;

    TravaSomenteHomologacaoAcbrTest() {
        when(properties.certificados()).thenReturn(Map.of());
        trava = new TravaSomenteHomologacao(properties);
    }

    private static EmpresaConfiguracaoFiscalDTO config(String tipo, String alias, String ambiente) {
        return new EmpresaConfiguracaoFiscalDTO(1L, tipo, alias, ambiente, "1", 1L, "1", 1L, "1", 1L, "1", 1L, "1", 1L);
    }

    @Test
    void a3EmProducaoEhRecusado() {
        assertThatThrownBy(() -> trava.verificarViaAcbr(config("A3", "x", "PRODUCAO"), AmbienteFiscal.PRODUCAO))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.CERTIFICADO_SOMENTE_HOMOLOGACAO));
    }

    @Test
    void a3ComAmbienteCorrenteDeProducaoEhRecusadoMesmoComDocumentoEmHomologacao() {
        assertThatThrownBy(() -> trava.verificarViaAcbr(config("A3", "x", "PRODUCAO"), AmbienteFiscal.HOMOLOGACAO))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void a3EmHomologacaoPassa() {
        assertThatCode(() -> trava.verificarViaAcbr(config("A3", "x", "HOMOLOGACAO"), AmbienteFiscal.HOMOLOGACAO))
                .doesNotThrowAnyException();
    }

    @Test
    void a1EmProducaoSemAliasA3Passa() {
        assertThatCode(() -> trava.verificarViaAcbr(config("A1", null, "PRODUCAO"), AmbienteFiscal.PRODUCAO))
                .doesNotThrowAnyException();
    }

    @Test
    void semConfiguracaoNaoFazNada() {
        assertThatCode(() -> trava.verificarViaAcbr(null, AmbienteFiscal.PRODUCAO)).doesNotThrowAnyException();
    }
}
