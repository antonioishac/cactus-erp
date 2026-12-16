package br.com.cactusdigital.erp.mobile.push;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.AlgorithmParameters;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPrivateKeySpec;
import java.security.spec.ECPublicKeySpec;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Cifra a mensagem de Web Push no formato {@code aes128gcm} (RFC 8291) com o JDK, sem biblioteca externa.
 * A mensagem cabe num único registro (os avisos são curtos), então o corpo é: salt(16) + tamanho do registro(4)
 * + tamanho da chave(1) + chave pública efêmera(65) + texto cifrado com o delimitador 0x02 no fim.
 */
public final class WebPushCriptografia {

    private static final int TAMANHO_REGISTRO = 4096;
    private static final SecureRandom ALEATORIO = new SecureRandom();

    private WebPushCriptografia() {}

    /** Chaves derivadas, expostas para o teste conferir contra o exemplo do Apêndice A da RFC 8291. */
    record Chaves(byte[] cek, byte[] nonce) {}

    public static byte[] cifrar(byte[] mensagem, byte[] chavePublicaNavegador, byte[] segredoAutenticacao) {
        try {
            KeyPairGenerator gerador = KeyPairGenerator.getInstance("EC");
            gerador.initialize(new ECGenParameterSpec("secp256r1"));
            byte[] salt = new byte[16];
            ALEATORIO.nextBytes(salt);
            return cifrar(mensagem, chavePublicaNavegador, segredoAutenticacao, gerador.generateKeyPair(), salt);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Falha ao cifrar a mensagem de push", e);
        }
    }

    static byte[] cifrar(byte[] mensagem, byte[] uaPublica, byte[] auth, KeyPair efemero, byte[] salt) throws GeneralSecurityException {
        byte[] asPublica = pontoNaoComprimido((ECPublicKey) efemero.getPublic());
        Chaves chaves = derivar(efemero.getPrivate(), uaPublica, asPublica, auth, salt);

        byte[] preenchida = Arrays.copyOf(mensagem, mensagem.length + 1);
        preenchida[mensagem.length] = 0x02; // último (e único) registro
        Cipher cifra = Cipher.getInstance("AES/GCM/NoPadding");
        cifra.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(chaves.cek(), "AES"), new GCMParameterSpec(128, chaves.nonce()));
        byte[] cifrado = cifra.doFinal(preenchida);

        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        saida.writeBytes(salt);
        saida.writeBytes(ByteBuffer.allocate(4).putInt(TAMANHO_REGISTRO).array());
        saida.write(asPublica.length);
        saida.writeBytes(asPublica);
        saida.writeBytes(cifrado);
        return saida.toByteArray();
    }

    static Chaves derivar(java.security.PrivateKey privadaEmissor, byte[] uaPublica, byte[] asPublica, byte[] auth, byte[] salt)
            throws GeneralSecurityException {
        KeyAgreement acordo = KeyAgreement.getInstance("ECDH");
        acordo.init(privadaEmissor);
        acordo.doPhase(chavePublica(uaPublica), true);
        byte[] segredo = acordo.generateSecret();

        byte[] prkChave = hkdfExtract(auth, segredo);
        byte[] infoChave = concatenar("WebPush: info\0".getBytes(StandardCharsets.US_ASCII), uaPublica, asPublica);
        byte[] ikm = hkdfExpand(prkChave, infoChave, 32);

        byte[] prk = hkdfExtract(salt, ikm);
        byte[] cek = hkdfExpand(prk, "Content-Encoding: aes128gcm\0".getBytes(StandardCharsets.US_ASCII), 16);
        byte[] nonce = hkdfExpand(prk, "Content-Encoding: nonce\0".getBytes(StandardCharsets.US_ASCII), 12);
        return new Chaves(cek, nonce);
    }

    // ---- chaves EC P-256 ----

    private static ECParameterSpec parametros() throws GeneralSecurityException {
        AlgorithmParameters p = AlgorithmParameters.getInstance("EC");
        p.init(new ECGenParameterSpec("secp256r1"));
        return p.getParameterSpec(ECParameterSpec.class);
    }

    public static ECPublicKey chavePublica(byte[] naoComprimida) throws GeneralSecurityException {
        if (naoComprimida.length != 65 || naoComprimida[0] != 0x04) {
            throw new GeneralSecurityException("Chave pública P-256 inválida (esperado 65 bytes não comprimidos)");
        }
        BigInteger x = new BigInteger(1, Arrays.copyOfRange(naoComprimida, 1, 33));
        BigInteger y = new BigInteger(1, Arrays.copyOfRange(naoComprimida, 33, 65));
        return (ECPublicKey) KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(new ECPoint(x, y), parametros()));
    }

    public static ECPrivateKey chavePrivada(byte[] d) throws GeneralSecurityException {
        return (ECPrivateKey) KeyFactory.getInstance("EC").generatePrivate(new ECPrivateKeySpec(new BigInteger(1, d), parametros()));
    }

    public static byte[] pontoNaoComprimido(ECPublicKey chave) {
        byte[] saida = new byte[65];
        saida[0] = 0x04;
        System.arraycopy(inteiro32(chave.getW().getAffineX()), 0, saida, 1, 32);
        System.arraycopy(inteiro32(chave.getW().getAffineY()), 0, saida, 33, 32);
        return saida;
    }

    private static byte[] inteiro32(BigInteger valor) {
        byte[] bruto = valor.toByteArray();
        byte[] saida = new byte[32];
        int copiar = Math.min(bruto.length, 32);
        System.arraycopy(bruto, bruto.length - copiar, saida, 32 - copiar, copiar);
        return saida;
    }

    public static String base64Url(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static byte[] decodificarBase64Url(String texto) {
        return Base64.getUrlDecoder().decode(texto);
    }

    // ---- HKDF (RFC 5869) com HMAC-SHA-256 ----

    private static byte[] hmac(byte[] chave, byte[] dados) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(chave.length == 0 ? new byte[32] : chave, "HmacSHA256"));
        return mac.doFinal(dados);
    }

    private static byte[] hkdfExtract(byte[] salt, byte[] ikm) throws GeneralSecurityException {
        return hmac(salt, ikm);
    }

    private static byte[] hkdfExpand(byte[] prk, byte[] info, int tamanho) throws GeneralSecurityException {
        return Arrays.copyOf(hmac(prk, concatenar(info, new byte[] {0x01})), tamanho);
    }

    private static byte[] concatenar(byte[]... partes) {
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        for (byte[] parte : partes) {
            saida.writeBytes(parte);
        }
        return saida.toByteArray();
    }
}
