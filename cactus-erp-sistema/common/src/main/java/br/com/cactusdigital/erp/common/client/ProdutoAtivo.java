package br.com.cactusdigital.erp.common.client;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ErroComumCode;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * Trava dos lançamentos novos: recusa produto inativo ou excluído no cadastro-base. Devolução e estorno de documento
 * antigo não passam por aqui. Sem resposta do cadastro nada é bloqueado (mesma regra da disponibilidade por filial).
 */
public final class ProdutoAtivo {

    private static final Logger log = LoggerFactory.getLogger(ProdutoAtivo.class);

    private record Produto(String situacao) {
    }

    private ProdutoAtivo() {
    }

    public static void exigir(RestClient cadastro, Collection<Long> produtoIds) {
        List<Long> recusados = recusados(cadastro, produtoIds);
        if (!recusados.isEmpty()) {
            throw new BusinessException(ErroComumCode.PRODUTO_INATIVO, "Produto inativo ou excluído: "
                    + recusados.stream().map(String::valueOf).collect(Collectors.joining(", ")));
        }
    }

    /** Dentre os ids, os que não existem mais (404) ou estão inativos. */
    public static List<Long> recusados(RestClient cadastro, Collection<Long> produtoIds) {
        return produtoIds.stream().filter(Objects::nonNull).distinct().filter(id -> recusado(cadastro, id)).toList();
    }

    private static boolean recusado(RestClient cadastro, Long id) {
        try {
            Produto produto = cadastro.get().uri("/api/v1/produtos/{id}", id).retrieve().body(Produto.class);
            return produto != null && "INATIVO".equals(produto.situacao());
        } catch (HttpClientErrorException.NotFound e) {
            return true;
        } catch (RuntimeException e) {
            log.warn("Situação do produto {} não verificada: {}", id, e.getMessage());
            return false;
        }
    }
}
