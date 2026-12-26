package br.com.cactusdigital.erp.loja.config;

import br.com.cactusdigital.erp.common.security.EscopoEmpresa;
import br.com.cactusdigital.erp.loja.entity.Loja;
import br.com.cactusdigital.erp.loja.repository.LojaRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * Isolamento entre lojas (tenants) para o painel do lojista. Um token com o claim {@code lojaId} só enxerga e
 * altera dados dessa loja; token sem o claim (staff Cactus) vê todas. Fora de uma requisição autenticada
 * (webhook, jobs, checkout público) não há claim e nada é restringido.
 */
@Component
public class EscopoLoja {

    private final LojaRepository lojas;

    public EscopoLoja(LojaRepository lojas) {
        this.lojas = lojas;
    }

    /** Usuário do ERP (sem {@code lojaId}) só alcança lojas da empresa do token; {@code null} = sem restrição. */
    public Long empresaRestrita() {
        return lojaDoToken() == null ? EscopoEmpresa.restrita() : null;
    }

    /** Loja do token, ou {@code null} para staff / contexto sem autenticação. */
    public Long lojaDoToken() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Jwt jwt && jwt.getClaim("lojaId") instanceof Number n) {
            return n.longValue();
        }
        return null;
    }

    /** 403 se o token é de uma loja e o recurso pertence a outra. */
    public void exigir(Long lojaDoRecurso) {
        Long minha = lojaDoToken();
        if (minha != null && !minha.equals(lojaDoRecurso)) {
            throw new AccessDeniedException("Recurso de outra loja");
        }
        Long empresaId = empresaRestrita();
        if (empresaId != null && lojaDoRecurso != null && lojas.findById(lojaDoRecurso)
                .map(Loja::getEmpresaId).filter(dona -> !dona.equals(empresaId)).isPresent()) {
            throw new AccessDeniedException("Loja de outra empresa");
        }
    }

    /** Filtro de listagem: lojista é forçado à própria loja (pedir outra é 403); staff usa o parâmetro como veio. */
    public Long resolver(Long lojaIdSolicitada) {
        Long minha = lojaDoToken();
        if (minha == null) {
            if (lojaIdSolicitada != null) {
                exigir(lojaIdSolicitada);
                return lojaIdSolicitada;
            }
            Long empresaId = empresaRestrita();
            if (empresaId == null || !lojas.existsByEmpresaIdNot(empresaId)) {
                return null;
            }
            // há loja de outra empresa: a consulta sem filtro misturaria os dados
            var proprias = lojas.findByEmpresaId(empresaId);
            if (proprias.size() != 1) {
                throw new AccessDeniedException("Informe a loja");
            }
            return proprias.get(0).getId();
        }
        if (lojaIdSolicitada != null && !minha.equals(lojaIdSolicitada)) {
            throw new AccessDeniedException("Recurso de outra loja");
        }
        return minha;
    }

    /** Operações que só a plataforma faz (criar loja, listar todas). */
    public void exigirStaff() {
        if (lojaDoToken() != null) {
            throw new AccessDeniedException("Operação restrita à plataforma");
        }
    }
}
