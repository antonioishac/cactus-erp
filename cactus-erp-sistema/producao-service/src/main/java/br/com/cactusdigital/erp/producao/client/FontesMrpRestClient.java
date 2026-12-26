package br.com.cactusdigital.erp.producao.client;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.producao.exception.ProducaoErrorCode;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Chama com o token de quem pediu o MRP: cada fonte continua valendo as permissões da própria pessoa. */
@Component
public class FontesMrpRestClient implements FontesMrp {

    private static final int PAGINAS = 25;
    private static final int LOTE = 200;

    record Pagina(List<Map<String, Object>> conteudo, int totalPaginas) {
    }

    private final RestClient estoque;
    private final RestClient vendas;
    private final RestClient compras;

    public FontesMrpRestClient(
            @Value("${cactus.clients.controle-estoque-service.base-url}") String estoqueUrl,
            @Value("${cactus.clients.vendas-service.base-url:http://localhost:8088}") String vendasUrl,
            @Value("${cactus.clients.gestao-compras-service.base-url:http://localhost:8084}") String comprasUrl) {
        this.estoque = comToken(estoqueUrl);
        this.vendas = comToken(vendasUrl);
        this.compras = comToken(comprasUrl);
    }

    private static RestClient comToken(String url) {
        return RestClient.builder().baseUrl(url).requestInterceptor((request, body, execution) -> {
            if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken jwt) {
                request.getHeaders().set(HttpHeaders.AUTHORIZATION, "Bearer " + jwt.getToken().getTokenValue());
            }
            return execution.execute(request, body);
        }).build();
    }

    @Override
    public Demanda pedidosVenda(Long empresaId, List<String> avisos) {
        Map<Long, BigDecimal> demanda = new HashMap<>();
        Set<Long> rascunhos = new HashSet<>();
        try {
            paginas(vendas, "/api/v1/vendas", "Vendas", avisos, venda -> {
                if (empresaId.equals(numero(venda.get("empresaId"))) && "RASCUNHO".equals(venda.get("situacao"))) {
                    rascunhos.add(numero(venda.get("id")));
                    for (Object item : (List<?>) venda.get("itens")) {
                        somar(demanda, (Map<?, ?>) item, "quantidade");
                    }
                }
            });
        } catch (RestClientException e) {
            avisos.add("Pedidos de venda não lidos (serviço de vendas indisponível ou sem permissão): a demanda deles ficou fora.");
        }
        return new Demanda(demanda, rascunhos);
    }

    @Override
    public Map<Long, BigDecimal> minimos(Long empresaId, List<String> avisos) {
        Map<Long, BigDecimal> minimos = new HashMap<>();
        try {
            paginas(estoque, "/api/v1/pontos-reposicao?empresaId=" + empresaId, "Pontos de reposição", avisos, ponto -> {
                BigDecimal alvo = decimal(ponto.get("estoqueMinimo")).max(decimal(ponto.get("pontoPedido")));
                if (alvo.signum() > 0) {
                    minimos.merge(numero(ponto.get("produtoId")), alvo, BigDecimal::add);
                }
            });
        } catch (RestClientException e) {
            avisos.add("Estoque mínimo e ponto de pedido não lidos: ficaram fora da conta.");
        }
        return minimos;
    }

    @Override
    public Map<Long, BigDecimal> disponiveis(Long empresaId, Collection<Long> produtoIds, Set<Long> vendasAbertas,
            Set<Long> ordens, List<String> avisos) {
        Map<Long, BigDecimal> saldos = new HashMap<>();
        List<Long> ids = new ArrayList<>(produtoIds);
        try {
            for (int i = 0; i < ids.size(); i += LOTE) {
                String lote = ids.subList(i, Math.min(i + LOTE, ids.size())).stream()
                        .map(String::valueOf).collect(Collectors.joining(","));
                lista(estoque, "/api/v1/saldos/agregado?empresaId=" + empresaId + "&produtoIds=" + lote)
                        .forEach(s -> somar(saldos, s, "quantidadeDisponivel"));
            }
        } catch (RestClientException e) {
            // sem saldo a sugestão seria inventada
            throw new BusinessException(ProducaoErrorCode.INTEGRACAO_INDISPONIVEL);
        }
        try {
            devolverReservas(saldos, "VENDA", vendasAbertas, avisos);
            devolverReservas(saldos, "ORDEM_PRODUCAO", ordens, avisos);
        } catch (RestClientException e) {
            avisos.add("Reservas não lidas: o que já está reservado para vendas e ordens pode aparecer contado duas vezes.");
        }
        return saldos;
    }

    private void devolverReservas(Map<Long, BigDecimal> saldos, String origem, Set<Long> ids, List<String> avisos) {
        if (ids.isEmpty()) {
            return;
        }
        paginas(estoque, "/api/v1/reservas?origemTipo=" + origem, "Reservas", avisos, reserva -> {
            if (ids.contains(numero(reserva.get("origemId")))) {
                saldos.computeIfPresent(numero(reserva.get("produtoId")),
                        (produto, saldo) -> saldo.add(decimal(reserva.get("quantidadePendente"))));
            }
        });
    }

    @Override
    public Map<Long, BigDecimal> comprasPendentes(Long empresaId, List<String> avisos) {
        Map<Long, BigDecimal> pendentes = new HashMap<>();
        try {
            lista(compras, "/api/v1/pedidos/pendentes?empresaId=" + empresaId)
                    .forEach(p -> somar(pendentes, p, "quantidade"));
            boolean[] semEmpresa = {false};
            paginas(compras, "/api/v1/requisicoes?empresaId=" + empresaId, "Requisições", avisos, requisicao -> {
                if ("ABERTA".equals(requisicao.get("situacao"))) {
                    semEmpresa[0] |= requisicao.get("empresaId") == null;
                    for (Object item : (List<?>) requisicao.get("itens")) {
                        somar(pendentes, (Map<?, ?>) item, "quantidade");
                    }
                }
            });
            if (semEmpresa[0]) {
                avisos.add("Há requisições de compra abertas sem empresa; também foram descontadas, confira.");
            }
        } catch (RestClientException e) {
            avisos.add("Compras pendentes não lidas (serviço de compras indisponível ou sem permissão): confira antes de requisitar.");
        }
        return pendentes;
    }

    private static List<Map<String, Object>> lista(RestClient client, String uri) {
        return client.get().uri(uri).retrieve().body(new ParameterizedTypeReference<>() {
        });
    }

    private static void paginas(RestClient client, String uri, String nome, List<String> avisos,
            Consumer<Map<String, Object>> consumidor) {
        String base = uri + (uri.contains("?") ? "&" : "?") + "size=" + LOTE + "&sort=id,desc&page=";
        for (int pagina = 0; pagina < PAGINAS; pagina++) {
            Pagina resposta = client.get().uri(base + pagina).retrieve().body(Pagina.class);
            resposta.conteudo().forEach(consumidor);
            if (pagina + 1 >= resposta.totalPaginas()) {
                return;
            }
        }
        avisos.add(nome + ": só os " + PAGINAS * LOTE + " registros mais recentes foram considerados.");
    }

    private static void somar(Map<Long, BigDecimal> mapa, Map<?, ?> item, String campo) {
        mapa.merge(numero(item.get("produtoId")), decimal(item.get(campo)), BigDecimal::add);
    }

    private static Long numero(Object valor) {
        return valor == null ? null : ((Number) valor).longValue();
    }

    private static BigDecimal decimal(Object valor) {
        return valor == null ? BigDecimal.ZERO : new BigDecimal(valor.toString());
    }
}
