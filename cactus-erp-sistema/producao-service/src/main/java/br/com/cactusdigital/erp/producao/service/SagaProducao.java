package br.com.cactusdigital.erp.producao.service;

import br.com.cactusdigital.erp.producao.client.EstoqueMovimentos;
import br.com.cactusdigital.erp.producao.client.EstoqueMovimentos.Lancamento;
import br.com.cactusdigital.erp.producao.entity.Apontamento;
import br.com.cactusdigital.erp.producao.entity.ApontamentoConsumo;
import br.com.cactusdigital.erp.producao.entity.ApontamentoCoproduto;
import br.com.cactusdigital.erp.producao.entity.OrdemProducao;
import br.com.cactusdigital.erp.producao.entity.SituacaoApontamento;
import br.com.cactusdigital.erp.producao.entity.SituacaoOrdem;
import br.com.cactusdigital.erp.producao.exception.ProducaoErrorCode;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Lançamentos de um apontamento no estoque: baixa os insumos e dá entrada no acabado ao custo do que foi consumido.
 * Todo movimento é idempotente no estoque, então repetir a saga inteira é seguro. Indisponibilidade mantém o apontamento
 * pendente; recusa (ex: saldo insuficiente) compensa o que já foi lançado.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SagaProducao {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final EstoqueMovimentos estoque;

    /** @return a recusa do estoque, quando houve. */
    BusinessException executar(OrdemProducao ordem, Apontamento apontamento) {
        try {
            if (apontamento.getSituacao() == SituacaoApontamento.PENDENTE) {
                lancar(ordem, apontamento);
            } else if (apontamento.getSituacao() == SituacaoApontamento.ESTORNANDO) {
                estornar(ordem, apontamento);
            }
            return null;
        } catch (BusinessException e) {
            apontamento.setMensagem(cortar(e.getMessage()));
            if (e.getErrorCode() != ProducaoErrorCode.ESTOQUE_RECUSOU) {
                log.warn("Apontamento {} aguardando reprocessamento: {}", apontamento.getId(), e.getMessage());
                return null;
            }
            if (apontamento.getSituacao() == SituacaoApontamento.PENDENTE) {
                compensar(ordem, apontamento);
            } else {
                // a recusa do estorno é sempre no primeiro passo (saída do acabado): nada foi desfeito
                apontamento.setSituacao(SituacaoApontamento.CONCLUIDO);
            }
            return e;
        }
    }

    private void lancar(OrdemProducao ordem, Apontamento apontamento) {
        BigDecimal custo = BigDecimal.ZERO;
        boolean completo = true;
        for (ApontamentoConsumo consumo : apontamento.getConsumos()) {
            var movimento = estoque.lancar(new Lancamento(consumo.getProdutoId(), ordem.getDepositoInsumoId(), "SAIDA",
                    consumo.getQuantidade(), null, "PRODUCAO_CONSUMO", consumo.getId(), observacao(ordem)).daReserva(ordem.getId()));
            consumo.setMovimentoId(movimento.id());
            consumo.setCustoUnitario(movimento.custoUnitario());
            consumo.setLotes(lotesConsumidos(ordem, consumo));
            if (movimento.custoUnitario() == null || movimento.custoUnitario().signum() <= 0) {
                completo = false;
            } else {
                custo = custo.add(movimento.custoUnitario().multiply(consumo.getQuantidade()));
            }
        }
        apontamento.setCustoMaterial(custo.setScale(6, RoundingMode.HALF_UP));
        apontamento.setCustoCompleto(completo);
        BigDecimal boa = apontamento.getQuantidadeBoa();
        // antes da entrada principal: uma recusa aqui ainda é compensável por inteiro
        lancarCoprodutos(ordem, apontamento);
        if (boa.signum() > 0) {
            BigDecimal total = apontamento.custoPrincipal();
            BigDecimal unitario = total.signum() > 0 ? total.divide(boa, 6, RoundingMode.HALF_UP) : null;
            if (apontamento.getLoteCodigo() != null) {
                apontamento.setLoteId(estoque.lote(ordem.getProdutoId(), apontamento.getLoteCodigo(), LocalDate.now(),
                        apontamento.getLoteValidade()));
            }
            apontamento.setMovimentoEntradaId(estoque.lancar(new Lancamento(ordem.getProdutoId(), ordem.getDepositoAcabadoId(),
                    "ENTRADA", boa, unitario, "PRODUCAO_ENTRADA", apontamento.getId(), observacao(ordem))
                    .noLote(apontamento.getLoteId())).id());
        }
        apontamento.setSituacao(SituacaoApontamento.CONCLUIDO);
        apontamento.setMensagem(null);
        ordem.setQuantidadeProduzida(ordem.getQuantidadeProduzida().add(boa));
        ordem.setQuantidadeRefugo(ordem.getQuantidadeRefugo().add(apontamento.getQuantidadeRefugo()));
        ordem.setSituacao(SituacaoOrdem.EM_PRODUCAO);
    }

    private void lancarCoprodutos(OrdemProducao ordem, Apontamento apontamento) {
        BigDecimal total = apontamento.getCustoMaterial().add(apontamento.getCustoOperacao());
        for (ApontamentoCoproduto c : apontamento.getCoprodutos()) {
            c.setCustoUnitario(total.signum() > 0 ? total.multiply(c.getPercentualCusto()).movePointLeft(2)
                    .divide(c.getQuantidade(), 6, RoundingMode.HALF_UP) : null);
            c.setMovimentoId(estoque.lancar(new Lancamento(c.getProdutoId(), ordem.getDepositoAcabadoId(), "ENTRADA",
                    c.getQuantidade(), c.getCustoUnitario(), "PRODUCAO_COPRODUTO", c.getId(), observacao(ordem))).id());
        }
    }

    private void retirarCoprodutos(OrdemProducao ordem, Apontamento apontamento) {
        apontamento.getCoprodutos().stream().filter(c -> c.getMovimentoId() != null).forEach(c -> estoque.lancar(
                new Lancamento(c.getProdutoId(), ordem.getDepositoAcabadoId(), "SAIDA", c.getQuantidade(), null,
                        "ESTORNO_COPRODUTO", c.getId(), observacao(ordem))));
    }

    /** Só para rastreabilidade: se a consulta falhar, o apontamento segue sem a informação. */
    private String lotesConsumidos(OrdemProducao ordem, ApontamentoConsumo consumo) {
        try {
            String texto = estoque.lotesDaBaixa(consumo.getProdutoId(), ordem.getDepositoInsumoId(), "PRODUCAO_CONSUMO",
                    consumo.getId()).stream()
                    .map(l -> l.codigo() + (l.validade() != null ? " val. " + DATA.format(l.validade()) : "") + " ("
                            + l.quantidade().stripTrailingZeros().toPlainString() + ")")
                    .collect(Collectors.joining("; "));
            return texto.isEmpty() ? null : cortar(texto);
        } catch (BusinessException e) {
            log.warn("Consumo {}: lotes não consultados: {}", consumo.getId(), e.getMessage());
            return null;
        }
    }

    private void compensar(OrdemProducao ordem, Apontamento apontamento) {
        try {
            retirarCoprodutos(ordem, apontamento);
            devolverInsumos(ordem, apontamento);
            apontamento.setSituacao(SituacaoApontamento.FALHOU);
        } catch (BusinessException e) {
            // fica pendente: o reprocessamento repete a recusa e tenta compensar de novo
            log.error("Apontamento {}: compensação incompleta", apontamento.getId(), e);
        }
    }

    private void estornar(OrdemProducao ordem, Apontamento apontamento) {
        BigDecimal boa = apontamento.getQuantidadeBoa();
        if (apontamento.getMovimentoEntradaId() != null) {
            estoque.lancar(new Lancamento(ordem.getProdutoId(), ordem.getDepositoAcabadoId(), "SAIDA", boa, null,
                    "ESTORNO_PRODUCAO_ENTRADA", apontamento.getId(), observacao(ordem)).noLote(apontamento.getLoteId()));
        }
        try {
            retirarCoprodutos(ordem, apontamento);
        } catch (BusinessException e) {
            // o acabado já saiu: não dá para voltar a concluído, fica estornando até o reprocesso
            if (apontamento.getMovimentoEntradaId() == null || e.getErrorCode() != ProducaoErrorCode.ESTOQUE_RECUSOU) {
                throw e;
            }
            throw new BusinessException(ProducaoErrorCode.ESTORNO_INCOMPLETO, e.getMessage());
        }
        devolverInsumos(ordem, apontamento);
        apontamento.setSituacao(SituacaoApontamento.ESTORNADO);
        apontamento.setMensagem(null);
        ordem.setQuantidadeProduzida(ordem.getQuantidadeProduzida().subtract(boa));
        ordem.setQuantidadeRefugo(ordem.getQuantidadeRefugo().subtract(apontamento.getQuantidadeRefugo()));
        if (ordem.getSituacao() == SituacaoOrdem.CONCLUIDA) {
            ordem.setSituacao(SituacaoOrdem.EM_PRODUCAO);
        }
    }

    /** Só o que foi baixado (tem movimento), pelo custo da baixa. */
    private void devolverInsumos(OrdemProducao ordem, Apontamento apontamento) {
        apontamento.getConsumos().stream().filter(c -> c.getMovimentoId() != null).forEach(c -> estoque.lancar(
                new Lancamento(c.getProdutoId(), ordem.getDepositoInsumoId(), "ENTRADA", c.getQuantidade(),
                        c.getCustoUnitario(), "ESTORNO_PRODUCAO_CONSUMO", c.getId(), observacao(ordem)).daReserva(ordem.getId())));
    }

    private static String observacao(OrdemProducao ordem) {
        return "Ordem de produção " + ordem.getId();
    }

    private static String cortar(String texto) {
        return texto == null || texto.length() <= 500 ? texto : texto.substring(0, 500);
    }
}
