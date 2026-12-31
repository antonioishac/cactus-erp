package br.com.cactusdigital.erp.producao.client;

import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/** Best-effort: nenhuma falha contábil derruba o apontamento; o motivo volta como aviso. */
@Slf4j
@Component("contabilidadeDaProducao")
public class ContabilidadeRestClient implements Contabilidade {

    private final RestClient restClient;

    public ContabilidadeRestClient(@Qualifier("contabilidadeApiRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public String contabilizar(Evento evento) {
        try {
            restClient.post().uri("/api/v1/contabilizacao/eventos").body(evento).retrieve().toBodilessEntity();
            return null;
        } catch (RestClientResponseException e) {
            if (e.getResponseBodyAsString().contains("REGRA_CONTABILIZACAO_NAO_ENCONTRADA")) {
                return "Não contabilizado: sem regra ativa para " + evento.evento() + " nesta empresa";
            }
            return falha("Não contabilizado", e);
        } catch (Exception e) {
            return falha("Não contabilizado", e);
        }
    }

    @Override
    public String estornar(Long empresaId, String evento, Long origemId) {
        try {
            restClient.post().uri("/api/v1/contabilizacao/eventos/estorno")
                    .body(Map.of("empresaId", empresaId, "evento", evento, "origemId", origemId,
                            "motivo", "Estorno de apontamento de produção"))
                    .retrieve().toBodilessEntity();
            return null;
        } catch (RestClientResponseException e) {
            return e.getResponseBodyAsString().contains("LANCAMENTO_ORIGEM_NAO_CONTABILIZADA")
                    ? null : falha("Estorno contábil não realizado", e);
        } catch (Exception e) {
            return falha("Estorno contábil não realizado", e);
        }
    }

    private static String falha(String prefixo, Exception e) {
        log.warn("{}: {}", prefixo, e.toString());
        if (e instanceof RestClientResponseException r && recusaDefinitiva(r)) {
            return prefixo + ": contabilidade recusou; confira as pendências de contabilização";
        }
        return prefixo + ": contabilidade indisponível, " + REENVIO;
    }

    /** Regra de negócio: repetir sozinho não muda o resultado. */
    private static boolean recusaDefinitiva(RestClientResponseException e) {
        int status = e.getStatusCode().value();
        return status == 400 || status == 422
                || (status == 409 && e.getResponseBodyAsString().contains("ESTORNAD"));
    }
}
