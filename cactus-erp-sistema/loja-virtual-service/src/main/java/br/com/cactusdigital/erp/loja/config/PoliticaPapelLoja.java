package br.com.cactusdigital.erp.loja.config;

import static br.com.cactusdigital.erp.loja.entity.PapelUsuarioLoja.*;

import br.com.cactusdigital.erp.loja.entity.PapelUsuarioLoja;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpMethod;
import org.springframework.util.AntPathMatcher;

/**
 * Quem pode o quê no painel do lojista, por papel da equipe. Primeira regra que casa vence; caminho sem regra
 * não é restringido por papel (continua só com as authorities de sempre).
 */
public final class PoliticaPapelLoja {

    private record Regra(String padrao, boolean somenteEscrita, Set<PapelUsuarioLoja> leitura, Set<PapelUsuarioLoja> escrita) {}

    private static final AntPathMatcher MATCHER = new AntPathMatcher();
    private static final Set<PapelUsuarioLoja> ADM = EnumSet.of(ADMINISTRADOR);
    private static final Set<PapelUsuarioLoja> ADM_GER = EnumSet.of(ADMINISTRADOR, GERENTE);
    private static final Set<PapelUsuarioLoja> PEDIDO = EnumSet.of(ADMINISTRADOR, GERENTE, PEDIDOS);
    private static final Set<PapelUsuarioLoja> CATALOGO_ = EnumSet.of(ADMINISTRADOR, GERENTE, CATALOGO);
    private static final Set<PapelUsuarioLoja> MARKETING_ = EnumSet.of(ADMINISTRADOR, GERENTE, MARKETING);
    private static final Set<PapelUsuarioLoja> ESTOQUE_LEITURA = EnumSet.of(ADMINISTRADOR, GERENTE, CATALOGO, PEDIDOS);

    private static final List<Regra> REGRAS = List.of(
            // Equipe: ADMINISTRADOR gerencia; GERENTE só consulta.
            new Regra("/api/v1/usuarios-loja/**", false, ADM_GER, ADM),
            // Tema, marca, pagamentos, configuração e integração ERP: só ADMINISTRADOR altera (leitura livre).
            new Regra("/api/v1/lojas/*/tema", true, null, ADM),
            new Regra("/api/v1/lojas/*/marca/**", true, null, ADM),
            new Regra("/api/v1/lojas/*/blocos-confianca", true, null, ADM),
            new Regra("/api/v1/lojas/*/config-pagamento", true, null, ADM),
            new Regra("/api/v1/lojas/*/configuracao/**", true, null, ADM),
            new Regra("/api/v1/lojas/*/erp/**", true, null, ADM),
            new Regra("/api/v1/lojas/*", true, null, ADM),
            new Regra("/api/v1/lojas/*/*-assinatura", true, null, ADM),
            new Regra("/api/v1/pagamentos/*/reembolso", true, null, ADM),
            new Regra("/api/v1/pagamentos/webhooks/**", false, ADM, ADM),
            // Pedidos, devoluções, clientes e relatórios.
            new Regra("/api/v1/pedidos/**", false, PEDIDO, PEDIDO),
            new Regra("/api/v1/devolucoes/**", false, PEDIDO, PEDIDO),
            new Regra("/api/v1/lojas/*/clientes", false, PEDIDO, PEDIDO),
            new Regra("/api/v1/lojas/*/carrinhos-abandonados", false, PEDIDO, PEDIDO),
            new Regra("/api/v1/relatorios/**", false, PEDIDO, PEDIDO),
            // Avaliações e marketing.
            new Regra("/api/v1/avaliacoes/**", false, MARKETING_, MARKETING_),
            new Regra("/api/v1/banners/**", false, MARKETING_, MARKETING_),
            new Regra("/api/v1/cupons/**", false, MARKETING_, MARKETING_),
            new Regra("/api/v1/paginas-loja/**", false, MARKETING_, MARKETING_),
            new Regra("/api/v1/menus-loja/**", false, MARKETING_, MARKETING_),
            new Regra("/api/v1/fretes-loja/**", false, ADM_GER, ADM_GER),
            // Catálogo e estoque (quem cuida de pedidos também consulta o estoque).
            new Regra("/api/v1/lojas/*/estoque", false, ESTOQUE_LEITURA, CATALOGO_),
            new Regra("/api/v1/produtos-loja/**", false, CATALOGO_, CATALOGO_),
            new Regra("/api/v1/categorias-loja/**", false, CATALOGO_, CATALOGO_),
            new Regra("/api/v1/atributos-categoria/**", false, CATALOGO_, CATALOGO_),
            new Regra("/api/v1/variantes-produto-loja/**", false, CATALOGO_, CATALOGO_));

    private PoliticaPapelLoja() {}

    /** Papéis aceitos para a requisição, ou {@code null} se o caminho não é restringido por papel. */
    public static Set<PapelUsuarioLoja> permitidos(String metodo, String caminho) {
        boolean leitura = HttpMethod.GET.matches(metodo) || HttpMethod.HEAD.matches(metodo) || HttpMethod.OPTIONS.matches(metodo);
        for (Regra r : REGRAS) {
            if (!MATCHER.match(r.padrao(), caminho)) {
                continue;
            }
            if (leitura) {
                if (!r.somenteEscrita()) {
                    return r.leitura();
                }
                continue; // regra só de escrita: leitura segue para as demais
            }
            return r.escrita();
        }
        return null;
    }
}
