package br.com.cactuserp.pdv.service;

import br.com.cactuserp.pdv.entity.ContaAberta;
import br.com.cactuserp.pdv.entity.ContaAbertaItem;
import br.com.cactuserp.pdv.entity.SituacaoItemConta;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ComandaProducaoFormatterTest {

    @Test
    void saiSoONovoEOCancelamentoAindaNaoAvisado() {
        ContaAberta conta = new ContaAberta();
        conta.setCodigoComanda("12");
        conta.getItens().add(item("Suco", SituacaoItemConta.A, null));
        conta.getItens().add(item("Ja enviado", SituacaoItemConta.A, LocalDateTime.now()));
        conta.getItens().add(item("Pizza", SituacaoItemConta.C, LocalDateTime.now()));
        conta.getItens().add(item("Nunca foi", SituacaoItemConta.C, null));

        List<ContaAbertaItem> pendentes = ComandaProducaoFormatter.pendentes(conta);
        String texto = String.join("\n", ComandaProducaoFormatter.linhas(conta, pendentes, LocalDateTime.now()));

        assertEquals(2, pendentes.size());
        assertTrue(texto.contains("COMANDA 12"));
        assertTrue(texto.contains("1 x Suco"));
        assertTrue(texto.contains("** CANCELADO ** 1 x Pizza"));
    }

    private static ContaAbertaItem item(String nome, SituacaoItemConta situacao, LocalDateTime enviado) {
        ContaAbertaItem i = new ContaAbertaItem();
        i.setDescricao(nome);
        i.setQuantidade(new BigDecimal("1.000"));
        i.setSituacao(situacao);
        i.setEnviadoProducaoEm(enviado);
        return i;
    }
}
