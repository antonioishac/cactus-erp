package br.com.cactusdigital.erp.cadastro.config;

import br.com.cactusdigital.erp.cadastro.dto.ProdutoResponse;
import br.com.cactusdigital.erp.common.report.PermissaoCusto;
import br.com.cactusdigital.erp.common.rest.PageResponse;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/** Sem CUSTO_CONSULTAR, custo e preço de compra do produto saem nulos na API. */
@RestControllerAdvice(basePackages = "br.com.cactusdigital.erp.cadastro.controller")
public class OcultacaoCustoAdvice implements ResponseBodyAdvice<Object> {

    @Override
    public boolean supports(MethodParameter retorno, Class<? extends HttpMessageConverter<?>> conversor) {
        return true;
    }

    @Override
    public Object beforeBodyWrite(Object corpo, MethodParameter retorno, MediaType tipo,
            Class<? extends HttpMessageConverter<?>> conversor, ServerHttpRequest requisicao, ServerHttpResponse resposta) {
        if (PermissaoCusto.podeVer(SecurityContextHolder.getContext().getAuthentication())) {
            return corpo;
        }
        return switch (corpo) {
            case null -> null;
            case ProdutoResponse p -> p.semCusto();
            case PageResponse<?> p -> new PageResponse<>(p.conteudo().stream()
                    .map(i -> i instanceof ProdutoResponse r ? r.semCusto() : i).toList(), p.paginaAtual(),
                    p.tamanhoPagina(), p.totalRegistros(), p.totalPaginas(), p.primeiraPagina(), p.ultimaPagina());
            default -> corpo;
        };
    }
}
