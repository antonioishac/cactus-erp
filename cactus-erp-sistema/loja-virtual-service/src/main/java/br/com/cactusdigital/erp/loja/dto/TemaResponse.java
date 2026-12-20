package br.com.cactusdigital.erp.loja.dto;

import br.com.cactusdigital.erp.loja.entity.Densidade;
import br.com.cactusdigital.erp.loja.entity.EstiloBotao;
import br.com.cactusdigital.erp.loja.entity.EstiloCard;
import br.com.cactusdigital.erp.loja.entity.ModoTema;
import java.util.List;

/** Tudo que o storefront precisa para se vestir de uma loja, numa chamada só. */
public record TemaResponse(
        String logoClaro,
        String logoEscuroUrl,
        String faviconUrl,
        String dominioProprio,
        LojaInfo loja,
        Marca marca,
        Cores cores,
        Estilo estilo,
        List<TemaRequest.SecaoHomeDto> homeSecoes,
        String cssCustomizado,
        Seo seo,
        Localizacao localizacao,
        Textos textos,
        Redes redes,
        List<ItemMenu> menuCabecalho,
        List<ItemMenu> menuRodape,
        List<Bloco> blocosConfianca,
        List<PaginaResumo> paginas) {

    public record LojaInfo(Long id, String nome, String subdominio, String dominioProprio) {
    }

    /** URLs relativas ao serviço; o parâmetro v muda a cada troca de arquivo (cache). Nulo = sem imagem. */
    public record Marca(String logoClaroUrl, String logoEscuroUrl, String faviconUrl, String imagemSocialUrl) {
    }

    public record Cores(String primaria, String secundaria, String destaque, String fundo, String texto,
            String fundoEscuro, String textoEscuro) {
    }

    public record Estilo(String fonte, String fonteUrl, int raioBorda, EstiloBotao estiloBotao, EstiloCard estiloCard,
            Densidade densidade, ModoTema modoTema, int colunasGrade) {
    }

    public record Seo(String titulo, String descricao, String palavras, boolean indexavel, String googleAnalyticsId, String metaPixelId) {
    }

    public record Localizacao(String moeda, String idioma) {
    }

    public record Textos(String slogan, String avisoTopo, String avisoLink, String textoParcelamento, String sobre,
            String textoRodape, int parcelasSemJuros, int parcelasMax) {
    }

    public record Redes(String whatsapp, String instagram, String facebook) {
    }

    public record ItemMenu(String rotulo, String link) {
    }

    public record Bloco(String icone, String titulo, String descricao) {
    }

    public record PaginaResumo(String slug, String titulo) {
    }
}
