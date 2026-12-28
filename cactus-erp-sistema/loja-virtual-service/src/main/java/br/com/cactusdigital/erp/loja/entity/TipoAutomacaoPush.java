package br.com.cactusdigital.erp.loja.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Automações de push e seus padrões; {@code prazo} é em horas ou dias conforme o tipo. */
@Getter
@RequiredArgsConstructor
public enum TipoAutomacaoPush {
    CARRINHO_ABANDONADO("CARR", "Seu carrinho está esperando", "Você deixou itens no carrinho. Que tal finalizar o pedido?", 1),
    INATIVO("INAT", "Sentimos sua falta", "Faz um tempo que você não pede. Veja as novidades.", 30),
    BOAS_VINDAS("BV", "Obrigado pela primeira compra", "Que bom ter você por aqui. Volte sempre!", 1),
    AVALIACAO("AVAL", "Como foi seu pedido?", "Conte o que achou e avalie os produtos.", 2),
    CUPOM_VENCENDO("CUP", "Cupom perto de vencer", "Aproveite antes que o desconto acabe.", 3);

    private final String sigla;
    private final String titulo;
    private final String texto;
    private final int prazo;

    /** Início da chave das notificações deste tipo. */
    public String prefixo() {
        return "A:" + sigla + ":";
    }
}
