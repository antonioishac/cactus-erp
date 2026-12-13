package br.com.cactuserp.pdv.service.tef;

import br.com.cactuserp.pdv.entity.PdvTefTransacao;
import br.com.cactuserp.pdv.entity.PdvTotalTipoPagamento;
import br.com.cactuserp.pdv.entity.StatusTef;
import br.com.cactuserp.pdv.repository.PdvTotalTipoPagamentoRepository;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Marca {@code PDV_TOTAL_TIPO_PAGAMENTO.ESTORNO='S'} nos pagamentos cuja transação TEF foi cancelada (CNC) no
 * cancelamento da venda. {@code HASH_REGISTRO} NÃO é recalculado (decisão explícita: não alterar o hash dos
 * registros); o hash gravado na venda continua o do momento da finalização.
 * Idempotente. Roda na transação do chamador.
 */
@Component
public class TefEstornoMarcador {

    private final PdvTotalTipoPagamentoRepository pagamentoRepository;

    public TefEstornoMarcador(PdvTotalTipoPagamentoRepository pagamentoRepository) {
        this.pagamentoRepository = pagamentoRepository;
    }

    /** @return quantos pagamentos passaram a ESTORNO='S' */
    public int marcar(List<PdvTefTransacao> transacoes) {
        List<Long> ids = transacoes.stream()
                .filter(t -> t.getSituacao() == StatusTef.CANCELADA && t.getId() != null)
                .map(PdvTefTransacao::getId).toList();
        if (ids.isEmpty()) {
            return 0;
        }
        int marcados = 0;
        for (PdvTotalTipoPagamento p : pagamentoRepository.findByIdPdvTefTransacaoIn(ids)) {
            if (!"S".equals(p.getEstorno())) {
                p.setEstorno("S");
                pagamentoRepository.save(p);
                marcados++;
            }
        }
        return marcados;
    }
}
