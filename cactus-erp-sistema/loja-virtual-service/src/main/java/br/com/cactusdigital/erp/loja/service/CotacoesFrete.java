package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.loja.frete.ProvedorFrete;
import br.com.cactusdigital.erp.loja.frete.ProvedorFrete.OpcaoFrete;
import br.com.cactusdigital.erp.loja.frete.VolumeFrete;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Cotações do provedor obtidas fora da transação. A operação roda em transação; faltando a cotação dos volumes atuais,
 * é desfeita, o provedor é consultado sem conexão presa e ela roda de novo com o resultado em mãos.
 */
final class CotacoesFrete {

    private static final int MAXIMO_TENTATIVAS = 4;

    private final Map<Chave, List<OpcaoFrete>> obtidas = new HashMap<>();

    private record Chave(ProvedorFrete provedor, String cep, List<VolumeFrete> volumes) {
    }

    List<OpcaoFrete> de(ProvedorFrete provedor, String cep, List<VolumeFrete> volumes) {
        Chave chave = new Chave(provedor, cep, volumes);
        List<OpcaoFrete> opcoes = obtidas.get(chave);
        if (opcoes == null) {
            throw new Pendente(chave);
        }
        return opcoes;
    }

    static <T> T executar(TransactionTemplate transacao, Function<CotacoesFrete, T> operacao) {
        CotacoesFrete cotacoes = new CotacoesFrete();
        for (int tentativa = 1; ; tentativa++) {
            try {
                return transacao.execute(s -> operacao.apply(cotacoes));
            } catch (Pendente p) {
                if (tentativa >= MAXIMO_TENTATIVAS) {
                    // carrinho mudando sem parar: quem chamou repete
                    throw new ConcurrencyFailureException("Carrinho alterado durante a cotação de frete");
                }
                cotacoes.obtidas.put(p.chave, p.chave.provedor().cotarVolumes(p.chave.cep(), p.chave.volumes()));
            }
        }
    }

    private static final class Pendente extends RuntimeException {
        private final transient Chave chave;

        private Pendente(Chave chave) {
            super("Cotação de frete ainda não consultada", null, false, false);
            this.chave = chave;
        }
    }
}
