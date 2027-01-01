package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.loja.config.EscopoLoja;
import br.com.cactusdigital.erp.loja.dto.LojaAdminDto.Configuracao;
import br.com.cactusdigital.erp.loja.entity.ConfiguracaoLoja;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.repository.ConfiguracaoLojaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** SEO, domínio, retirada e e-mails da loja. Sem linha gravada vale o padrão (não persistido). */
@Service
@RequiredArgsConstructor
public class ConfiguracaoLojaService {

    private final ConfiguracaoLojaRepository repository;
    private final LojaService lojaService;
    private final EscopoLoja escopo;

    /** Configuração efetiva (gravada ou padrão); usada também pelo frete e pela vitrine. */
    @Transactional(readOnly = true)
    public ConfiguracaoLoja da(Long lojaId) {
        return repository.findByLojaId(lojaId).orElseGet(() -> ConfiguracaoLoja.builder().lojaId(lojaId).build());
    }

    @Transactional(readOnly = true)
    public Configuracao consultar(Long lojaId) {
        escopo.exigir(lojaId);
        lojaService.buscarEntidade(lojaId);
        return paraDto(da(lojaId));
    }

    @Transactional
    public Configuracao salvar(Long lojaId, Configuracao r) {
        escopo.exigir(lojaId);
        lojaService.buscarEntidade(lojaId);
        String dominio = limpo(r.dominioProprio()) == null ? null : limpo(r.dominioProprio()).toLowerCase(java.util.Locale.ROOT);
        if (dominio != null && repository.findByDominioProprio(dominio).filter(c -> !c.getLojaId().equals(lojaId)).isPresent()) {
            throw new ConflictException(LojaVirtualErrorCode.DOMINIO_JA_UTILIZADO);
        }
        ConfiguracaoLoja c = repository.findByLojaId(lojaId).orElseGet(() -> ConfiguracaoLoja.builder().lojaId(lojaId).build());
        c.setSeoTitulo(limpo(r.seoTitulo()));
        c.setSeoDescricao(limpo(r.seoDescricao()));
        c.setSeoPalavras(limpo(r.seoPalavras()));
        c.setIndexavel(r.indexavel() == null || r.indexavel());
        c.setGoogleAnalyticsId(limpo(r.googleAnalyticsId()));
        c.setMetaPixelId(limpo(r.metaPixelId()));
        c.setDominioProprio(dominio);
        c.setRetiradaAtiva(r.retiradaAtiva() == null || r.retiradaAtiva());
        c.setRetiradaEndereco(limpo(r.retiradaEndereco()));
        c.setRetiradaPrazoHoras(r.retiradaPrazoHoras() == null ? 24 : r.retiradaPrazoHoras());
        c.setRetiradaInstrucoes(limpo(r.retiradaInstrucoes()));
        c.setEmailRemetenteNome(limpo(r.emailRemetenteNome()));
        c.setEmailResponderPara(limpo(r.emailResponderPara()));
        c.setEmailCopiaLojista(limpo(r.emailCopiaLojista()));
        c.setEmailAssinatura(limpo(r.emailAssinatura()));
        c.setEmailAvisoNovoPedido(r.emailAvisoNovoPedido() == null || r.emailAvisoNovoPedido());
        c.setEmailConfirmacaoCliente(r.emailConfirmacaoCliente() == null || r.emailConfirmacaoCliente());
        c.setEmailEnvioCliente(r.emailEnvioCliente() == null || r.emailEnvioCliente());
        c.setEmailCarrinhoAbandonado(r.emailCarrinhoAbandonado() == null || r.emailCarrinhoAbandonado());
        // ausente (cliente antigo) mantém o que está gravado
        if (r.avaliacaoExigeAprovacao() != null) {
            c.setAvaliacaoExigeAprovacao(r.avaliacaoExigeAprovacao());
        }
        return paraDto(repository.save(c));
    }

    private static Configuracao paraDto(ConfiguracaoLoja c) {
        return new Configuracao(c.getSeoTitulo(), c.getSeoDescricao(), c.getSeoPalavras(), c.isIndexavel(), c.getGoogleAnalyticsId(),
                c.getMetaPixelId(), c.getDominioProprio(), c.isRetiradaAtiva(), c.getRetiradaEndereco(), c.getRetiradaPrazoHoras(),
                c.getRetiradaInstrucoes(), c.getEmailRemetenteNome(), c.getEmailResponderPara(), c.getEmailCopiaLojista(),
                c.getEmailAssinatura(), c.isEmailAvisoNovoPedido(), c.isEmailConfirmacaoCliente(), c.isEmailEnvioCliente(),
                c.isEmailCarrinhoAbandonado(), c.isAvaliacaoExigeAprovacao());
    }

    static String limpo(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }
}
