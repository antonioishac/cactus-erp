package br.com.cactusdigital.erp.common.report;

import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.client.RestClient;

/**
 * {@link NomeLookup} sobre {@code GET <caminho>?ids=1,2,3} que devolve {@code {"1":"Nome"}} — contrato dos
 * endpoints {@code /nomes} do {@code cadastro-base-service}. Uma única chamada HTTP por lote.
 */
public class NomeLookupRestClient implements NomeLookup {

    private static final ParameterizedTypeReference<Map<Long, String>> TIPO = new ParameterizedTypeReference<>() {
    };

    private final RestClient restClient;
    private final String caminho;

    public NomeLookupRestClient(RestClient restClient, String caminho) {
        this.restClient = restClient;
        this.caminho = caminho;
    }

    @Override
    public Map<Long, String> resolver(Collection<Long> ids) {
        String lista = ids.stream().map(String::valueOf).collect(Collectors.joining(","));
        return restClient.get().uri(caminho + "?ids={ids}", lista).retrieve().body(TIPO);
    }
}
