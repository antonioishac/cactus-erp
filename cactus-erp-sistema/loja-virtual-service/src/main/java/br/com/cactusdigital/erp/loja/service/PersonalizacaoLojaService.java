package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.loja.dto.PersonalizacaoRequest;
import br.com.cactusdigital.erp.loja.dto.PersonalizacaoResponse;
import br.com.cactusdigital.erp.loja.entity.Loja;
import br.com.cactusdigital.erp.loja.entity.PersonalizacaoLoja;
import br.com.cactusdigital.erp.loja.repository.PersonalizacaoLojaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Marca da vitrine: cor primária (em {@link Loja}) + cores extras, slogan, aviso do topo, redes e rodapé. */
@Service
@RequiredArgsConstructor
public class PersonalizacaoLojaService {

    private final PersonalizacaoLojaRepository repository;
    private final LojaService lojaService;
    private final VitrineService vitrineService;

    @Transactional(readOnly = true)
    public PersonalizacaoResponse buscar(Long lojaId) {
        return montar(lojaService.buscarEntidade(lojaId));
    }

    @Transactional
    public PersonalizacaoResponse salvar(Long lojaId, PersonalizacaoRequest r) {
        Loja loja = lojaService.buscarEntidade(lojaId);
        loja.setCorPrimaria(limpo(r.corPrimaria()));
        PersonalizacaoLoja p = repository.findByLojaId(lojaId)
                .orElseGet(() -> PersonalizacaoLoja.builder().lojaId(lojaId).build());
        p.setCorSecundaria(limpo(r.corSecundaria()));
        p.setCorDestaque(limpo(r.corDestaque()));
        p.setSlogan(limpo(r.slogan()));
        p.setTextoAnuncio(limpo(r.textoAnuncio()));
        p.setSobre(limpo(r.sobre()));
        p.setWhatsapp(limpo(r.whatsapp()));
        p.setInstagram(limpo(r.instagram()));
        p.setFacebook(limpo(r.facebook()));
        p.setTextoRodape(limpo(r.textoRodape()));
        repository.save(p);
        return montar(loja);
    }

    /** Leitura pública pela vitrine. */
    @Transactional(readOnly = true)
    public PersonalizacaoResponse daVitrine(String subdominio) {
        return montar(vitrineService.lojaAtiva(subdominio));
    }

    private PersonalizacaoResponse montar(Loja loja) {
        PersonalizacaoLoja p = repository.findByLojaId(loja.getId()).orElse(null);
        if (p == null) {
            return new PersonalizacaoResponse(loja.getCorPrimaria(), null, null, null, null, null, null, null, null, null);
        }
        return new PersonalizacaoResponse(loja.getCorPrimaria(), p.getCorSecundaria(), p.getCorDestaque(), p.getSlogan(),
                p.getTextoAnuncio(), p.getSobre(), p.getWhatsapp(), p.getInstagram(), p.getFacebook(), p.getTextoRodape());
    }

    private static String limpo(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }
}
