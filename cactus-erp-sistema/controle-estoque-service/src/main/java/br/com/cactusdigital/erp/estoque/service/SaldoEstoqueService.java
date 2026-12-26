package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.estoque.dto.SaldoAgregadoResponse;
import br.com.cactusdigital.erp.estoque.dto.SaldoEstoqueResponse;
import br.com.cactusdigital.erp.estoque.entity.SaldoEstoque;
import br.com.cactusdigital.erp.estoque.mapper.EstoqueMapper;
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

    @Transactional(readOnly = true)
    public Page<SaldoEstoqueResponse> listar(Long produtoId, Long depositoId, Pageable pageable) {
        Page<SaldoEstoque> pagina;
        if (produtoId != null) {
            pagina = repository.findByProdutoId(produtoId, pageable);
        } else if (depositoId != null) {
            pagina = repository.findByDepositoId(depositoId, pageable);
        } else {
            pagina = repository.findAll(pageable);
        }
        return pagina.map(mapper::toResponse);
    }

    @Transactional(readOnly = true)
    public SaldoEstoqueResponse buscarPorProdutoEDeposito(Long produtoId, Long depositoId) {
        return repository.findByProdutoIdAndDepositoId(produtoId, depositoId)
                .map(mapper::toResponse)
                .orElseThrow(() -> NotFoundException.of("Saldo de estoque", produtoId + "/" + depositoId));
    }

    /**
     * Soma o saldo de cada produto em todos os depósitos da empresa — usado pelo
     * {@code sincronizacao-service} (Fase 6) pra compor o pull de produto pro PDV.
     * Produto sem nenhum saldo lançado ainda não aparece na resposta (o chamador trata
     * ausência como zero, mesma semântica de "nunca movimentado").
     */
    @Transactional(readOnly = true)
    public List<SaldoAgregadoResponse> agregarPorEmpresaEProdutos(Long empresaId, List<Long> produtoIds) {
        if (produtoIds == null || produtoIds.isEmpty()) {
            return List.of();
        }
        return repository.agregarPorEmpresaEProdutos(empresaId, produtoIds).stream()
                .map(linha -> {
                    Long produtoId = (Long) linha[0];
                    BigDecimal total = (BigDecimal) linha[1];
                    BigDecimal reservada = (BigDecimal) linha[2];
                    return new SaldoAgregadoResponse(produtoId, total, reservada, total.subtract(reservada).subtract((BigDecimal) linha[3]));
                })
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
        return repository.produtosComSaldoAlterado(empresaId, desde, pageable).stream()
                .map(linha -> {
                    BigDecimal total = (BigDecimal) linha[1];
                    BigDecimal reservada = (BigDecimal) linha[2];
                    return new br.com.cactusdigital.erp.estoque.dto.SaldoAlteradoResponse((Long) linha[0], total, reservada,
                            total.subtract(reservada).subtract((BigDecimal) linha[4]), (java.time.Instant) linha[3]);
                })
                .toList();
    }
}
