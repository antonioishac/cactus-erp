package br.com.cactusdigital.erp.loja.gateway;

import java.util.HashMap;
import java.util.Map;

/**
 * Requisição de webhook como recebida do provedor: corpo bruto, cabeçalhos e parâmetros de query. Provedores diferentes
 * assinam coisas diferentes (o Mercado Pago assina id+request-id+ts, não o corpo), por isso a porta recebe tudo.
 * Nomes de cabeçalho são normalizados para minúsculas.
 */
public record WebhookRequest(String corpo, Map<String, String> cabecalhos, Map<String, String> parametros) {

    public WebhookRequest {
        Map<String, String> normalizados = new HashMap<>();
        if (cabecalhos != null) {
            cabecalhos.forEach((k, v) -> normalizados.put(k.toLowerCase(), v));
        }
        cabecalhos = Map.copyOf(normalizados);
        parametros = parametros == null ? Map.of() : Map.copyOf(parametros);
    }

    public String cabecalho(String nome) {
        return cabecalhos.get(nome.toLowerCase());
    }

    public String parametro(String nome) {
        return parametros.get(nome);
    }
}
