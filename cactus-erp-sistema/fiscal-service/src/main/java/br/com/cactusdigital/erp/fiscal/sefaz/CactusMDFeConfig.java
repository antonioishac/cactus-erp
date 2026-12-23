package br.com.cactusdigital.erp.fiscal.sefaz;

import com.fincatto.documentofiscal.DFAmbiente;
import com.fincatto.documentofiscal.DFConfig;
import com.fincatto.documentofiscal.DFUnidadeFederativa;
import com.fincatto.documentofiscal.mdfe3.MDFeConfig;
import java.security.KeyStore;
import java.util.TimeZone;

/** {@link MDFeConfig} de uma emissão — o gêmeo de {@link CactusNFeConfig} para o MDF-e (mesmo certificado e cadeia TLS). */
final class CactusMDFeConfig extends MDFeConfig {

    private final DFUnidadeFederativa uf;
    private final DFAmbiente ambiente;
    private final CertificadoDigitalProvider.CertificadoA1 certificado;
    private final CadeiaCertificadosProvider.CadeiaCertificados cadeia;

    CactusMDFeConfig(DFUnidadeFederativa uf, DFAmbiente ambiente, CertificadoDigitalProvider.CertificadoA1 certificado,
                     CadeiaCertificadosProvider.CadeiaCertificados cadeia) {
        this.uf = uf;
        this.ambiente = ambiente;
        this.certificado = certificado;
        this.cadeia = cadeia;
    }

    @Override
    public DFUnidadeFederativa getCUF() {
        return uf;
    }

    @Override
    public DFAmbiente getAmbiente() {
        return ambiente;
    }

    @Override
    public KeyStore getCertificadoKeyStore() {
        return certificado.keyStore();
    }

    @Override
    public String getCertificadoAlias() {
        return certificado.aliasChave();
    }

    @Override
    public String getCertificadoSenha() {
        return certificado.senha();
    }

    @Override
    public KeyStore getCadeiaCertificadosKeyStore() {
        return cadeia.keyStore();
    }

    @Override
    public String getCadeiaCertificadosSenha() {
        return cadeia.senha();
    }

    @Override
    public TimeZone getTimeZone() {
        return DFConfig.getTimezoneSP();
    }
}
