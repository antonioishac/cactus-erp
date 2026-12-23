package br.com.cactusdigital.erp.fiscal.sefaz;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * Gera, em tempo de teste, um KeyStore PKCS12 descartável (certificado autoassinado FALSO). O arquivo vive numa pasta
 * temporária apagada ao fim e o KeyStore fica só em memória: nenhum .p12/.pfx é commitado e nenhum certificado real é
 * tocado.
 */
final class CertificadoDeTeste {

    static final String SENHA = "senha-de-teste";

    private CertificadoDeTeste() {
    }

    /** @param inicio ajuste do keytool para {@code -startdate} (ex.: {@code -3d} gera certificado já vencido), ou null. */
    static KeyStore gerar(String alias, String cn, String inicio, int validadeDias) throws Exception {
        Path pasta = Files.createTempDirectory("cert-teste");
        Path arquivo = pasta.resolve("t.p12");
        try {
            var cmd = new java.util.ArrayList<>(java.util.List.of(
                    Path.of(System.getProperty("java.home"), "bin", "keytool").toString(),
                    "-genkeypair", "-alias", alias, "-keyalg", "RSA", "-keysize", "2048",
                    "-dname", "CN=" + cn, "-validity", String.valueOf(validadeDias), "-storetype", "PKCS12",
                    "-keystore", arquivo.toString(), "-storepass", SENHA, "-keypass", SENHA));
            if (inicio != null) {
                cmd.addAll(java.util.List.of("-startdate", inicio));
            }
            Process processo = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            assertThat(processo.waitFor()).as(new String(processo.getInputStream().readAllBytes())).isZero();
            KeyStore keyStore = KeyStore.getInstance("PKCS12");
            try (InputStream in = Files.newInputStream(arquivo)) {
                keyStore.load(in, SENHA.toCharArray());
            }
            return keyStore;
        } finally {
            Files.deleteIfExists(arquivo);
            Files.deleteIfExists(pasta);
        }
    }

    static KeyStore gerar(String alias, String cn) throws Exception {
        return gerar(alias, cn, null, 2);
    }

    /** Grava o KeyStore num arquivo temporário (para exercitar o caminho A1 por arquivo). Quem chama apaga. */
    static Path salvar(KeyStore keyStore, Path pasta) throws Exception {
        Path arquivo = pasta.resolve("a1.p12");
        try (var out = Files.newOutputStream(arquivo)) {
            keyStore.store(out, SENHA.toCharArray());
        }
        return arquivo;
    }

    static String thumbprint(KeyStore keyStore, String alias) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(keyStore.getCertificate(alias).getEncoded()));
    }
}
