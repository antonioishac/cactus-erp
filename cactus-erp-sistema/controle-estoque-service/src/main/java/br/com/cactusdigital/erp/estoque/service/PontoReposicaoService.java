package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.estoque.dto.PontoReposicaoRequest;
import br.com.cactusdigital.erp.estoque.dto.PontoReposicaoResponse;
import br.com.cactusdigital.erp.estoque.dto.ReposicaoDepositoResponse;
import br.com.cactusdigital.erp.estoque.dto.SugestaoTransferenciaResponse;
import br.com.cactusdigital.erp.estoque.entity.Deposito;
import br.com.cactusdigital.erp.estoque.entity.PontoReposicao;
import br.com.cactusdigital.erp.estoque.entity.SaldoEstoque;
import br.com.cactusdigital.erp.estoque.exception.EstoqueErrorCode;
import br.com.cactusdigital.erp.estoque.repository.DepositoRepository;
import br.com.cactusdigital.erp.estoque.repository.PontoReposicaoRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

/**
 * Mínimo/máximo/ponto de pedido por produto x depósito. Sem mínimo no depósito vale o do produto; sem ponto de
 * pedido vale o mínimo; sem máximo repõe até o ponto.
 */
@Service
@RequiredArgsConstructor
public class PontoReposicaoService {

    private static final int LOTE = 500;

    private final PontoReposicaoRepository repository;
    private final DepositoRepository depositoRepository;
    private final RestClient cadastroBaseRestClient;
    private final EmpresasDoUsuario empresasDoUsuario;

    @Transactional(readOnly = true)
    public Page<PontoReposicaoResponse> listar(Long empresaId, Long depositoId, Long produtoId, Pageable pageable) {
        return repository.filtrar(empresaId, depositoId, produtoId, pageable).map(PontoReposicaoService::resposta);
    }

    @Transactional
    public PontoReposicaoResponse salvar(Long produtoId, Long depositoId, PontoReposicaoRequest request) {
        validar(request);
        Deposito deposito = depositoRepository.findById(depositoId)
                .orElseThrow(() -> new NotFoundException("Depósito não encontrado: " + depositoId));
        EscopoEmpresa.exigir(deposito);
        PontoReposicao ponto = repository.findByProdutoIdAndDepositoId(produtoId, depositoId)
                .orElseGet(() -> PontoReposicao.builder().produtoId(produtoId).deposito(deposito).build());
        ponto.setEstoqueMinimo(request.estoqueMinimo());
        ponto.setEstoqueMaximo(request.estoqueMaximo());
        ponto.setPontoPedido(request.pontoPedido());
        return resposta(repository.save(ponto));
    }

    @Transactional
    public void excluir(Long produtoId, Long depositoId) {
        repository.findByProdutoIdAndDepositoId(produtoId, depositoId).ifPresent(ponto -> {
            EscopoEmpresa.exigir(ponto.getDeposito());
            repository.delete(ponto);
        });
    }

    /** Só entram pares com saldo lançado ou parâmetro cadastrado; o mais abaixo do ponto primeiro. */
    @Transactional(readOnly = true)
    public List<ReposicaoDepositoResponse> reposicao(Long empresaId, Long depositoId) {
        record Par(Long produtoId, Long depositoId) {
        }
        Map<Par, PontoReposicao> parametros = new LinkedHashMap<>();
        repository.daEmpresa(empresaId, depositoId)
                .forEach(p -> parametros.put(new Par(p.getProdutoId(), p.getDeposito().getId()), p));
        Map<Par, SaldoEstoque> saldos = new LinkedHashMap<>();
        repository.saldos(empresaId, depositoId)
                .forEach(s -> saldos.put(new Par(s.getProdutoId(), s.getDeposito().getId()), s));
        Set<Par> pares = new LinkedHashSet<>(parametros.keySet());
        pares.addAll(saldos.keySet());
        Map<Long, BigDecimal> doProduto = minimosDosProdutos(pares.stream().map(Par::produtoId).distinct().toList());

        List<ReposicaoDepositoResponse> resultado = new ArrayList<>();
        for (Par par : pares) {
            PontoReposicao p = parametros.get(par);
            SaldoEstoque s = saldos.get(par);
            Deposito deposito = p != null ? p.getDeposito() : s.getDeposito();
            BigDecimal disponivel = s == null ? BigDecimal.ZERO : s.getQuantidadeDisponivel();
            BigDecimal minimo = minimo(p, doProduto.get(par.produtoId()));
            BigDecimal ponto = ponto(p, minimo);
            BigDecimal maximo = p == null ? null : p.getEstoqueMaximo();
            BigDecimal sugerida = sugerir(disponivel, ponto, maximo);
            if (sugerida != null) {
                resultado.add(new ReposicaoDepositoResponse(par.produtoId(), null, deposito.getId(), deposito.getNome(),
                        disponivel, minimo, ponto, maximo, sugerida));
            }
        }
        resultado.sort(Comparator.comparing((ReposicaoDepositoResponse r) -> r.quantidadeDisponivel().subtract(r.pontoPedido())));
        return resultado;
    }

    /**
     * O que as outras filiais do usuário podem ceder antes de comprar: só a sobra acima do ponto de pedido delas,
     * a maior primeiro, sem prometer a mesma sobra duas vezes.
     */
    @Transactional(readOnly = true)
    public List<SugestaoTransferenciaResponse> entreFiliais(Long empresaId, Long depositoId) {
        List<ReposicaoDepositoResponse> faltas = reposicao(empresaId, depositoId).stream().limit(500).toList();
        if (faltas.isEmpty()) {
            return List.of();
        }
        Set<Long> produtos = faltas.stream().map(ReposicaoDepositoResponse::produtoId).collect(Collectors.toSet());
        Map<Long, BigDecimal> doProduto = minimosDosProdutos(List.copyOf(produtos));
        List<Sobra> sobras = new ArrayList<>();
        empresasDoUsuario.listar().stream()
                .filter(a -> a.pode("ESTOQUE_CONSULTAR") && !a.empresaId().equals(empresaId))
                .forEach(a -> {
                    Map<List<Long>, PontoReposicao> parametros = repository.daEmpresa(a.empresaId(), null).stream()
                            .collect(Collectors.toMap(p -> List.of(p.getProdutoId(), p.getDeposito().getId()), p -> p));
                    for (SaldoEstoque s : repository.saldos(a.empresaId(), null)) {
                        Deposito d = s.getDeposito();
                        if (!produtos.contains(s.getProdutoId()) || d.getSituacao() != Situacao.ATIVO) {
                            continue;
                        }
                        PontoReposicao p = parametros.get(List.of(s.getProdutoId(), d.getId()));
                        BigDecimal ponto = ponto(p, minimo(p, doProduto.get(s.getProdutoId())));
                        BigDecimal sobra = s.getQuantidadeDisponivel().subtract(ponto == null ? BigDecimal.ZERO : ponto);
                        if (sobra.signum() > 0) {
                            sobras.add(new Sobra(s.getProdutoId(), a.empresaId(), d.getId(), d.getNome(), sobra));
                        }
                    }
                });
        return distribuir(faltas, sobras);
    }

    record Sobra(Long produtoId, Long empresaId, Long depositoId, String depositoNome, BigDecimal quantidade) {
    }

    /** {@code faltas} já vem da mais urgente para a menos. */
    static List<SugestaoTransferenciaResponse> distribuir(List<ReposicaoDepositoResponse> faltas, List<Sobra> sobras) {
        Map<Long, List<Sobra>> porProduto = new HashMap<>();
        sobras.stream().sorted(Comparator.comparing(Sobra::quantidade).reversed())
                .forEach(s -> porProduto.computeIfAbsent(s.produtoId(), k -> new ArrayList<>()).add(s));
        List<SugestaoTransferenciaResponse> resultado = new ArrayList<>();
        for (ReposicaoDepositoResponse falta : faltas) {
            BigDecimal resta = falta.quantidadeSugerida();
            List<Sobra> origens = porProduto.getOrDefault(falta.produtoId(), List.of());
            for (int i = 0; i < origens.size() && resta.signum() > 0; i++) {
                Sobra s = origens.get(i);
                BigDecimal quantidade = resta.min(s.quantidade());
                if (quantidade.signum() > 0) {
                    resultado.add(new SugestaoTransferenciaResponse(falta.produtoId(), falta.depositoId(),
                            s.empresaId(), s.depositoId(), s.depositoNome(), quantidade));
                    origens.set(i, new Sobra(s.produtoId(), s.empresaId(), s.depositoId(), s.depositoNome(),
                            s.quantidade().subtract(quantidade)));
                    resta = resta.subtract(quantidade);
                }
            }
        }
        return resultado;
    }

    private static BigDecimal minimo(PontoReposicao p, BigDecimal doProduto) {
        return p != null && p.getEstoqueMinimo() != null ? p.getEstoqueMinimo() : doProduto;
    }

    private static BigDecimal ponto(PontoReposicao p, BigDecimal minimo) {
        return p != null && p.getPontoPedido() != null ? p.getPontoPedido() : minimo;
    }

    /** {@code null} = não precisa repor. */
    static BigDecimal sugerir(BigDecimal disponivel, BigDecimal ponto, BigDecimal maximo) {
        if (ponto == null || disponivel.compareTo(ponto) > 0) {
            return null;
        }
        BigDecimal quantidade = (maximo != null ? maximo : ponto).subtract(disponivel);
        return quantidade.signum() > 0 ? quantidade : null;
    }

    private static void validar(PontoReposicaoRequest r) {
        List<BigDecimal> informados = Stream.of(r.estoqueMinimo(), r.pontoPedido(), r.estoqueMaximo())
                .filter(Objects::nonNull).toList();
        boolean fora = informados.isEmpty();
        for (int i = 1; i < informados.size(); i++) {
            fora |= informados.get(i - 1).compareTo(informados.get(i)) > 0;
        }
        if (fora) {
            throw new BusinessException(EstoqueErrorCode.PONTO_REPOSICAO_INVALIDO);
        }
    }

    private Map<Long, BigDecimal> minimosDosProdutos(List<Long> ids) {
        Map<Long, BigDecimal> minimos = new LinkedHashMap<>();
        for (int i = 0; i < ids.size(); i += LOTE) {
            List<Long> parte = ids.subList(i, Math.min(i + LOTE, ids.size()));
            minimos.putAll(cadastroBaseRestClient.get()
                    .uri(u -> u.path("/api/v1/produtos/estoques-minimos").queryParam("ids", parte.toArray()).build())
                    .retrieve()
                    .body(new ParameterizedTypeReference<Map<Long, BigDecimal>>() {
                    }));
        }
        return minimos;
    }

    private static PontoReposicaoResponse resposta(PontoReposicao p) {
        return new PontoReposicaoResponse(p.getId(), p.getProdutoId(), null, p.getDeposito().getId(),
                p.getDeposito().getNome(), p.getEstoqueMinimo(), p.getEstoqueMaximo(), p.getPontoPedido());
    }
}
