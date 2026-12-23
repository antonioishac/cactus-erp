package br.com.cactusdigital.erp.fiscal.sefaz;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import java.io.InputStream;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.util.Collections;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

/** A1: arquivo PKCS12 + senha vindos do ambiente/secret manager (comportamento original do fiscal-service). */
@Component
class ProvedorCertificadoA1Arquivo implements ProvedorCertificado {

    private final ResourceLoader resourceLoader;

    ProvedorCertificadoA1Arquivo(ResourceLoader resourceLoader) {
        this.resourceLoader = resourceLoader;
    }

    @Override
    public TipoCertificado tipo() {
        return TipoCertificado.A1_ARQUIVO;
    }

    @Override
    public CertificadoDigitalProvider.CertificadoA1 obter(String alias, FiscalProperties.Certificado entrada) {
        if (entrada.arquivo() == null || entrada.arquivo().isBlank()) {
            throw new BusinessException(FiscalErrorCode.CERTIFICADO_NAO_CONFIGURADO,
                    "Certificado '" + alias + "' não encontrado em cactus.fiscal.certificados (arquivo e senha vêm do ambiente)");
        }
        String senha = entrada.senha() == null ? "" : entrada.senha();
        try (InputStream in = resourceLoader.getResource(entrada.arquivo()).getInputStream()) {
            KeyStore keyStore = KeyStore.getInstance("PKCS12");
            keyStore.load(in, senha.toCharArray());
            String aliasChave = Collections.list(keyStore.aliases()).stream()
                    .filter(a -> isChavePrivada(keyStore, a))
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("o arquivo não contém chave privada"));
            return new CertificadoDigitalProvider.CertificadoA1(keyStore, senha, aliasChave, (X509Certificate) keyStore.getCertificate(aliasChave));
        } catch (Exception ex) {
            throw new BusinessException(FiscalErrorCode.CERTIFICADO_INVALIDO,
                    "Não foi possível abrir o certificado '" + alias + "': " + ex.getMessage());
        }
    }

    private static boolean isChavePrivada(KeyStore keyStore, String alias) {
        try {
            return keyStore.isKeyEntry(alias);
        } catch (Exception ex) {
            return false;
        }
    }
}
