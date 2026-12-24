package br.com.cactusdigital.erp.producao.client;

import java.math.BigDecimal;

public interface EstoqueMovimentos {

    record Lancamento(Long produtoId, Long depositoId, String tipoMovimento, BigDecimal quantidade, BigDecimal custoUnitario,
            String origemTipo, Long origemId, String observacao) {
    }

    record Movimento(Long id, BigDecimal custoUnitario) {
    }

    /**
     * Idempotente por origem (tipo + id).
     *
     * @throws br.com.cactusdigital.erp.common.exception.BusinessException ESTOQUE_RECUSOU quando nada foi lançado;
     *         INTEGRACAO_INDISPONIVEL quando o resultado é desconhecido e a chamada deve ser repetida.
     */
    Movimento lancar(Lancamento lancamento);

    /** Empresa dona do depósito. */
    Long empresaDoDeposito(Long depositoId);
}
