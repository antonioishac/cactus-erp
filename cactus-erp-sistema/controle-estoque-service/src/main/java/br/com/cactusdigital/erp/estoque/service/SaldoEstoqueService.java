package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.estoque.dto.SaldoAgregadoResponse;
import br.com.cactusdigital.erp.estoque.dto.SaldoEstoqueResponse;
import br.com.cactusdigital.erp.estoque.mapper.EstoqueMapper;
import br.com.cactusdigital.erp.estoque.repository.DepositoRepository;
import br.com.cactusdigital.erp.estoque.repository.SaldoEstoqueRepository;
import java.math.BigDecimal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Só leitura — mutação de saldo é exclusiva de {@link EstoqueMovimentoService}, via ledger. */
@Service
@RequiredArgsConstructor
public class SaldoEstoqueService {

    private final SaldoEstoqueRepository repository;
    private final EstoqueMapper mapper;
    private final EmpresasDoUsuario empresasDoUsuario;
    private final DisponibilidadeMontagemService disponibilidadeMontagem;
    private final DepositoRepository depositoRepository;
    private final br.com.cactusdigital.erp.estoque.repository.SaldoEstoqueLoteRepository saldoLoteRepository;

    /** Saldo do produto nos depósitos de todas as empresas em que o usuário pode consultar estoque. */
    @Transactional(readOnly = true)
    public List<br.com.cactusdigital.erp.estoque.dto.SaldoFilialResponse> consolidado(Long produtoId) {
        var acessos = empresasDoUsuario.listar().stream()
                .filter(a -> a.pode("ESTOQUE_CONSULTAR"))
                .collect(java.util.stream.Collectors.toMap(EmpresasDoUsuario.Acesso::empresaId, a -> a));
        if (acessos.isEmpty()) {
            return List.of();
        }
        boolean custoNoToken = br.com.cactusdigital.erp.common.report.PermissaoCusto.podeVer(
                org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication());
        return repository.buscarDoProdutoNasEmpresas(produtoId, acessos.keySet()).stream()
                .map(s -> {
                    var deposito = s.getDeposito();
                    boolean verCusto = custoNoToken && acessos.get(deposito.getEmpresaId()).pode("CUSTO_CONSULTAR");
                    return new br.com.cactusdigital.erp.estoque.dto.SaldoFilialResponse(deposito.getEmpresaId(),
                            deposito.getId(), deposito.getNome(), s.getQuantidade(), s.getQuantidadeReservada(),
                            s.getQuantidadeBloqueada(), s.getQuantidadeDisponivel(),
                            verCusto ? s.getCustoMedioPonderado() : null);
                })
                .toList();
    }

    /** Saldo por lote, o que vence primeiro na frente; vale para depósito de outra filial a que o usuário tem acesso. */
    @Transactional(readOnly = true)
    public List<br.com.cactusdigital.erp.estoque.dto.SaldoLoteResponse> porLote(Long produtoId, Long depositoId) {
        var deposito = depositoRepository.findById(depositoId)
                .orElseThrow(() -> NotFoundException.of("Depósito", depositoId));
        if (!EscopoEmpresa.permite(deposito.getEmpresaId()) && empresasDoUsuario.listar().stream()
                .noneMatch(a -> a.empresaId().equals(deposito.getEmpresaId()) && a.pode("ESTOQUE_CONSULTAR"))) {
            throw new org.springframework.security.access.AccessDeniedException("Sem acesso à outra filial");
        }
        return saldoLoteRepository.comSaldo(depositoId, produtoId).stream()
                .map(s -> new br.com.cactusdigital.erp.estoque.dto.SaldoLoteResponse(s.getLote().getId(),
                        s.getLote().getCodigo(), s.getLote().getDataValidade(), s.getQuantidade()))
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<SaldoEstoqueResponse> listar(Long produtoId, Long depositoId, Pageable pageable) {
        return repository.filtrar(produtoId, depositoId, EscopoEmpresa.restrita(), pageable).map(mapper::toResponse);
    }

    @Transactional(readOnly = true)
    public SaldoEstoqueResponse buscarPorProdutoEDeposito(Long produtoId, Long depositoId) {
        var deposito = depositoRepository.findById(depositoId).orElse(null);
        if (deposito != null) {
            var montado = disponibilidadeMontagem.calcular(deposito.getEmpresaId(), depositoId, List.of(produtoId))
                    .get(produtoId);
            if (montado != null) {
                EscopoEmpresa.exigir(deposito);
                return new SaldoEstoqueResponse(null, produtoId, depositoId, deposito.getNome(), montado.quantidade(),
                        BigDecimal.ZERO, BigDecimal.ZERO, montado.quantidade(), BigDecimal.ZERO, montado.atualizadoEm());
            }
        }
        return repository.findByProdutoIdAndDepositoId(produtoId, depositoId)
                .map(saldo -> {
                    EscopoEmpresa.exigir(saldo.getDeposito());
                    return mapper.toResponse(saldo);
                })
                .orElseThrow(() -> NotFoundException.of("Saldo de estoque", produtoId + "/" + depositoId));
    }

    /**
     * Soma o saldo de cada produto em todos os depósitos da empresa — usado pelo
     * {@code sincronizacao-service} (Fase 6) pra compor o pull de produto pro PDV.
     * Produto sem nenhum saldo lançado ainda não aparece na resposta (o chamador trata
     * ausência como zero, mesma semântica de "nunca movimentado").
     */
    @Transactional(readOnly = true)
    public List<SaldoAgregadoResponse> agregarPorEmpresaEProdutos(Long empresaId, List<Long> produtoIds,
            boolean montagem) {
        if (produtoIds == null || produtoIds.isEmpty()) {
            return List.of();
        }
        var montados = montagem ? disponibilidadeMontagem.calcular(empresaId, null, produtoIds)
                : java.util.Map.<Long, DisponibilidadeMontagemService.Disponibilidade>of();
        var proprios = repository.agregarPorEmpresaEProdutos(empresaId, produtoIds).stream()
                .map(linha -> {
                    Long produtoId = (Long) linha[0];
                    BigDecimal total = (BigDecimal) linha[1];
                    BigDecimal reservada = (BigDecimal) linha[2];
                    return new SaldoAgregadoResponse(produtoId, total, reservada, total.subtract(reservada).subtract((BigDecimal) linha[3]));
                })
                .filter(r -> !montados.containsKey(r.produtoId()));
        return java.util.stream.Stream.concat(proprios, montados.entrySet().stream()
                        .map(e -> new SaldoAgregadoResponse(e.getKey(), e.getValue().quantidade(), BigDecimal.ZERO,
                                e.getValue().quantidade())))
                .toList();
    }

    /** Produto nunca custeado fica fora da resposta: quem consome não pode tratar a ausência como custo zero. */
    @Transactional(readOnly = true)
    public List<br.com.cactusdigital.erp.estoque.dto.CustoMedioResponse> custosMedios(Long empresaId, List<Long> produtoIds) {
        if (produtoIds == null || produtoIds.isEmpty()) {
            return List.of();
        }
        return repository.comCusto(empresaId, produtoIds).stream()
                .collect(java.util.stream.Collectors.groupingBy(s -> s.getProdutoId()))
                .entrySet().stream()
                .map(e -> new br.com.cactusdigital.erp.estoque.dto.CustoMedioResponse(e.getKey(), custoMedio(e.getValue())))
                .toList();
    }

    private static BigDecimal custoMedio(List<br.com.cactusdigital.erp.estoque.entity.SaldoEstoque> saldos) {
        BigDecimal quantidade = BigDecimal.ZERO;
        BigDecimal valor = BigDecimal.ZERO;
        for (var saldo : saldos) {
            if (saldo.getQuantidade().signum() > 0) {
                quantidade = quantidade.add(saldo.getQuantidade());
                valor = valor.add(saldo.getQuantidade().multiply(saldo.getCustoMedioPonderado()));
            }
        }
        if (quantidade.signum() > 0) {
            return valor.divide(quantidade, 6, java.math.RoundingMode.HALF_UP);
        }
        return saldos.stream()
                .max(java.util.Comparator.comparing(s -> s.getDataUltimaMovimentacao() != null
                        ? s.getDataUltimaMovimentacao() : java.time.Instant.EPOCH))
                .orElseThrow()
                .getCustoMedioPonderado();
    }

    /** Página de produtos cujo saldo mudou desde o cursor (inclusive), para o pull de saldo do PDV. */
    @Transactional(readOnly = true)
    public List<br.com.cactusdigital.erp.estoque.dto.SaldoAlteradoResponse> saldosAlterados(
            Long empresaId, java.time.Instant desde, org.springframework.data.domain.Pageable pageable) {
        var compostos = disponibilidadeMontagem.compostos(empresaId);
        var montados = disponibilidadeMontagem.calcular(empresaId, null, compostos).entrySet().stream()
                .filter(e -> e.getValue().atualizadoEm() != null
                        && (desde == null || !e.getValue().atualizadoEm().isBefore(desde)))
                .map(e -> new br.com.cactusdigital.erp.estoque.dto.SaldoAlteradoResponse(e.getKey(), e.getValue().quantidade(),
                        BigDecimal.ZERO, e.getValue().quantidade(), e.getValue().atualizadoEm()))
                .toList();
        // com montados, a página é recortada depois de juntar as duas fontes pela data
        var consulta = montados.isEmpty() ? pageable : org.springframework.data.domain.PageRequest.of(0,
                Math.toIntExact(pageable.getOffset() + pageable.getPageSize()));
        var proprios = repository.produtosComSaldoAlterado(empresaId, desde,
                        compostos.isEmpty() ? java.util.Set.of(-1L) : compostos, consulta).stream()
                .map(linha -> {
                    BigDecimal total = (BigDecimal) linha[1];
                    BigDecimal reservada = (BigDecimal) linha[2];
                    return new br.com.cactusdigital.erp.estoque.dto.SaldoAlteradoResponse((Long) linha[0], total, reservada,
                            total.subtract(reservada).subtract((BigDecimal) linha[4]), (java.time.Instant) linha[3]);
                });
        if (montados.isEmpty()) {
            return proprios.toList();
        }
        return java.util.stream.Stream.concat(proprios, montados.stream())
                .sorted(java.util.Comparator
                        .comparing(br.com.cactusdigital.erp.estoque.dto.SaldoAlteradoResponse::dataAtualizacao)
                        .thenComparing(br.com.cactusdigital.erp.estoque.dto.SaldoAlteradoResponse::produtoId))
                .skip(pageable.getOffset())
                .limit(pageable.getPageSize())
                .toList();
    }
}
