package br.com.cactusdigital.erp.common.outbox;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Transporte HTTP até o contabilidade-service, pelo cliente de serviço ({@code contabilidadeRestClient}). */
@Component
@ConditionalOnProperty("cactus.outbox-contabil.ativo")
public class EnvioContabil {

    private final RestClient restClient;

    public EnvioContabil(@Qualifier("contabilidadeRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    /** Propaga a falha: quem decide se tenta de novo é o despachante. */
    public void enviar(OperacaoContabil operacao, String corpo) {
        restClient.post().uri(operacao.caminho()).contentType(MediaType.APPLICATION_JSON).body(corpo)
                .retrieve().toBodilessEntity();
    }
}
