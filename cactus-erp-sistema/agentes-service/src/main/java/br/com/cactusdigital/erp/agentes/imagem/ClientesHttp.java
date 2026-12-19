package br.com.cactusdigital.erp.agentes.imagem;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.http.client.JdkClientHttpRequestFactory;

/** Toda chamada a base externa tem prazo: sem isso uma fonte lenta trava a rodada inteira do agente (visto ao vivo). */
final class ClientesHttp {

    private ClientesHttp() {
    }

    static JdkClientHttpRequestFactory comTimeouts() {
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        fabrica.setReadTimeout(Duration.ofSeconds(12));
        return fabrica;
    }
}
