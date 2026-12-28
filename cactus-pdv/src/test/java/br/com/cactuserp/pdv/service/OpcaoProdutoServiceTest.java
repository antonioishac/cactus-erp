package br.com.cactuserp.pdv.service;

import br.com.cactuserp.pdv.service.OpcaoProdutoService.Grupo;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OpcaoProdutoServiceTest {

    private final List<Grupo> grupos = new OpcaoProdutoService(null, null, "").ler("""
            [{"id":1,"nome":"Sabores","minEscolhas":1,"maxEscolhas":2,"regraPreco":"MAIOR","opcoes":[
                {"nome":"Calabresa","preco":40.00},{"nome":"Frango","preco":45.50}]},
             {"id":2,"nome":"Adicionais","minEscolhas":0,"maxEscolhas":2,"regraPreco":"SOMA","opcoes":[
                {"nome":"Bacon","preco":5},{"nome":"Cheddar","preco":4}]}]""");

    @Test
    void meioAMeioCobraOMaiorEAdicionaisSomam() {
        var selecao = OpcaoProdutoService.montar(grupos, List.of(
                OpcaoProdutoService.escolher(grupos.get(0), "1,2"),
                OpcaoProdutoService.escolher(grupos.get(1), "2 1")));
        assertEquals(0, selecao.acrescimo().compareTo(new BigDecimal("54.50")));
        assertEquals("Sabores: 1/2 Calabresa, 1/2 Frango; Adicionais: Cheddar, Bacon", selecao.descricao());
    }

    @Test
    void respeitaMinimoMaximoEOpcaoInexistente() {
        assertEquals(List.of(), OpcaoProdutoService.escolher(grupos.get(1), ""));
        assertThrows(IllegalArgumentException.class, () -> OpcaoProdutoService.escolher(grupos.get(0), ""));
        assertThrows(IllegalArgumentException.class, () -> OpcaoProdutoService.escolher(grupos.get(0), "3"));
        assertThrows(IllegalArgumentException.class, () -> OpcaoProdutoService.escolher(grupos.get(0), "99999999999"));
    }
}
