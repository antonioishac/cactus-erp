package br.com.cactusdigital.erp.agentes.byok;

import br.com.cactusdigital.erp.agentes.config.ByokProperties;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * Cifra a chave de IA da empresa com AES-256-GCM. A chave mestra vem da configuração (nunca do banco). A empresa entra
 * como dado autenticado adicional: um registro copiado para outra empresa não abre. Ligado o BYOK sem chave mestra,
 * o serviço NÃO sobe em prod; fora de prod usa uma chave efêmera (aviso no log).
 */
@Component
public class CifradorChave {

    private static final Logger log = LoggerFactory.getLogger(CifradorChave.class);
    private static final String PREFIXO = "v1:";
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecretKeySpec chave;
    private final SecureRandom aleatorio = new SecureRandom();

    @Autowired
    public CifradorChave(ByokProperties propriedades, Environment ambiente) {
        this(propriedades, ambiente.acceptsProfiles(Profiles.of("prod")));
    }

    public CifradorChave(ByokProperties propriedades, boolean producao) {
        if (!propriedades.habilitado()) {
            this.chave = null;
            return;
        }
        String mestra = propriedades.chaveMestra();
        if (mestra == null || mestra.isBlank()) {
            if (producao) {
                throw new IllegalStateException("cactus.agentes.byok.habilitado=true exige cactus.agentes.byok.chave-mestra "
                        + "(Base64 de 32 bytes) em prod");
            }
            byte[] efemera = new byte[32];
            aleatorio.nextBytes(efemera);
            this.chave = new SecretKeySpec(efemera, "AES");
            log.warn("BYOK ligado sem cactus.agentes.byok.chave-mestra: usando chave efêmera (só para desenvolvimento; "
                    + "as credenciais gravadas não abrem após reiniciar).");
            return;
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(mestra.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("cactus.agentes.byok.chave-mestra deve ser Base64 de 32 bytes");
        }
        if (bytes.length != 32) {
            throw new IllegalStateException("cactus.agentes.byok.chave-mestra deve ter exatamente 32 bytes (AES-256)");
        }
        this.chave = new SecretKeySpec(bytes, "AES");
    }

    public boolean disponivel() {
        return chave != null;
    }

    public String cifrar(Long empresaId, String texto) {
        exigirDisponivel();
        try {
            byte[] iv = new byte[IV_BYTES];
            aleatorio.nextBytes(iv);
            Cipher cifra = Cipher.getInstance("AES/GCM/NoPadding");
            cifra.init(Cipher.ENCRYPT_MODE, chave, new GCMParameterSpec(TAG_BITS, iv));
            cifra.updateAAD(aad(empresaId));
            byte[] cifrado = cifra.doFinal(texto.getBytes(StandardCharsets.UTF_8));
            return PREFIXO + Base64.getEncoder().encodeToString(ByteBuffer.allocate(iv.length + cifrado.length).put(iv).put(cifrado).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Falha ao cifrar a chave");
        }
    }

    public String decifrar(Long empresaId, String cifrado) {
        exigirDisponivel();
        try {
            if (cifrado == null || !cifrado.startsWith(PREFIXO)) {
                throw new IllegalStateException("Formato de chave cifrada desconhecido");
            }
            byte[] tudo = Base64.getDecoder().decode(cifrado.substring(PREFIXO.length()));
            Cipher cifra = Cipher.getInstance("AES/GCM/NoPadding");
            cifra.init(Cipher.DECRYPT_MODE, chave, new GCMParameterSpec(TAG_BITS, tudo, 0, IV_BYTES));
            cifra.updateAAD(aad(empresaId));
            return new String(cifra.doFinal(tudo, IV_BYTES, tudo.length - IV_BYTES), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("Não foi possível abrir a chave cifrada (chave mestra trocada ou registro adulterado)");
        }
    }

    private void exigirDisponivel() {
        if (chave == null) {
            throw new IllegalStateException("BYOK desabilitado");
        }
    }

    private static byte[] aad(Long empresaId) {
        return ("agente_credencial:" + empresaId).getBytes(StandardCharsets.UTF_8);
    }
}
