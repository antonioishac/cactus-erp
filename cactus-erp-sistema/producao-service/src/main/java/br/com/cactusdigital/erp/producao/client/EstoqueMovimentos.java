package br.com.cactusdigital.erp.producao.client;

import java.math.BigDecimal;

public interface EstoqueMovimentos {

    record Lancamento(Long produtoId, Long depositoId, String tipoMovimento, BigDecimal quantidade, BigDecimal custoUnitario,
            String origemTipo, Long origemId, String observacao, String reservaTipo, Long reservaOrigemId, Long loteId) {

        public Lancamento(Long produtoId, Long depositoId, String tipoMovimento, BigDecimal quantidade,
                BigDecimal custoUnitario, String origemTipo, Long origemId, String observacao) {
            this(produtoId, depositoId, tipoMovimento, quantidade, custoUnitario, origemTipo, origemId, observacao, null, null, null);
        }

        /** O lançamento consome (saída) ou devolve (entrada) a reserva da ordem. */
        public Lancamento daReserva(Long ordemId) {
            return new Lancamento(produtoId, depositoId, tipoMovimento, quantidade, custoUnitario, origemTipo, origemId,
                    observacao, "ORDEM_PRODUCAO", ordemId, loteId);
        }

        public Lancamento noLote(Long lote) {
            return new Lancamento(produtoId, depositoId, tipoMovimento, quantidade, custoUnitario, origemTipo, origemId,
                    observacao, reservaTipo, reservaOrigemId, lote);
        }
    }

    record ItemReserva(Long produtoId, Long depositoId, BigDecimal quantidade) {
    }

    /** Reserva o que houver do empenho; substitui a reserva anterior e lista vazia libera tudo. */
    void reservar(Long ordemId, java.util.List<ItemReserva> itens);

    record Movimento(Long id, BigDecimal custoUnitario) {
    }

    /**
     * Idempotente por origem (tipo + id).
     *
     * @throws br.com.cactusdigital.erp.common.exception.BusinessException ESTOQUE_RECUSOU quando nada foi lançado;
     *         INTEGRACAO_INDISPONIVEL quando o resultado é desconhecido e a chamada deve ser repetida.
     */
    Movimento lancar(Lancamento lancamento);

    /** Id do lote do produto com este código, criando-o se não existir. */
    Long lote(Long produtoId, String codigo, java.time.LocalDate fabricacao, java.time.LocalDate validade);

    record LoteBaixado(String codigo, java.time.LocalDate validade, BigDecimal quantidade) {
    }

    /** Lotes que a baixa desta origem consumiu (o estoque escolhe por FEFO e pode usar vários). */
    java.util.List<LoteBaixado> lotesDaBaixa(Long produtoId, Long depositoId, String origemTipo, Long origemId);

    /** Saldo livre (físico menos reservado e bloqueado); zero se o produto nunca passou pelo depósito. */
    java.math.BigDecimal disponivel(Long produtoId, Long depositoId);

    /** Empresa dona do depósito. */
    Long empresaDoDeposito(Long depositoId);

    record ItemComposicao(Long componenteId, java.math.BigDecimal quantidade, int versao,
            java.time.LocalDate vigenciaInicio, java.time.LocalDate vigenciaFim) {
    }

    record Composicao(Long empresaId, Long produtoId, java.util.List<ItemComposicao> itens) {
    }

    /** Substitui a composição de venda do produto no estoque (montagem na venda). */
    void publicarComposicao(Composicao composicao);
}
