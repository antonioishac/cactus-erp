package br.com.cactusdigital.erp.loja.notificacao;

import br.com.cactusdigital.erp.loja.entity.EventoNotificacao;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Textos padrão dos e-mails ao comprador e aplicação das variáveis {@code {nome}}, {@code {pedido}} e {@code {loja}}.
 * O resultado é sempre texto puro: o HTML é escapado por {@link EmailHtml} e o assunto perde quebras de linha.
 */
public final class ModeloEmail {

    public record Padrao(String assunto, String texto) {
    }

    private static final Pattern VARIAVEL = Pattern.compile("\\{(nome|pedido|loja)}");
    private static final Pattern CONTROLE = Pattern.compile("[\\p{Cc}\\u2028\\u2029]+");
    private static final Map<EventoNotificacao, Padrao> PADROES = new EnumMap<>(EventoNotificacao.class);

    static {
        padrao(EventoNotificacao.PEDIDO_CRIADO, "Recebemos o seu pedido {pedido}",
                "Olá, {nome}! Seu pedido foi recebido e está reservado para você. Assim que o pagamento for confirmado, avisamos por aqui.");
        padrao(EventoNotificacao.PEDIDO_PAGO, "Pagamento confirmado — pedido {pedido}",
                "Olá, {nome}! Recebemos o pagamento do pedido {pedido}. Agora é com a gente: vamos separar seus itens e avisar quando saírem para entrega.");
        padrao(EventoNotificacao.PEDIDO_ENVIADO, "Seu pedido {pedido} foi enviado",
                "Olá, {nome}! Boa notícia: o pedido {pedido} já está a caminho.");
        padrao(EventoNotificacao.PEDIDO_ENTREGUE, "Seu pedido {pedido} foi entregue",
                "Olá, {nome}! Consta que o pedido {pedido} foi entregue. Esperamos que você goste! Se algo não saiu como esperado, é só responder este e-mail.");
        padrao(EventoNotificacao.PEDIDO_CANCELADO, "Pedido {pedido} cancelado",
                "Olá, {nome}. O pedido {pedido} foi cancelado. Se você já pagou, o valor será devolvido pela mesma forma de pagamento.");
        padrao(EventoNotificacao.DEVOLUCAO_SOLICITADA, "Recebemos o pedido de devolução {pedido}", "Olá, {nome}!");
        padrao(EventoNotificacao.DEVOLUCAO_APROVADA, "Devolução aprovada — pedido {pedido}", "Olá, {nome}!");
        padrao(EventoNotificacao.DEVOLUCAO_RECUSADA, "Devolução não aprovada — pedido {pedido}", "Olá, {nome}!");
        padrao(EventoNotificacao.DEVOLUCAO_CONCLUIDA, "Devolução concluída — pedido {pedido}", "Olá, {nome}!");
        padrao(EventoNotificacao.CARRINHO_ABANDONADO, "Você esqueceu itens no carrinho",
                "Olá! Separamos o que você escolheu — mas o estoque pode acabar. Finalize a compra quando quiser:");
    }

    private ModeloEmail() {
    }

    private static void padrao(EventoNotificacao evento, String assunto, String texto) {
        PADROES.put(evento, new Padrao(assunto, texto));
    }

    /** Eventos que a loja pode editar, com o texto padrão de cada um. */
    public static Map<EventoNotificacao, Padrao> padroes() {
        return Collections.unmodifiableMap(PADROES);
    }

    /** Assunto (cabeçalho do e-mail): o da loja ou o padrão, sem caracteres de controle e com no máximo 200. */
    public static String assunto(EventoNotificacao evento, String daLoja, Map<String, String> variaveis) {
        String modelo = daLoja == null || daLoja.isBlank() ? PADROES.get(evento).assunto() : daLoja;
        String assunto = CONTROLE.matcher(preencher(modelo, variaveis)).replaceAll(" ").trim();
        return assunto.length() > 200 ? assunto.substring(0, 200) : assunto;
    }

    /** Parágrafos do texto da loja (ou do padrão): uma linha não vazia por parágrafo. */
    public static List<String> paragrafos(EventoNotificacao evento, String daLoja, Map<String, String> variaveis) {
        String modelo = daLoja == null || daLoja.isBlank() ? PADROES.get(evento).texto() : daLoja;
        return modelo.lines().filter(l -> !l.isBlank()).map(l -> preencher(l.trim(), variaveis)).toList();
    }

    /** Passada única: valor de variável que contenha {@code {..}} não é expandido de novo. */
    private static String preencher(String modelo, Map<String, String> variaveis) {
        return VARIAVEL.matcher(modelo).replaceAll(m -> Matcher.quoteReplacement(variaveis.getOrDefault(m.group(1), "")));
    }
}
