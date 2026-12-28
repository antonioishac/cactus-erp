package br.com.cactusdigital.erp.os.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.saga.SagaOrchestrator;
import br.com.cactusdigital.erp.common.saga.SagaStep;
import br.com.cactusdigital.erp.os.client.EstoqueClient;
import br.com.cactusdigital.erp.os.client.FinanceiroClient;
import br.com.cactusdigital.erp.os.dto.EncerrarOsRequest;
import br.com.cactusdigital.erp.os.entity.OsAbertura;
import br.com.cactusdigital.erp.os.entity.OsBaixaEstoque;
import br.com.cactusdigital.erp.os.entity.OsProdutoServico;
import br.com.cactusdigital.erp.os.entity.TipoItemOs;
import br.com.cactusdigital.erp.os.exception.OsErrorCode;
import br.com.cactusdigital.erp.os.repository.OsBaixaEstoqueRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Efeitos do encerramento da OS nos outros serviços. Roda dentro da transação que trava a OS.
 * <p>
 * Encerrar é uma saga (baixa por peça, título por último). Cada tentativa grava linhas novas de baixa, então uma
 * tentativa compensada nunca reaproveita o {@code origemId} de outra. Reabrir não precisa de compensação: cancelar o
 * título (primeiro, é o único passo que pode ser recusado) e devolver as peças são idempotentes, basta repetir.
 */
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class OsFaturamentoService {

    private final OsBaixaEstoqueRepository baixaRepository;
    private final EstoqueClient estoqueClient;
    private final FinanceiroClient financeiroClient;
    private final SagaOrchestrator sagaOrchestrator;

    public void faturar(OsAbertura os, EncerrarOsRequest request) {
        List<OsProdutoServico> pecas = os.getItens().stream().filter(i -> i.getTipo() == TipoItemOs.PRODUTO).toList();
        boolean cobrar = !Boolean.FALSE.equals(request.faturar()) && os.getValorTotal().signum() > 0;

        int quantidadeParcelas = request.parcelas() != null ? request.parcelas() : 1;
        if (cobrar && os.getValorTotal().compareTo(BigDecimal.valueOf(quantidadeParcelas, 2)) < 0) {
            throw new BusinessException(OsErrorCode.VALOR_MENOR_QUE_PARCELAS);
        }

        List<SagaStep<OsAbertura>> passos = new ArrayList<>();
        if (!pecas.isEmpty()) {
            exigirDepositoDaEmpresa(os, request.depositoId());
            for (OsProdutoServico peca : pecas) {
                passos.add(baixa(baixaRepository.save(OsBaixaEstoque.builder()
                        .osAberturaId(os.getId())
                        .produtoId(peca.getProdutoId())
                        .depositoId(request.depositoId())
                        .quantidade(peca.getQuantidade())
                        .build())));
            }
        }
        if (cobrar) {
            passos.add(titulos(request, quantidadeParcelas));
        }
        if (!passos.isEmpty()) {
            sagaOrchestrator.executar("ENCERRAR_OS", os, passos);
        }
        os.setFaturada(cobrar);
    }

    public void desfazer(OsAbertura os) {
        if (os.isFaturada()) {
            financeiroClient.cancelar(os.getId());
            os.setFaturada(false);
        }
        List<OsBaixaEstoque> baixas = baixaRepository.findByOsAberturaId(os.getId());
        baixas.forEach(b -> estoqueClient.devolver(
                b.getProdutoId(), b.getDepositoId(), b.getQuantidade(), b.getId(), os.getId()));
        baixaRepository.deleteAll(baixas);
    }

    private void exigirDepositoDaEmpresa(OsAbertura os, Long depositoId) {
        if (depositoId == null) {
            throw new BusinessException(OsErrorCode.DEPOSITO_OBRIGATORIO);
        }
        if (!Objects.equals(estoqueClient.empresaDoDeposito(depositoId), os.getEmpresaId())) {
            throw new BusinessException(OsErrorCode.DEPOSITO_DE_OUTRA_EMPRESA);
        }
    }

    private SagaStep<OsAbertura> baixa(OsBaixaEstoque b) {
        return new SagaStep<>() {
            @Override
            public String nome() {
                return "baixar-peca-" + b.getId();
            }

            @Override
            public void executar(OsAbertura os) {
                estoqueClient.baixar(b.getProdutoId(), b.getDepositoId(), b.getQuantidade(), b.getId(), os.getId());
            }

            @Override
            public void compensar(OsAbertura os) {
                estoqueClient.devolver(b.getProdutoId(), b.getDepositoId(), b.getQuantidade(), b.getId(), os.getId());
            }
        };
    }

    private SagaStep<OsAbertura> titulos(EncerrarOsRequest request, int quantidade) {
        return new SagaStep<>() {
            @Override
            public String nome() {
                return "gerar-contas-a-receber";
            }

            @Override
            public void executar(OsAbertura os) {
                LocalDate hoje = LocalDate.now(ZoneId.of("America/Sao_Paulo"));
                LocalDate vencimento = request.primeiroVencimento() != null ? request.primeiroVencimento() : hoje;
                try {
                    financeiroClient.gerar(new FinanceiroClient.Titulos(os.getId(), os.getEmpresaId(), os.getClienteId(),
                            hoje, parcelas(os.getValorTotal(), vencimento, quantidade)));
                } catch (RuntimeException falha) {
                    // resposta perdida: o título pode ter sido criado; o cancelamento é idempotente
                    try {
                        financeiroClient.cancelar(os.getId());
                    } catch (RuntimeException aoCancelar) {
                        falha.addSuppressed(aoCancelar);
                    }
                    throw falha;
                }
            }

            @Override
            public void compensar(OsAbertura os) {
                financeiroClient.cancelar(os.getId());
            }
        };
    }

    /** Divide em parcelas iguais (centavos); a última absorve o resto. */
    static List<FinanceiroClient.Parcela> parcelas(BigDecimal total, LocalDate primeiroVencimento, int quantidade) {
        BigDecimal base = total.divide(BigDecimal.valueOf(quantidade), 2, RoundingMode.DOWN);
        List<FinanceiroClient.Parcela> parcelas = new ArrayList<>();
        for (int n = 1; n <= quantidade; n++) {
            BigDecimal valor = n < quantidade ? base : total.subtract(base.multiply(BigDecimal.valueOf(quantidade - 1L)));
            parcelas.add(new FinanceiroClient.Parcela(n, primeiroVencimento.plusMonths(n - 1L), valor));
        }
        return parcelas;
    }
}
