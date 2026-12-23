package br.com.cactusdigital.erp.fiscal.sefaz;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;

/** Origem do certificado de um alias ({@code cactus.fiscal.certificados.<alias>.tipo}). */
public enum TipoCertificado {
    /** A1: arquivo PKCS12 + senha (padrão). */
    A1_ARQUIVO(false),
    /** A3 pelo repositório do Windows (KeyStore {@code Windows-MY}, SunMSCAPI); o PIN é pedido pelo driver do Windows. */
    WINDOWS_MY(true),
    /** A3 por biblioteca PKCS#11 do fabricante; PIN só interativo, no processo local. */
    PKCS11(true);

    private final boolean a3;

    TipoCertificado(boolean a3) {
        this.a3 = a3;
    }

    public boolean isA3() {
        return a3;
    }

    public static TipoCertificado de(String valor) {
        if (valor == null || valor.isBlank()) {
            return A1_ARQUIVO;
        }
        try {
            return valueOf(valor.trim().toUpperCase().replace('-', '_'));
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(FiscalErrorCode.CERTIFICADO_INVALIDO,
                    "Tipo de certificado desconhecido: use A1_ARQUIVO, WINDOWS_MY ou PKCS11");
        }
    }
}
