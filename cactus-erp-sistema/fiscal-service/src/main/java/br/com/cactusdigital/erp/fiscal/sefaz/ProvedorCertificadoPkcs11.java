package br.com.cactusdigital.erp.fiscal.sefaz;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import java.security.KeyStore;
import java.security.Provider;
import java.security.Security;
import java.util.Arrays;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * A3 por biblioteca PKCS#11 do fabricante (opcional). A biblioteca vem de configuração; o PIN <b>nunca</b>: é pedido
 * por {@link PinInterativo} (console do processo local). Sem console, falha com erro claro em vez de tentar.
 */
@Component
class ProvedorCertificadoPkcs11 extends ProvedorCertificadoA3 {

    private final PinInterativo pin;

    @Autowired
    ProvedorCertificadoPkcs11() {
        this(PinInterativo.console());
    }

    ProvedorCertificadoPkcs11(PinInterativo pin) {
        this.pin = pin;
    }

    @Override
    public TipoCertificado tipo() {
        return TipoCertificado.PKCS11;
    }

    @Override
    protected KeyStore abrirKeyStore(String alias, FiscalProperties.Certificado configuracao) throws Exception {
        if (configuracao.pkcs11Biblioteca() == null || configuracao.pkcs11Biblioteca().isBlank()) {
            throw new BusinessException(FiscalErrorCode.CERTIFICADO_NAO_CONFIGURADO,
                    "Alias PKCS11 '" + alias + "' sem pkcs11-biblioteca (caminho da biblioteca do driver)");
        }
        Provider base = Security.getProvider("SunPKCS11");
        if (base == null) {
            throw new BusinessException(FiscalErrorCode.CERTIFICADO_A3_NAO_SUPORTADO, "Provider SunPKCS11 indisponível neste JDK");
        }
        char[] digitado = pin.solicitar(alias);
        if (digitado == null || digitado.length == 0) {
            throw new BusinessException(FiscalErrorCode.CERTIFICADO_PIN_INDISPONIVEL);
        }
        try {
            String nome = "cactus-" + alias.replaceAll("[^A-Za-z0-9_-]", "_");
            StringBuilder config = new StringBuilder("--name=").append(nome)
                    .append("\nlibrary=").append(configuracao.pkcs11Biblioteca());
            if (configuracao.pkcs11Slot() != null) {
                config.append("\nslot=").append(configuracao.pkcs11Slot());
            }
            Provider provider = Security.getProvider("SunPKCS11-" + nome);
            if (provider == null) {
                provider = base.configure(config.toString());
                Security.addProvider(provider);
            }
            KeyStore keyStore = KeyStore.getInstance("PKCS11", provider);
            keyStore.load(null, digitado);
            return keyStore;
        } finally {
            Arrays.fill(digitado, '\0');
        }
    }
}
