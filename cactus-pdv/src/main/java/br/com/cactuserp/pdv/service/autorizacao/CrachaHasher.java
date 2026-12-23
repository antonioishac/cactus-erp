package br.com.cactuserp.pdv.service.autorizacao;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

/**
 * Hash determinístico (HMAC-SHA256 com segredo da instalação) do código do crachá. Determinístico porque o crachá é
 * a chave de busca do operador; o segredo ({@code cactus.pdv.autorizacao.cracha-segredo}) impede reverter o código
 * por tabela pré-calculada caso a coluna vaze. O código em claro nunca é gravado nem logado.
 */
@Component
public class CrachaHasher {

    private final byte[] segredo;

    public CrachaHasher(@Value("${cactus.pdv.autorizacao.cracha-segredo:cactus-pdv-cracha-v1}") String segredo) {
        this.segredo = segredo.getBytes(StandardCharsets.UTF_8);
    }

    /** Normaliza (strip; leitores costumam acrescentar CR/LF/espaços) e devolve o hash em hex (64 caracteres). */
    public String hash(String codigo) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(segredo, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(normalizar(codigo).getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 indisponível", e);
        }
    }

    public static String normalizar(String codigo) {
        return codigo == null ? "" : codigo.strip();
    }
}
