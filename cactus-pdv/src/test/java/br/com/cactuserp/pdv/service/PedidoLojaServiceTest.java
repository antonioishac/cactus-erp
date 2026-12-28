package br.com.cactuserp.pdv.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;


import static org.junit.jupiter.api.Assertions.assertTrue;

class PedidoLojaServiceTest {

    @Test
    void leRespostaDoErpEMontaComanda() throws Exception {
        var json = new ObjectMapper().readTree("""
                [{"id":7,"status":"NOVO","proximaEtapa":"EM_PREPARO","retirada":false,"clienteNome":"Ana",
                  "telefone":null,"endereco":"Rua A, 1","formaPagamento":"DINHEIRO","receberNaEntrega":true,
                  "trocoPara":50,"valorTotal":32.5,
                  "itens":[{"quantidade":2.000000,"descricao":"Pizza","observacao":"sem cebola"}]}]
                """);
        var pedido = PedidoLojaService.ler(json).get(0);
        String texto = new String(PedidoLojaService.comanda(pedido), java.nio.charset.StandardCharsets.ISO_8859_1);
        assertTrue(texto.contains("2x Pizza"), texto);
        assertTrue(texto.contains("sem cebola"), texto);
        assertTrue(texto.contains("RECEBER R$ 32,50"), texto);
        assertTrue(texto.contains("troco para R$ 50,00"), texto);
    }
}
