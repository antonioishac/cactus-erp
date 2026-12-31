package br.com.cactusdigital.erp.producao.client;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import br.com.cactusdigital.erp.producao.exception.ProducaoErrorCode;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class EstoqueMovimentosRestClient implements EstoqueMovimentos {

    private record Deposito(Long empresaId) {
    }

    private record Saldo(BigDecimal quantidadeDisponivel) {
    }

    private record Lote(Long id, String codigo, LocalDate dataValidade) {
    }

    private record Lotes(List<Lote> conteudo, int totalPaginas) {
    }

    private record Baixa(Long loteId, BigDecimal quantidade, String origemTipo, Long origemId) {
    }

    private record Baixas(List<Baixa> conteudo) {
    }

    private final RestClient restClient;

    public EstoqueMovimentosRestClient(@Qualifier("estoqueRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public Movimento lancar(Lancamento lancamento) {
        try {
            return restClient.post().uri("/api/v1/movimentos").body(lancamento).retrieve().body(Movimento.class);
        } catch (HttpClientErrorException e) {
            int status = e.getStatusCode().value();
            if (status != 400 && status != 404 && status != 422) {
                throw new BusinessException(ProducaoErrorCode.INTEGRACAO_INDISPONIVEL);
            }
            ProblemDetail problema = e.getResponseBodyAs(ProblemDetail.class);
            String motivo = problema != null && problema.getDetail() != null ? problema.getDetail() : e.getStatusText();
            throw new BusinessException(ProducaoErrorCode.ESTOQUE_RECUSOU,
                    "Produto " + lancamento.produtoId() + ": " + motivo);
        } catch (RestClientException e) {
            throw new BusinessException(ProducaoErrorCode.INTEGRACAO_INDISPONIVEL);
        }
    }

    @Override
    public Long lote(Long produtoId, String codigo, LocalDate fabricacao, LocalDate validade) {
        try {
            Lote existente = procurarLote(produtoId, codigo);
            if (existente != null) {
                return existente.id();
            }
            Map<String, Object> corpo = new HashMap<>();
            corpo.put("produtoId", produtoId);
            corpo.put("codigo", codigo);
            corpo.put("dataFabricacao", fabricacao);
            corpo.put("dataValidade", validade);
            corpo.put("situacao", "ATIVO");
            return restClient.post().uri("/api/v1/lotes").body(corpo).retrieve().body(Lote.class).id();
        } catch (HttpClientErrorException e) {
            int status = e.getStatusCode().value();
            if (status != 400 && status != 422) {
                throw new BusinessException(ProducaoErrorCode.INTEGRACAO_INDISPONIVEL);
            }
            throw new BusinessException(ProducaoErrorCode.ESTOQUE_RECUSOU, "Lote " + codigo + " recusado pelo estoque");
        } catch (RestClientException e) {
            throw new BusinessException(ProducaoErrorCode.INTEGRACAO_INDISPONIVEL);
        }
    }

    private Lote procurarLote(Long produtoId, String codigo) {
        int paginas = 1;
        for (int pagina = 0; pagina < paginas; pagina++) {
            Lotes lotes = restClient.get().uri("/api/v1/lotes?produtoId={p}&page={n}&size=200", produtoId, pagina)
                    .retrieve().body(Lotes.class);
            paginas = lotes.totalPaginas();
            var achado = lotes.conteudo().stream().filter(l -> l.codigo().equalsIgnoreCase(codigo)).findFirst();
            if (achado.isPresent()) {
                return achado.get();
            }
        }
        return null;
    }

    @Override
    public List<LoteBaixado> lotesDaBaixa(Long produtoId, Long depositoId, String origemTipo, Long origemId) {
        try {
            // a baixa acabou de acontecer: está entre os movimentos mais recentes do produto no depósito
            Baixas baixas = restClient.get()
                    .uri("/api/v1/movimentos?produtoId={p}&depositoId={d}&sort=id,desc&size=100", produtoId, depositoId)
                    .retrieve().body(Baixas.class);
            return baixas.conteudo().stream()
                    .filter(b -> b.loteId() != null && origemTipo.equals(b.origemTipo()) && origemId.equals(b.origemId()))
                    .map(b -> {
                        Lote lote = restClient.get().uri("/api/v1/lotes/{id}", b.loteId()).retrieve().body(Lote.class);
                        return new LoteBaixado(lote.codigo(), lote.dataValidade(), b.quantidade());
                    })
                    .toList();
        } catch (RestClientException e) {
            throw new BusinessException(ProducaoErrorCode.INTEGRACAO_INDISPONIVEL);
        }
    }

    @Override
    public void publicarComposicao(Composicao composicao) {
        try {
            restClient.put().uri("/api/v1/composicoes-venda").body(composicao).retrieve().toBodilessEntity();
        } catch (RestClientException e) {
            throw new BusinessException(ProducaoErrorCode.INTEGRACAO_INDISPONIVEL);
        }
    }

    @Override
    public void reservar(Long ordemId, List<ItemReserva> itens) {
        try {
            restClient.put().uri("/api/v1/reservas/ORDEM_PRODUCAO/{id}", ordemId)
                    .body(Map.of("itens", itens, "parcial", true))
                    .retrieve().toBodilessEntity();
        } catch (RestClientException e) {
            throw new BusinessException(ProducaoErrorCode.INTEGRACAO_INDISPONIVEL);
        }
    }

    @Override
    public BigDecimal disponivel(Long produtoId, Long depositoId) {
        try {
            return restClient.get().uri("/api/v1/saldos/produto/{p}/deposito/{d}", produtoId, depositoId)
                    .retrieve().body(Saldo.class).quantidadeDisponivel();
        } catch (HttpClientErrorException.NotFound e) {
            return BigDecimal.ZERO;
        } catch (RestClientException e) {
            throw new BusinessException(ProducaoErrorCode.INTEGRACAO_INDISPONIVEL);
        }
    }

    @Override
    public Long empresaDoDeposito(Long depositoId) {
        try {
            return restClient.get().uri("/api/v1/depositos/{id}", depositoId).retrieve().body(Deposito.class).empresaId();
        } catch (HttpClientErrorException.NotFound e) {
            throw new BusinessException(ProducaoErrorCode.DEPOSITO_INVALIDO);
        } catch (RestClientException e) {
            throw new BusinessException(ProducaoErrorCode.INTEGRACAO_INDISPONIVEL);
        }
    }
}
