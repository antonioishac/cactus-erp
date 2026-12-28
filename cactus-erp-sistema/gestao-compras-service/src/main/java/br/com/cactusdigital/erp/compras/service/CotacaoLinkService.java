package br.com.cactusdigital.erp.compras.service;

import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.common.report.NomeLookup;
import br.com.cactusdigital.erp.common.report.NomeLookupRestClient;
import br.com.cactusdigital.erp.common.report.NomeResolver;
import br.com.cactusdigital.erp.compras.dto.CotacaoLinkResponse;
import br.com.cactusdigital.erp.compras.dto.CotacaoPublicaResponse;
import br.com.cactusdigital.erp.compras.dto.CotacaoRespostaRequest;
import br.com.cactusdigital.erp.compras.entity.CotacaoCompra;
import br.com.cactusdigital.erp.compras.entity.CotacaoLink;
import br.com.cactusdigital.erp.compras.entity.FornecedorCotacao;
import br.com.cactusdigital.erp.compras.entity.FornecedorCotacaoItem;
import br.com.cactusdigital.erp.compras.entity.RequisicaoCompraItem;
import br.com.cactusdigital.erp.compras.entity.SituacaoCotacaoCompra;
import br.com.cactusdigital.erp.compras.repository.CotacaoLinkRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

@Service
public class CotacaoLinkService {

    private static final SecureRandom ALEATORIO = new SecureRandom();

    private final CotacaoLinkRepository repository;
    private final CotacaoCompraService cotacaoService;
    private final NomeLookup produtos;

    public CotacaoLinkService(CotacaoLinkRepository repository, CotacaoCompraService cotacaoService,
            RestClient cadastroBaseRestClient) {
        this.repository = repository;
        this.cotacaoService = cotacaoService;
        this.produtos = new NomeLookupRestClient(cadastroBaseRestClient, "/api/v1/produtos/nomes");
    }

    /** Novo link revoga o anterior do mesmo fornecedor. */
    @Transactional
    public CotacaoLinkResponse gerar(Long cotacaoId, Long fornecedorCotacaoId, int diasValidade) {
        cotacaoService.bloquearAberta(cotacaoId);
        FornecedorCotacao fornecedor = cotacaoService.buscarFornecedorCotacao(cotacaoId, fornecedorCotacaoId);
        revogarAtivos(fornecedor.getId());
        byte[] bytes = new byte[32];
        ALEATORIO.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant expira = Instant.now().plus(Duration.ofDays(Math.clamp(diasValidade, 1, 30)));
        repository.save(CotacaoLink.builder().fornecedorCotacao(fornecedor).tokenHash(hash(token)).expiraEm(expira).build());
        return new CotacaoLinkResponse(token, expira);
    }

    @Transactional
    public void revogar(Long cotacaoId, Long fornecedorCotacaoId) {
        revogarAtivos(cotacaoService.buscarFornecedorCotacao(cotacaoId, fornecedorCotacaoId).getId());
    }

    private void revogarAtivos(Long fornecedorCotacaoId) {
        repository.findByFornecedorCotacaoIdAndRevogadoEmIsNull(fornecedorCotacaoId)
                .forEach(l -> l.setRevogadoEm(Instant.now()));
    }

    @Transactional(readOnly = true)
    public CotacaoPublicaResponse consultar(String token) {
        return resposta(valido(token));
    }

    /** Substitui os preços do fornecedor; pode ser reenviado enquanto o link valer e a cotação estiver aberta. */
    @Transactional
    public CotacaoPublicaResponse responder(String token, CotacaoRespostaRequest request) {
        cotacaoService.bloquearAberta(repository.cotacaoDoToken(hash(token)).orElseThrow(this::indisponivel));
        CotacaoLink link = valido(token);
        FornecedorCotacao fornecedor = link.getFornecedorCotacao();
        Map<Long, BigDecimal> quantidades = quantidades(fornecedor.getCotacao());
        Map<Long, BigDecimal> precos = new LinkedHashMap<>();
        request.itens().forEach(i -> precos.put(i.produtoId(), i.valorUnitario()));

        fornecedor.getItens().clear();
        precos.forEach((produtoId, preco) -> {
            BigDecimal quantidade = quantidades.get(produtoId);
            if (quantidade == null) {
                throw indisponivel();
            }
            fornecedor.getItens().add(FornecedorCotacaoItem.builder()
                    .fornecedorCotacao(fornecedor)
                    .produtoId(produtoId)
                    .quantidade(quantidade)
                    .valorUnitario(preco)
                    .valorDesconto(BigDecimal.ZERO)
                    .valorTotal(quantidade.multiply(preco))
                    .build());
        });
        cotacaoService.recalcularTotais(fornecedor);
        fornecedor.setPrazoEntrega(request.prazoEntrega());
        fornecedor.setCondicoesPagamento(request.condicoesPagamento());
        link.setRespondidoEm(Instant.now());
        return resposta(link);
    }

    /** Mesma resposta para token inexistente, vencido, revogado ou de cotação encerrada. */
    private CotacaoLink valido(String token) {
        return repository.findByTokenHash(hash(token))
                .filter(l -> l.getRevogadoEm() == null && l.getExpiraEm().isAfter(Instant.now()))
                .filter(l -> l.getFornecedorCotacao().getCotacao().getSituacao() == SituacaoCotacaoCompra.ABERTA)
                .orElseThrow(this::indisponivel);
    }

    private NotFoundException indisponivel() {
        return NotFoundException.of("Link de cotação", 0L);
    }

    private Map<Long, BigDecimal> quantidades(CotacaoCompra cotacao) {
        Map<Long, BigDecimal> quantidades = new LinkedHashMap<>();
        for (RequisicaoCompraItem item : cotacao.getRequisicao().getItens()) {
            quantidades.merge(item.getProdutoId(), item.getQuantidade(), BigDecimal::add);
        }
        return quantidades;
    }

    private CotacaoPublicaResponse resposta(CotacaoLink link) {
        FornecedorCotacao fornecedor = link.getFornecedorCotacao();
        CotacaoCompra cotacao = fornecedor.getCotacao();
        Map<Long, BigDecimal> quantidades = quantidades(cotacao);
        Map<Long, String> nomes = NomeResolver.resolver(produtos, List.copyOf(quantidades.keySet()));
        Map<Long, BigDecimal> precos = new LinkedHashMap<>();
        fornecedor.getItens().forEach(i -> precos.put(i.getProdutoId(), i.getValorUnitario()));
        return new CotacaoPublicaResponse(cotacao.getDescricao(), fornecedor.getPrazoEntrega(),
                fornecedor.getCondicoesPagamento(), link.getExpiraEm(), link.getRespondidoEm(),
                quantidades.entrySet().stream().map(e -> new CotacaoPublicaResponse.Item(e.getKey(),
                        NomeResolver.nomeOuId(nomes, e.getKey()), e.getValue(), precos.get(e.getKey()))).toList());
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
