package br.com.cactusdigital.erp.agentes.config;

import br.com.cactusdigital.erp.agentes.exception.AgentesErrorCode;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/** Empresa ativa e login vêm sempre do token, nunca do corpo da requisição. */
@Component
public class EscopoUsuario {

    public Long empresaId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Jwt jwt && jwt.getClaim("empresaId") instanceof Number n) {
            return n.longValue();
        }
        throw new BusinessException(AgentesErrorCode.TOKEN_SEM_EMPRESA);
    }

    public String login() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Jwt jwt && jwt.getClaim("login") != null) {
            return jwt.getClaim("login").toString();
        }
        return auth != null ? auth.getName() : "sistema";
    }
}
