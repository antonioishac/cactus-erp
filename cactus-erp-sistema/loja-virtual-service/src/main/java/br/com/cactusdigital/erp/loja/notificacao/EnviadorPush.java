package br.com.cactusdigital.erp.loja.notificacao;

import java.util.Map;

/** Provedor de push. Só o {@link SimuladorPush} existe; o FCM (PUSH-5) implementa esta interface. */
public interface EnviadorPush {

    void enviar(String token, String titulo, String texto, String imagemUrl, Map<String, String> dados);

    /** O provedor não reconhece mais o token: o aparelho é desativado. */
    class TokenInvalido extends RuntimeException {
        public TokenInvalido() {
            super("Token de push inválido");
        }
    }
}
