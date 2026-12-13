package br.com.cactuserp.pdv.service.tef;

import br.com.cactuserp.pdv.entity.PdvTefTransacao;
import br.com.cactuserp.pdv.repository.PdvTefTransacaoRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Grava cada mudança de estado da transação TEF numa transação PRÓPRIA (REQUIRES_NEW), commitada na hora — mesmo
 * quando o chamador está dentro de outra transação (ex.: cancelamento de venda) que depois pode dar rollback.
 * O estado local nunca pode regredir em relação ao que o host TEF já fez.
 */
@Component
public class TefTransacaoGravador {

    private final PdvTefTransacaoRepository repository;

    public TefTransacaoGravador(PdvTefTransacaoRepository repository) {
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public PdvTefTransacao gravar(PdvTefTransacao transacao) {
        return repository.saveAndFlush(transacao);
    }
}
