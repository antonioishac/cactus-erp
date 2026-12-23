package br.com.cactusdigital.erp.fiscal.sefaz;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import java.security.KeyStore;
import org.springframework.stereotype.Component;

/**
 * A3 pelo repositório de certificados do Windows ({@code Windows-MY}, SunMSCAPI). O KeyStore é carregado sem senha: o
 * PIN é pedido pelo driver do token numa janela do Windows, no momento do uso da chave — a aplicação nunca o vê.
 * Só existe no Windows (servidor Linux/headless não suporta A3 por este caminho).
 */
@Component
class ProvedorCertificadoWindowsMy extends ProvedorCertificadoA3 {

    @Override
    public TipoCertificado tipo() {
        return TipoCertificado.WINDOWS_MY;
    }

    @Override
    protected KeyStore abrirKeyStore(String alias, FiscalProperties.Certificado configuracao) throws Exception {
        if (!System.getProperty("os.name", "").toLowerCase().contains("windows")) {
            throw new BusinessException(FiscalErrorCode.CERTIFICADO_A3_NAO_SUPORTADO,
                    "O tipo WINDOWS_MY só existe em Windows; neste sistema use PKCS11 ou um certificado A1");
        }
        KeyStore keyStore = KeyStore.getInstance("Windows-MY");
        keyStore.load(null, null);
        return keyStore;
    }
}
