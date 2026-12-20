package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.dto.TemaRequest;
import br.com.cactusdigital.erp.loja.dto.TemaRequest.SecaoHomeDto;
import br.com.cactusdigital.erp.loja.dto.TemaResponse;
import br.com.cactusdigital.erp.loja.entity.PosicaoMenu;
import br.com.cactusdigital.erp.loja.entity.Densidade;
import br.com.cactusdigital.erp.loja.entity.EstiloBotao;
import br.com.cactusdigital.erp.loja.entity.EstiloCard;
import br.com.cactusdigital.erp.loja.entity.Loja;
import br.com.cactusdigital.erp.loja.entity.ModoTema;
import br.com.cactusdigital.erp.loja.entity.PersonalizacaoLoja;
import br.com.cactusdigital.erp.loja.entity.SecaoHome;
import br.com.cactusdigital.erp.loja.entity.TemaLoja;
import br.com.cactusdigital.erp.loja.entity.TipoMarca;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.repository.BlocoConfiancaRepository;
import br.com.cactusdigital.erp.loja.repository.MenuItemLojaRepository;
import br.com.cactusdigital.erp.loja.repository.PaginaLojaRepository;
import br.com.cactusdigital.erp.loja.repository.PersonalizacaoLojaRepository;
import br.com.cactusdigital.erp.loja.repository.TemaLojaRepository;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tema white label: grava e valida (fonte, CSS, domínio, home, moeda/idioma) e monta a resposta única que o
 * storefront consome. Cores primária/secundária/destaque e aviso do topo continuam nas tabelas de marca já
 * existentes ({@code loja}, {@code loja_personalizacao}) — uma única fonte de verdade.
 */
@Service
@RequiredArgsConstructor
public class TemaLojaService {

    static final Set<String> FONTES = Set.of("Inter", "Roboto", "Open Sans", "Lato", "Montserrat", "Poppins", "Nunito",
            "Playfair Display", "Lora", "Merriweather", "Raleway", "Oswald", "DM Sans", "Work Sans", "Source Sans 3", "Rubik",
            "Manrope", "Sistema");
    static final Set<String> MOEDAS = Set.of("BRL", "USD", "EUR", "GBP", "ARS", "CLP", "COP", "MXN", "PEN", "UYU");
    static final Set<String> IDIOMAS = Set.of("pt-BR", "pt-PT", "en-US", "en-GB", "es-ES", "es-MX", "es-AR");

    private final TemaLojaRepository repository;
    private final PersonalizacaoLojaRepository personalizacaoRepository;
    private final MenuItemLojaRepository menuRepository;
    private final BlocoConfiancaRepository blocoRepository;
    private final PaginaLojaRepository paginaRepository;
    private final ConfiguracaoLojaService configuracaoService;
    private final br.com.cactusdigital.erp.loja.repository.ConfiguracaoLojaRepository configuracaoRepository;
    private final LojaService lojaService;
    private final br.com.cactusdigital.erp.loja.repository.LojaRepository lojaRepository;
    private final VitrineService vitrineService;
    private final ConfigPagamentoService configPagamentoService;

    @Transactional(readOnly = true)
    public TemaResponse buscar(Long lojaId) {
        return montar(lojaService.buscarEntidade(lojaId));
    }

    /** Leitura pública: só loja ativa. */
    @Transactional(readOnly = true)
    public TemaResponse daVitrine(String subdominio) {
        return montar(vitrineService.lojaAtiva(subdominio));
    }

    /** Subdomínio da loja ativa que usa o domínio próprio informado (configuração da loja), para o storefront resolver o tenant pelo host. */
    @Transactional(readOnly = true)
    public String subdominioDoDominio(String host) {
        Long lojaId = configuracaoRepository.findByDominioProprio(host.toLowerCase(Locale.ROOT))
                .orElseThrow(() -> NotFoundException.of("Domínio", host)).getLojaId();
        String sub = lojaRepository.findById(lojaId).orElseThrow(() -> NotFoundException.of("Domínio", host)).getSubdominio();
        return vitrineService.lojaAtiva(sub).getSubdominio();
    }

    @Transactional
    public TemaResponse salvar(Long lojaId, TemaRequest r) {
        Loja loja = lojaService.buscarEntidade(lojaId);
        TemaLoja t = repository.findByLojaId(lojaId).orElseGet(() -> TemaLoja.builder().lojaId(lojaId).build());

        String fonte = r.fonte() == null || r.fonte().isBlank() ? "Inter" : r.fonte().trim();
        if (!FONTES.contains(fonte)) {
            throw new BusinessException(LojaVirtualErrorCode.TEMA_FONTE_INVALIDA);
        }
        String moeda = r.moeda() == null || r.moeda().isBlank() ? "BRL" : r.moeda().trim().toUpperCase(Locale.ROOT);
        String idioma = r.idioma() == null || r.idioma().isBlank() ? "pt-BR" : r.idioma().trim();
        if (!MOEDAS.contains(moeda) || !IDIOMAS.contains(idioma)) {
            throw new BusinessException(LojaVirtualErrorCode.TEMA_LOCALIZACAO_INVALIDA);
        }

        loja.setCorPrimaria(limpo(r.corPrimaria()));
        PersonalizacaoLoja p = personalizacaoRepository.findByLojaId(lojaId)
                .orElseGet(() -> PersonalizacaoLoja.builder().lojaId(lojaId).build());
        p.setCorSecundaria(limpo(r.corSecundaria()));
        p.setCorDestaque(limpo(r.corDestaque()));
        p.setTextoAnuncio(limpo(r.avisoTopo()));
        personalizacaoRepository.save(p);

        t.setCorFundo(limpo(r.corFundo()));
        t.setCorTexto(limpo(r.corTexto()));
        t.setCorFundoEscuro(limpo(r.corFundoEscuro()));
        t.setCorTextoEscuro(limpo(r.corTextoEscuro()));
        t.setFonte(fonte);
        t.setRaioBorda(r.raioBorda() != null ? r.raioBorda() : 8);
        t.setEstiloBotao(r.estiloBotao() != null ? r.estiloBotao() : EstiloBotao.ARREDONDADO);
        t.setEstiloCard(r.estiloCard() != null ? r.estiloCard() : EstiloCard.SOMBRA);
        t.setDensidade(r.densidade() != null ? r.densidade() : Densidade.CONFORTAVEL);
        t.setModoTema(r.modoTema() != null ? r.modoTema() : ModoTema.CLARO);
        t.setColunasGrade(r.colunasGrade() != null ? r.colunasGrade() : 4);
        t.setHomeSecoes(serializarHome(r.homeSecoes()));
        t.setCssCustomizado(ConteudoSeguro.css(r.cssCustomizado()));
        t.setMoeda(moeda);
        t.setIdioma(idioma);
        t.setTextoParcelamento(limpo(r.textoParcelamento()));
        t.setAvisoLink(limpo(r.avisoLink()));
        repository.saveAndFlush(t);
        return montar(loja);
    }

    // ---- home ---------------------------------------------------------------------------------------------

    private static String serializarHome(List<SecaoHomeDto> secoes) {
        if (secoes == null || secoes.isEmpty()) {
            return null;
        }
        Map<SecaoHome, Boolean> ordem = new LinkedHashMap<>();
        for (SecaoHomeDto s : secoes) {
            if (s.secao() == null || ordem.put(s.secao(), s.ativa()) != null) {
                throw new BusinessException(LojaVirtualErrorCode.TEMA_HOME_INVALIDA);
            }
        }
        for (SecaoHome s : SecaoHome.values()) {
            ordem.putIfAbsent(s, false); // seção não informada = oculta
        }
        List<String> partes = new ArrayList<>();
        ordem.forEach((s, ativa) -> partes.add(s.name() + ":" + (ativa ? 1 : 0)));
        return String.join(",", partes);
    }

    static List<SecaoHomeDto> lerHome(String valor) {
        List<SecaoHomeDto> lista = new ArrayList<>();
        if (valor == null || valor.isBlank()) {
            for (SecaoHome s : SecaoHome.values()) {
                lista.add(new SecaoHomeDto(s, true));
            }
            return lista;
        }
        for (String parte : valor.split(",")) {
            String[] kv = parte.split(":");
            lista.add(new SecaoHomeDto(SecaoHome.valueOf(kv[0]), "1".equals(kv[1])));
        }
        return lista;
    }

    // ---- resposta -------------------------------------------------------------------------------------------

    TemaResponse montar(Loja loja) {
        Long id = loja.getId();
        TemaLoja t = repository.findByLojaId(id).orElseGet(() -> TemaLoja.builder().lojaId(id).build());
        PersonalizacaoLoja p = personalizacaoRepository.findByLojaId(id).orElseGet(() -> PersonalizacaoLoja.builder().build());
        var pagamento = configPagamentoService.da(id);
        String base = "/api/v1/vitrine/" + loja.getSubdominio();

        var marca = new TemaResponse.Marca(
                loja.getLogoChave() == null ? null : base + "/logo?v=" + codificar(loja.getLogoChave()),
                urlMarca(base, t, TipoMarca.LOGO_ESCURO), urlMarca(base, t, TipoMarca.FAVICON), urlMarca(base, t, TipoMarca.IMAGEM_SOCIAL));
        var cores = new TemaResponse.Cores(loja.getCorPrimaria(), p.getCorSecundaria(), p.getCorDestaque(), t.getCorFundo(),
                t.getCorTexto(), t.getCorFundoEscuro(), t.getCorTextoEscuro());
        String fonteUrl = "Sistema".equals(t.getFonte()) ? null
                : "https://fonts.googleapis.com/css2?family=" + t.getFonte().replace(' ', '+') + ":wght@400;500;600;700&display=swap";
        var estilo = new TemaResponse.Estilo(t.getFonte(), fonteUrl, t.getRaioBorda(), t.getEstiloBotao(), t.getEstiloCard(),
                t.getDensidade(), t.getModoTema(), t.getColunasGrade());
        var cfg = configuracaoService.da(id);
        var seo = new TemaResponse.Seo(cfg.getSeoTitulo() != null ? cfg.getSeoTitulo() : loja.getNome(),
                cfg.getSeoDescricao() != null ? cfg.getSeoDescricao() : p.getSlogan(), cfg.getSeoPalavras(), cfg.isIndexavel(),
                cfg.getGoogleAnalyticsId(), cfg.getMetaPixelId());
        var textos = new TemaResponse.Textos(p.getSlogan(), p.getTextoAnuncio(), t.getAvisoLink(), t.getTextoParcelamento(),
                p.getSobre(), p.getTextoRodape(), pagamento.getParcelasSemJuros(), pagamento.getParcelasMax());

        List<TemaResponse.ItemMenu> cabecalho = new ArrayList<>();
        List<TemaResponse.ItemMenu> rodape = new ArrayList<>();
        for (var m : menuRepository.findByLojaIdOrderByPosicaoAscOrdemAscIdAsc(id)) {
            if (m.getSituacao() != Situacao.ATIVO) {
                continue;
            }
            (m.getPosicao() == PosicaoMenu.CABECALHO ? cabecalho : rodape).add(new TemaResponse.ItemMenu(m.getRotulo(), m.getUrl()));
        }
        var blocos = blocoRepository.findByLojaIdOrderByOrdemAscIdAsc(id).stream()
                .map(b -> new TemaResponse.Bloco(b.getIcone(), b.getTitulo(), b.getDescricao())).toList();
        var paginas = paginaRepository.findByLojaIdOrderByTituloAsc(id).stream()
                .filter(pg -> pg.getSituacao() == Situacao.ATIVO)
                .map(pg -> new TemaResponse.PaginaResumo(pg.getSlug(), pg.getTitulo())).toList();

        return new TemaResponse(marca.logoClaroUrl(), marca.logoEscuroUrl(), marca.faviconUrl(), cfg.getDominioProprio(),
                new TemaResponse.LojaInfo(id, loja.getNome(), loja.getSubdominio(), cfg.getDominioProprio()),
                marca, cores, estilo, lerHome(t.getHomeSecoes()), t.getCssCustomizado(), seo,
                new TemaResponse.Localizacao(t.getMoeda(), t.getIdioma()), textos,
                new TemaResponse.Redes(p.getWhatsapp(), p.getInstagram(), p.getFacebook()), cabecalho, rodape, blocos, paginas);
    }

    private static String urlMarca(String base, TemaLoja t, TipoMarca tipo) {
        String chave = t.chaveDe(tipo);
        return chave == null ? null : base + "/marca/" + tipo.slug() + "?v=" + codificar(chave);
    }

    private static String codificar(String valor) {
        return URLEncoder.encode(valor, StandardCharsets.UTF_8);
    }

    private static String limpo(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }
}
