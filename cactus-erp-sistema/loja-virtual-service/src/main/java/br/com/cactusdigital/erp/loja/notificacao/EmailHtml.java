package br.com.cactusdigital.erp.loja.notificacao;

import java.util.List;
import java.util.regex.Pattern;
import org.springframework.web.util.HtmlUtils;

/**
 * Layout HTML dos e-mails transacionais: tabelas com estilo inline (o único CSS que Gmail/Outlook respeitam), coluna de
 * 600 px que vira largura total no celular, faixa na cor da loja, botão de ação e rodapé. Todo texto vindo de dados é
 * escapado. {@link #paraTexto} gera a versão texto puro para o {@code multipart/alternative}.
 */
public final class EmailHtml {

    public static final String MARCA_HTML = "<!DOCTYPE html>";
    private static final String COR_PADRAO = "#0F766E";
    private static final Pattern COR_VALIDA = Pattern.compile("^#[0-9a-fA-F]{6}$");
    private static final Pattern TAG = Pattern.compile("<[^>]+>");

    /** Identidade da loja no e-mail. */
    public record Marca(String lojaNome, String corPrimaria, String lojaUrl) {

        String cor() {
            return corPrimaria != null && COR_VALIDA.matcher(corPrimaria).matches() ? corPrimaria : COR_PADRAO;
        }
    }

    /** Linha de item: nome, quantidade e total da linha já formatado. */
    public record Item(String nome, String quantidade, String total) {
    }

    /** Linha do resumo (rótulo → valor); {@code destaque} deixa em negrito (o total). */
    public record LinhaResumo(String rotulo, String valor, boolean destaque) {
    }

    private final StringBuilder corpo = new StringBuilder();
    private final Marca marca;
    private final String titulo;
    private final String preheader;

    private String rodape;
    private String rodapeLink = "";

    private EmailHtml(Marca marca, String titulo, String preheader) {
        this.marca = marca;
        this.titulo = titulo;
        this.preheader = preheader;
    }

    public static EmailHtml novo(Marca marca, String titulo, String preheader) {
        return new EmailHtml(marca, titulo, preheader);
    }

    /** Troca o rodapé padrão (que fala com o comprador). */
    public EmailHtml rodape(String texto) {
        this.rodape = texto;
        return this;
    }

    /** Rodapé próprio com um link (ex.: descadastro). */
    public EmailHtml rodape(String texto, String url, String rotuloLink) {
        this.rodape = texto;
        this.rodapeLink = "<br><a href=\"" + escAttr(url) + "\" style=\"color:#64748b\">" + esc(rotuloLink) + "</a>";
        return this;
    }

    public EmailHtml paragrafo(String texto) {
        corpo.append("<p style=\"margin:0 0 16px;font-size:16px;line-height:24px;color:#334155\">").append(esc(texto)).append("</p>");
        return this;
    }

    public EmailHtml itens(List<Item> itens) {
        corpo.append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"margin:8px 0 16px;"
                + "border-top:1px solid #e2e8f0\">");
        for (Item i : itens) {
            corpo.append("<tr><td style=\"padding:12px 0;border-bottom:1px solid #e2e8f0;font-size:15px;color:#0f172a\">")
                    .append(esc(i.nome())).append("<br><span style=\"font-size:13px;color:#64748b\">Qtd. ").append(esc(i.quantidade()))
                    .append("</span></td><td align=\"right\" style=\"padding:12px 0;border-bottom:1px solid #e2e8f0;font-size:15px;"
                            + "color:#0f172a;white-space:nowrap\">").append(esc(i.total())).append("</td></tr>");
        }
        corpo.append("</table>");
        return this;
    }

    public EmailHtml resumo(List<LinhaResumo> linhas) {
        corpo.append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"margin:0 0 20px\">");
        for (LinhaResumo l : linhas) {
            String peso = l.destaque() ? "font-weight:700;font-size:18px;color:#0f172a" : "font-size:15px;color:#475569";
            corpo.append("<tr><td style=\"padding:4px 0;").append(peso).append("\">").append(esc(l.rotulo()))
                    .append("</td><td align=\"right\" style=\"padding:4px 0;").append(peso).append("\">").append(esc(l.valor()))
                    .append("</td></tr>");
        }
        corpo.append("</table>");
        return this;
    }

    /** Caixa com texto monoespaçado (código PIX copia-e-cola, linha digitável, rastreio). */
    public EmailHtml codigo(String rotulo, String codigo) {
        corpo.append("<p style=\"margin:0 0 6px;font-size:13px;color:#64748b\">").append(esc(rotulo)).append("</p>")
                .append("<div style=\"margin:0 0 20px;padding:12px 14px;background:#f1f5f9;border:1px dashed #94a3b8;border-radius:8px;"
                        + "font-family:Consolas,Menlo,monospace;font-size:13px;line-height:20px;color:#0f172a;word-break:break-all\">")
                .append(esc(codigo)).append("</div>");
        return this;
    }

    public EmailHtml botao(String url, String rotulo) {
        corpo.append("<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" style=\"margin:8px 0 24px\"><tr><td "
                + "style=\"border-radius:10px;background:").append(marca.cor()).append("\"><a href=\"").append(escAttr(url))
                .append("\" style=\"display:inline-block;padding:14px 28px;font-size:16px;font-weight:700;color:#ffffff;"
                        + "text-decoration:none;border-radius:10px\">").append(esc(rotulo)).append("</a></td></tr></table>");
        return this;
    }

    public String construir() {
        String loja = esc(marca.lojaNome());
        return MARCA_HTML + "<html lang=\"pt-BR\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<meta name=\"color-scheme\" content=\"light\"><title>" + esc(titulo) + "</title>"
                + "<style>@media only screen and (max-width:620px){.cx{width:100%!important}.pd{padding:24px 18px!important}}</style>"
                + "</head><body style=\"margin:0;padding:0;background:#f1f5f9;font-family:-apple-system,'Segoe UI',Roboto,Helvetica,Arial,sans-serif\">"
                + "<div style=\"display:none;max-height:0;overflow:hidden;opacity:0;color:#f1f5f9\">" + esc(preheader) + "</div>"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"background:#f1f5f9\"><tr>"
                + "<td align=\"center\" style=\"padding:24px 12px\">"
                + "<table role=\"presentation\" class=\"cx\" width=\"600\" cellpadding=\"0\" cellspacing=\"0\" style=\"width:600px;max-width:600px;"
                + "background:#ffffff;border-radius:14px;overflow:hidden;box-shadow:0 1px 3px rgba(15,23,42,.08)\">"
                + "<tr><td style=\"background:" + marca.cor() + ";padding:22px 32px;font-size:22px;font-weight:800;letter-spacing:.2px;color:#ffffff\">"
                + loja + "</td></tr>"
                + "<tr><td class=\"pd\" style=\"padding:32px\">"
                + "<h1 style=\"margin:0 0 16px;font-size:24px;line-height:30px;color:#0f172a\">" + esc(titulo) + "</h1>"
                + corpo
                + "</td></tr>"
                + "<tr><td style=\"padding:20px 32px;background:#f8fafc;border-top:1px solid #e2e8f0;font-size:12px;line-height:18px;color:#64748b\">"
                + (rodape != null ? esc(rodape) : "Você recebeu este e-mail porque fez uma compra em <strong>" + loja
                        + "</strong>. Dúvidas? Responda esta mensagem.<br>Compra segura · Seus dados são protegidos.")
                + rodapeLink
                + "</td></tr></table></td></tr></table></body></html>";
    }

    /** Versão texto puro do HTML (para clientes sem HTML e para o corpo alternativo). */
    public static String paraTexto(String html) {
        String semEstilo = html.replaceAll("(?is)<style.*?</style>", "").replaceAll("(?is)<head.*?</head>", "");
        String comQuebras = semEstilo.replaceAll("(?i)</(p|tr|h1|div|table)>", "\n").replaceAll("(?i)<br\\s*/?>", "\n")
                .replaceAll("(?i)</td>", "  ");
        String limpo = HtmlUtils.htmlUnescape(TAG.matcher(comQuebras).replaceAll(""));
        return limpo.replaceAll("[ \\t]+\\n", "\n").replaceAll("\\n{3,}", "\n\n").trim();
    }

    public static boolean ehHtml(String corpo) {
        return corpo != null && corpo.startsWith(MARCA_HTML);
    }

    private static String esc(String t) {
        return t == null ? "" : HtmlUtils.htmlEscape(t);
    }

    private static String escAttr(String t) {
        return t == null ? "#" : HtmlUtils.htmlEscape(t);
    }
}
