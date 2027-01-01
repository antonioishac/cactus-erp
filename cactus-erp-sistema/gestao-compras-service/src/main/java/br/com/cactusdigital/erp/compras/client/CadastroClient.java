package br.com.cactusdigital.erp.compras.client;

import br.com.cactusdigital.erp.compras.exception.ComprasErrorCode;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Leituras no cadastro-base para casar o XML com o cadastro, e a gravação do último preço de compra. */
@Slf4j
@Service
@RequiredArgsConstructor
public class CadastroClient {

    private final RestClient cadastroBaseRestClient;

    public record Fornecedor(Long id, String nome, String documento) {
    }

    /** Fornecedor ou colaborador, só o que os documentos de compra conferem. */
    public record Cadastrado(Long id, String nome, String situacao, String email) {
    }

    public record CodigoBarras(String codigo, BigDecimal fator) {
    }

    public record Produto(Long id, String nome, String gtin, List<CodigoBarras> codigosBarras, Boolean controlaLote,
            Boolean controlaValidade) {

        public Produto(Long id, String nome, String gtin, List<CodigoBarras> codigosBarras) {
            this(id, nome, gtin, codigosBarras, false, false);
        }

        public Produto(Long id, String nome, String gtin) {
            this(id, nome, gtin, List.of(), false, false);
        }

        /** Unidades de estoque que o código representa: 1 no GTIN principal, o fator na embalagem; vazio se não é deste produto. */
        public Optional<BigDecimal> fatorDoCodigo(String codigo) {
            if (codigo.equals(gtin)) {
                return Optional.of(BigDecimal.ONE);
            }
            return codigosBarras == null ? Optional.empty()
                    : codigosBarras.stream().filter(c -> codigo.equals(c.codigo())).map(CodigoBarras::fator).findFirst();
        }
    }

    public record Empresa(Long id, String cnpj) {
    }

    public record PrecoCompra(BigDecimal valorCompra, BigDecimal valorCusto) {
    }

    private record Pagina<T>(List<T> conteudo) {
    }

    public Optional<Fornecedor> buscarFornecedorPorDocumento(String documento) {
        return consultar(() -> cadastroBaseRestClient.get()
                .uri("/api/v1/fornecedores?documento={documento}&size=1", documento)
                .retrieve()
                .body(new ParameterizedTypeReference<Pagina<Fornecedor>>() { }))
                .conteudo().stream().findFirst();
    }

    public Fornecedor buscarFornecedor(Long id) {
        return consultar(() -> cadastroBaseRestClient.get().uri("/api/v1/fornecedores/{id}", id)
                .retrieve().body(Fornecedor.class));
    }

    /** 422 para fornecedor inexistente ou inativo: documento novo não referencia cadastro que não existe. */
    public Cadastrado exigirFornecedor(Long id) {
        return exigirCadastro("/api/v1/fornecedores/{id}", "Fornecedor", id);
    }

    /** Idem para solicitante e comprador. */
    public Cadastrado exigirColaborador(Long id) {
        try {
            return exigirCadastro("/api/v1/colaboradores/{id}", "Colaborador", id);
        } catch (SemPermissao e) {
            // seguranca-service ainda sem a permissão no token de serviço: não trava requisição e pedido
            log.warn("Sem permissão para conferir o colaborador #{}; reinicie o seguranca-service atualizado", id);
            return null;
        }
    }

    private static final class SemPermissao extends RuntimeException {
    }

    private Cadastrado exigirCadastro(String caminho, String nome, Long id) {
        Cadastrado achado = consultar(() -> {
            try {
                return cadastroBaseRestClient.get().uri(caminho, id).retrieve().body(Cadastrado.class);
            } catch (HttpClientErrorException.Forbidden ex) {
                throw new SemPermissao();
            } catch (HttpClientErrorException.NotFound ex) {
                throw new BusinessException(ComprasErrorCode.CADASTRO_INVALIDO, nome + " #" + id + " não existe no cadastro");
            }
        });
        if (achado != null && "INATIVO".equals(achado.situacao())) {
            throw new BusinessException(ComprasErrorCode.CADASTRO_INVALIDO, nome + " " + achado.nome() + " está inativo");
        }
        return achado;
    }

    /** Vazio quando nenhum ou mais de um produto usa o GTIN (ambíguo: o usuário escolhe). */
    public Optional<Produto> buscarProdutoPorGtin(String gtin) {
        List<Produto> achados = consultar(() -> cadastroBaseRestClient.get()
                .uri("/api/v1/produtos?gtin={gtin}&size=2", gtin)
                .retrieve()
                .body(new ParameterizedTypeReference<Pagina<Produto>>() { }))
                .conteudo().stream().filter(p -> p.fatorDoCodigo(gtin).isPresent()).toList();
        return achados.size() == 1 ? Optional.of(achados.getFirst()) : Optional.empty();
    }

    /** Produto excluído ou inexistente é erro do pedido (422), não falha de integração. */
    public Produto buscarProduto(Long id) {
        return consultar(() -> {
            try {
                return cadastroBaseRestClient.get().uri("/api/v1/produtos/{id}", id).retrieve().body(Produto.class);
            } catch (HttpClientErrorException.NotFound ex) {
                throw new BusinessException(ComprasErrorCode.PRODUTO_INEXISTENTE,
                        "Produto #" + id + " não encontrado no cadastro (pode ter sido excluído)");
            }
        });
    }

    /** Documento novo não aceita produto inativo ou excluído. */
    public void exigirProdutosAtivos(java.util.Collection<Long> produtoIds) {
        br.com.cactusdigital.erp.common.client.ProdutoAtivo.exigir(cadastroBaseRestClient, produtoIds);
    }

    public Empresa buscarEmpresa(Long id) {
        return consultar(() -> cadastroBaseRestClient.get().uri("/api/v1/empresas/{id}", id)
                .retrieve().body(Empresa.class));
    }

    public void atualizarPrecoCompra(Long produtoId, BigDecimal valorCompra, BigDecimal valorCusto) {
        cadastroBaseRestClient.patch().uri("/api/v1/produtos/{id}/preco-compra", produtoId)
                .body(new PrecoCompra(valorCompra, valorCusto)).retrieve().toBodilessEntity();
    }

    private <T> T consultar(Supplier<T> chamada) {
        try {
            return chamada.get();
        } catch (RestClientException ex) {
            throw new BusinessException(ComprasErrorCode.FALHA_INTEGRACAO_CADASTRO,
                    "Falha ao consultar o cadastro-base-service: " + ex.getMessage());
        }
    }
}
