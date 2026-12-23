package br.com.cactusdigital.erp.fiscal.sefaz;

/**
 * Entrada interativa do PIN do token PKCS#11. Só existe no processo local com console; nunca lê configuração,
 * variável de ambiente ou argumento.
 */
@FunctionalInterface
interface PinInterativo {

    /** @return o PIN (o chamador zera o array após o uso) ou {@code null} se não há como perguntar. */
    char[] solicitar(String alias);

    static PinInterativo console() {
        return alias -> {
            java.io.Console console = System.console();
            return console == null ? null : console.readPassword("PIN do token do certificado '%s': ", alias);
        };
    }
}
