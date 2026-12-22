package br.com.cactusdigital.erp.agentes.conciliacao;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** O que o agente precisa do financeiro-service (conciliação bancária). Sempre com o token do usuário que está agindo. */
public interface FinanceiroConciliacaoPorta {

    record ItemExtratoDto(Long id, LocalDate dataMovimento, String historico, BigDecimal valor) {
    }

    record MovimentoDto(Long id, String tipoMovimento, LocalDate dataMovimento, String historico, BigDecimal valor) {
        public boolean credito() {
            return "ENTRADA".equals(tipoMovimento) || "TRANSFERENCIA_ENTRADA".equals(tipoMovimento);
        }
    }

    record Pendencias(List<ItemExtratoDto> itensExtratoPendentes, List<MovimentoDto> movimentosPendentes) {
    }

    Pendencias pendencias(Long contaBancariaId);

    /** Concilia de fato (POST /itens/{id}/conciliar-manual). Lança exceção se o financeiro recusar. */
    void conciliar(Long extratoItemId, Long movimentoId);
}
