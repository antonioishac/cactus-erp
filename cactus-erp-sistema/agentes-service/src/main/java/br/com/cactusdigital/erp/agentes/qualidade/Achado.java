package br.com.cactusdigital.erp.agentes.qualidade;

import br.com.cactusdigital.erp.agentes.cliente.ProdutoQualidade;
import br.com.cactusdigital.erp.agentes.qualidade.ProblemaQualidade.Campo;
import br.com.cactusdigital.erp.agentes.qualidade.ProblemaQualidade.Origem;

/**
 * Problema achado num produto, com a correção sugerida quando há uma. {@code idSugerido} é o id da unidade, marca,
 * subgrupo ou NCM que o cadastro espera ao aplicar. {@code pendencia} diz o que só o modelo pode resolver.
 */
public record Achado(Long produtoId, String produtoNome, ProblemaQualidade tipo, Campo campo, String valorAtual,
        String valorSugerido, Long idSugerido, Origem origem, String relacionados, String justificativa, Pendencia pendencia) {

    /** O que ainda depende do modelo (a regra não resolveu). */
    public enum Pendencia { NENHUMA, CATEGORIA, MARCA, DESCRICAO, NCM_NA_TABELA }

    public Achado comSugestao(String valor, Long id, Origem novaOrigem, String novaJustificativa) {
        return new Achado(produtoId, produtoNome, tipo, campo, valorAtual, valor, id, novaOrigem, relacionados, novaJustificativa, Pendencia.NENHUMA);
    }

    static Achado sinal(ProdutoQualidade p, ProblemaQualidade tipo, Campo campo, String atual, String justificativa) {
        return new Achado(p.id(), p.nome(), tipo, campo, atual, null, null, Origem.REGRA, null, justificativa, Pendencia.NENHUMA);
    }
}
