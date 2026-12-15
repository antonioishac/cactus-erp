package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.loja.entity.Loja;
import br.com.cactusdigital.erp.loja.repository.ProdutoLojaRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Quantos produtos o plano de assinatura da loja permite (0 = sem limite). */
@Component
public class LimitePlanoProdutos {

    private final ProdutoLojaRepository repository;
    private final long basico;
    private final long intermediario;
    private final long premium;

    public LimitePlanoProdutos(ProdutoLojaRepository repository,
                               @Value("${cactus.loja.plano.limite-produtos.basico:200}") long basico,
                               @Value("${cactus.loja.plano.limite-produtos.intermediario:2000}") long intermediario,
                               @Value("${cactus.loja.plano.limite-produtos.premium:0}") long premium) {
        this.repository = repository;
        this.basico = basico;
        this.intermediario = intermediario;
        this.premium = premium;
    }

    /** Limite de produtos do plano da loja; nulo se não houver. */
    public Long limite(Loja loja) {
        long limite = switch (loja.getPlanoAssinatura()) {
            case BASICO -> basico;
            case INTERMEDIARIO -> intermediario;
            case PREMIUM -> premium;
        };
        return limite <= 0 ? null : limite;
    }

    /** Quantos produtos a loja ainda pode cadastrar; {@link Long#MAX_VALUE} se o plano não tem limite. */
    public long vagas(Loja loja) {
        Long limite = limite(loja);
        return limite == null ? Long.MAX_VALUE : Math.max(0, limite - repository.countByLojaId(loja.getId()));
    }
}
