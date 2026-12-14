package br.com.cactusdigital.erp.loja.config;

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
    }

    /** Filtro de listagem: lojista é forçado à própria loja (pedir outra é 403); staff usa o parâmetro como veio. */
    public Long resolver(Long lojaIdSolicitada) {
        Long minha = lojaDoToken();
        if (minha == null) {
            return lojaIdSolicitada;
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
