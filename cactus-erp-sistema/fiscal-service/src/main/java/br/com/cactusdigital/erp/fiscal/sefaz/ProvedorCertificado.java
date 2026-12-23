package br.com.cactusdigital.erp.fiscal.sefaz;

/**
 * Estratégia de obtenção do certificado de um alias (A1 por arquivo, A3 pelo Windows ou por PKCS#11). A biblioteca
 * {@code wmixvideo/nfe} só enxerga um {@link java.security.KeyStore} + alias — é isso que cada estratégia devolve.
 */
public interface ProvedorCertificado {

    TipoCertificado tipo();

    /**
     * Abre o certificado. No máximo <b>uma</b> tentativa por chamada; falha de PIN/token/validade vira
     * {@link br.com.cactusdigital.erp.common.exception.BusinessException} clara, sem retry e sem dado sensível.
     */
    CertificadoDigitalProvider.CertificadoA1 obter(String alias, FiscalProperties.Certificado configuracao);
}
